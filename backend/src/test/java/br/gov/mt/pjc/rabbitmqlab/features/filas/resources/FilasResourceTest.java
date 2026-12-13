package br.gov.mt.pjc.rabbitmqlab.features.filas.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class FilasResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
    }

    @Test
    void devePublicarObterComNackEConfirmarARedelivery() {
        String fila = LabTeste.nome("filas");
        try {
            given().contentType(ContentType.JSON).body(Map.of("nome", fila, "duravel", true)).post("/v1/filas/declarar").then()
                    .statusCode(200).body("dados.mensagens", equalTo(0))
                    .body("chamadas[0].metodo", equalTo("queue.declare"))
                    .body("chamadas[0].cli", startsWith("docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin declare queue --name " + fila));

            given().contentType(ContentType.JSON).body(Map.of("fila", fila, "quantidade", 3, "prefixo", "email")).post("/v1/filas/publicar")
                    .then().statusCode(200)
                    .body("dados.publicadas", equalTo(3)).body("dados.confirmadas", equalTo(3))
                    .body("chamadas.metodo", hasItems("confirm.select", "basic.publish", "basic.ack"));

            given().contentType(ContentType.JSON).body(Map.of("fila", fila, "acao", "NACK_REQUEUE")).post("/v1/filas/obter").then()
                    .statusCode(200).body("dados.mensagem.corpo", equalTo("email-1")).body("dados.mensagem.redelivered", is(false))
                    .body("chamadas.metodo", contains("basic.get", "basic.nack"));

            given().contentType(ContentType.JSON).body(Map.of("fila", fila, "acao", "ACK")).post("/v1/filas/obter").then()
                    .statusCode(200).body("dados.mensagem.corpo", equalTo("email-1")).body("dados.mensagem.redelivered", is(true))
                    .body("dados.restantes", equalTo(2));

            given().contentType(ContentType.JSON).body(Map.of("fila", fila)).post("/v1/filas/purgar").then()
                    .statusCode(200).body("dados.removidas", equalTo(2));

            given().contentType(ContentType.JSON).body(Map.of("fila", fila, "acao", "ACK")).post("/v1/filas/obter").then()
                    .statusCode(200).body("dados.vazia", is(true));
        } finally {
            LabTeste.apagarFila(fila);
        }
    }

    @Test
    void deveRecusarRedeclaracaoComOutrosArgumentosE406Vira409() {
        given().contentType(ContentType.JSON).body(Map.of("nome", "lab.tarefas.emails", "duravel", false)).post("/v1/filas/declarar")
                .then().statusCode(409)
                .body("mensagem", containsString("PRECONDITION_FAILED"))
                .body("chamadas[0].status", equalTo(406));
    }

    @Test
    void filaExclusivaSomeComAConexao() {
        String fila = LabTeste.nome("exclusiva");
        given().contentType(ContentType.JSON).body(Map.of("nome", fila, "duravel", false, "exclusiva", true)).post("/v1/filas/declarar")
                .then().statusCode(200).body("dados.existeAposFecharConexao", is(false));
    }

    @Test
    void deveValidarONomeDaFila() {
        given().contentType(ContentType.JSON).body(Map.of("fila", "amq.qualquer", "quantidade", 1)).post("/v1/filas/publicar")
                .then().statusCode(400);
    }
}
