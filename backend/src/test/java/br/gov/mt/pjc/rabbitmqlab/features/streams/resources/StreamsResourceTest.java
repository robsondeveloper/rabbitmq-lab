package br.gov.mt.pjc.rabbitmqlab.features.streams.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusTest
class StreamsResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
    }

    @Test
    void lerDoInicioNaoApagaEOOffsetArmazenadoAvanca() {
        given().contentType(ContentType.JSON).body(Map.of("quantidade", 10)).post("/v1/streams/publicar").then().statusCode(200)
                .body("dados.confirmadas", equalTo(10))
                .body("chamadas.find { it.alvo == 'STREAM' }.metodo", equalTo("publish"))
                .body("chamadas.find { it.alvo == 'STREAM' }.status", equalTo(1));

        for (int vez = 0; vez < 2; vez++) {
            given().contentType(ContentType.JSON).body(Map.of("offset", "FIRST", "maximo", 3)).post("/v1/streams/ler").then().statusCode(200)
                    .body("dados.mensagens.offset", contains(0, 1, 2))
                    .body("chamadas.find { it.metodo == 'subscribe' }.cabecalhos", hasItem("offset: first"));
        }

        String consumidor = "teste-" + System.nanoTime() % 100000;
        Map<String, Object> pedido = new HashMap<>(Map.of("offset", "ARMAZENADO", "maximo", 4, "consumidor", consumidor, "armazenar", true));
        int armazenado = given().contentType(ContentType.JSON).body(pedido).post("/v1/streams/ler").then().statusCode(200)
                .body("dados.mensagens[0].offset", equalTo(0))
                .body("chamadas.metodo", contains("query_offset", "subscribe", "store_offset"))
                .extract().path("dados.offsetArmazenado");
        assertEquals(3, armazenado);
        given().contentType(ContentType.JSON).body(pedido).post("/v1/streams/ler").then().statusCode(200)
                .body("dados.mensagens[0].offset", equalTo(4)).body("dados.offsetArmazenado", equalTo(7));
    }

    @Test
    void amqpLeComXStreamOffsetESuperStreamDistribuiPorParticao() {
        given().contentType(ContentType.JSON).body(Map.of("quantidade", 5)).post("/v1/streams/publicar").then().statusCode(200);
        given().contentType(ContentType.JSON).body(Map.of("offset", "OFFSET", "valor", "2", "maximo", 2, "protocolo", "AMQP"))
                .post("/v1/streams/ler").then().statusCode(200)
                .body("dados.mensagens.offset", contains(2, 3))
                .body("chamadas.find { it.metodo == 'basic.consume' }.cabecalhos", hasItem(containsString("x-stream-offset")));

        given().contentType(ContentType.JSON).body(Map.of("quantidade", 30, "superStream", true)).post("/v1/streams/publicar").then()
                .statusCode(200).body("dados.confirmadas", equalTo(30))
                .body("dados.particoes.keySet()", everyItem(startsWith("lab.eventos-particionados-")));
        given().get("/v1/streams/estado").then().statusCode(200)
                .body("dados.stream.nome", equalTo("lab.eventos"))
                .body("dados.stream.argumentos.x-max-age", equalTo("7D"))
                .body("dados.particoes.size()", equalTo(3));
    }

    @Test
    void offsetArmazenadoNaoExistePorAmqp() {
        given().contentType(ContentType.JSON).body(Map.of("offset", "ARMAZENADO", "maximo", 2, "protocolo", "AMQP", "consumidor", "x"))
                .post("/v1/streams/ler").then().statusCode(400).body("mensagem", containsString("protocolo STREAM"));
    }
}
