package br.gov.mt.pjc.rabbitmqlab.features.consumidores.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import br.gov.mt.pjc.rabbitmqlab.apoio.SseTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class ConsumidoresResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
    }

    @Test
    void deveEntregarPorSseEConfirmarCadaMensagem() {
        String fila = LabTeste.nome("consumo");
        String sessao = LabTeste.sessao();
        given().contentType(ContentType.JSON).body(Map.of("nome", fila, "duravel", true)).post("/v1/filas/declarar").then().statusCode(200);
        try (SseTeste sse = new SseTeste(sessao)) {
            given().contentType(ContentType.JSON).body(Map.of("sessao", sessao, "nome", "consumidor-A", "fila", fila, "prefetch", 2,
                    "atrasoMs", 0, "modo", "ACK")).post("/v1/consumidores").then().statusCode(200)
                    .body("dados.tag", startsWith("consumidor-A-"))
                    .body("chamadas.metodo", contains("basic.qos", "basic.consume"))
                    .body("chamadas[0].cli", startsWith("# sem equivalente na CLI"));

            given().contentType(ContentType.JSON).body(Map.of("fila", fila, "quantidade", 3, "prefixo", "tarefa")).post("/v1/filas/publicar")
                    .then().statusCode(200);

            sse.aguardar("3 acks", e -> "ACK".equals(e.getString("tipo")), 3, Duration.ofSeconds(10));
            assertEquals(3, sse.contar("ENTREGA"));
            assertTrue(sse.eventos().stream().anyMatch(e -> "EVENTO".equals(e.getString("chamada.metodo"))));

            given().queryParam("sessao", sessao).get("/v1/consumidores").then().statusCode(200)
                    .body("dados[0].recebidas", equalTo(3)).body("dados[0].confirmadas", equalTo(3));

            given().queryParam("sessao", sessao).delete("/v1/consumidores/consumidor-A").then().statusCode(200)
                    .body("dados.removido", is(true)).body("chamadas.metodo", hasItem("basic.cancel"));
            sse.aguardar("PARADO", e -> "PARADO".equals(e.getString("tipo")), 1, Duration.ofSeconds(5));
        } finally {
            LabTeste.apagarFila(fila);
        }
    }

    @Test
    void quedaAbruptaDevolveAsPendentesParaAFila() {
        String fila = LabTeste.nome("queda");
        String sessao = LabTeste.sessao();
        given().contentType(ContentType.JSON).body(Map.of("nome", fila, "duravel", true)).post("/v1/filas/declarar").then().statusCode(200);
        try (SseTeste sse = new SseTeste(sessao)) {
            given().contentType(ContentType.JSON).body(Map.of("fila", fila, "quantidade", 4)).post("/v1/filas/publicar").then().statusCode(200);
            given().contentType(ContentType.JSON).body(Map.of("sessao", sessao, "nome", "lento", "fila", fila, "prefetch", 2,
                    "atrasoMs", 5000, "modo", "ACK")).post("/v1/consumidores").then().statusCode(200);
            sse.aguardar("a primeira entrega", e -> "ENTREGA".equals(e.getString("tipo")), 1, Duration.ofSeconds(5));
            given().queryParam("sessao", sessao).queryParam("abrupto", true).delete("/v1/consumidores/lento").then().statusCode(200)
                    .body("chamadas.metodo", hasItem("channel.close"));
            LabTeste.aguardar("as 4 mensagens de volta na fila", Duration.ofSeconds(10),
                    () -> given().contentType(ContentType.JSON).body(Map.of("fila", fila, "acao", "NACK_REQUEUE")).post("/v1/filas/obter")
                            .jsonPath().getInt("dados.restantes"), n -> n == 4);
        } finally {
            LabTeste.apagarFila(fila);
        }
    }
}
