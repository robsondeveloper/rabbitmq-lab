package br.gov.mt.pjc.rabbitmqlab.features.dlx.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class DlxResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
        for (String fila : new String[]{"lab.pagamentos", "lab.dlq.pagamentos", "lab.tarefas.relatorios", "lab.tarefas.notas", "lab.dlq.tarefas"}) {
            LabTeste.purgar(fila);
        }
    }

    @Test
    void mensagemQueExpiraVaiParaADlqComXDeath() {
        given().contentType(ContentType.JSON).body(Map.of("fila", "lab.pagamentos", "quantidade", 1, "expiracaoMs", 300, "corpo", "pag-ttl"))
                .post("/v1/dlx/publicar").then().statusCode(200)
                .body("chamadas.find { it.metodo == 'basic.publish' }.cabecalhos", hasItem("expiration: 300"));
        LabTeste.aguardar("a mensagem na DLQ", Duration.ofSeconds(10),
                () -> given().queryParam("fila", "lab.dlq.pagamentos").get("/v1/dlx/mensagens").jsonPath().getList("dados"), l -> !l.isEmpty());
        given().queryParam("fila", "lab.dlq.pagamentos").get("/v1/dlx/mensagens").then().statusCode(200)
                .body("dados[0].corpo", equalTo("pag-ttl"))
                .body("dados[0].mortes[0].motivo", equalTo("expired"))
                .body("dados[0].mortes[0].fila", equalTo("lab.pagamentos"))
                .body("dados[0].resumoMortes", equalTo("expired ×1 em lab.pagamentos"))
                .body("chamadas[0].cli", endsWith("get messages --queue lab.dlq.pagamentos --count 10 --ack-mode ack_requeue_true"));
    }

    @Test
    void dropHeadMandaAMaisAntigaParaADlxDaPolicyERejectPublishRecusa() {
        given().contentType(ContentType.JSON).body(Map.of("fila", "lab.tarefas.relatorios", "quantidade", 5, "corpo", "rel"))
                .post("/v1/dlx/publicar").then().statusCode(200).body("dados.confirmadas", equalTo(5));
        LabTeste.aguardar("2 mensagens maxlen na DLQ de tarefas", Duration.ofSeconds(10),
                () -> given().queryParam("fila", "lab.dlq.tarefas").get("/v1/dlx/mensagens").jsonPath().getList("dados"), l -> l.size() == 2);
        given().queryParam("fila", "lab.dlq.tarefas").get("/v1/dlx/mensagens").then()
                .body("dados.corpo", contains("rel-1", "rel-2"))
                .body("dados.mortes.flatten().motivo", everyItem(equalTo("maxlen")));

        given().contentType(ContentType.JSON).body(Map.of("fila", "lab.tarefas.notas", "quantidade", 5, "corpo", "nota"))
                .post("/v1/dlx/publicar").then().statusCode(200)
                .body("dados.confirmadas", equalTo(3)).body("dados.nacks", equalTo(2))
                .body("chamadas.metodo", hasItem("basic.nack"));

        given().get("/v1/dlx/estado").then().statusCode(200)
                .body("dados.filas.find { it.nome == 'lab.tarefas.relatorios' }.politica", equalTo("lab-dlx"))
                .body("dados.filas.find { it.nome == 'lab.pagamentos' }.deliveryLimit", equalTo(5));
    }
}
