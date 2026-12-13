package br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class ConfiabilidadeResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
        // As filas transientes vivem no nó 1 e somem quando ele reinicia (o e2e faz isso): o preparar as recria
        LabTeste.preparar();
        for (String fila : new String[]{"lab.demo.duravel-persistente", "lab.demo.duravel-transiente", "lab.demo.transiente-persistente",
                "lab.demo.transiente-transiente"}) {
            LabTeste.purgar(fila);
        }
    }

    @Test
    void devePublicarNasQuatroCelulasComConfirmacao() {
        given().contentType(ContentType.JSON).body(Map.of("quantidade", 2, "confirmacoes", true)).post("/v1/confiabilidade/publicar")
                .then().statusCode(200)
                .body("dados.publicacoes.size()", equalTo(4))
                .body("dados.publicacoes.confirmadas", everyItem(equalTo(2)))
                .body("chamadas.find { it.metodo == 'basic.publish' && it.caminho == 'lab//lab.demo.duravel-persistente' }.cabecalhos",
                        hasItem("delivery_mode: 2 (persistente)"));

        given().get("/v1/confiabilidade/matriz").then().statusCode(200)
                .body("dados.celulas.size()", equalTo(4))
                .body("dados.celulas.existe", everyItem(is(true)))
                .body("dados.celulas.mensagens", everyItem(equalTo(2)))
                .body("dados.uptimeNo1Segundos", greaterThan(0));
    }

    @Test
    void ackManualDevolveEAutoAckPerde() {
        given().contentType(ContentType.JSON).body(Map.of("quantidade", 5, "confirmacoes", true)).post("/v1/confiabilidade/publicar")
                .then().statusCode(200);
        given().contentType(ContentType.JSON).body(Map.of("modo", "ACK_MANUAL", "processar", 2)).post("/v1/confiabilidade/interromper")
                .then().statusCode(200)
                .body("dados.antes", equalTo(5)).body("dados.processadas", equalTo(2))
                .body("dados.devolvidas", equalTo(3)).body("dados.perdidas", equalTo(0)).body("dados.depois", equalTo(3));
        given().contentType(ContentType.JSON).body(Map.of("modo", "AUTO_ACK", "processar", 1)).post("/v1/confiabilidade/interromper")
                .then().statusCode(200)
                .body("dados.antes", equalTo(3)).body("dados.entregues", equalTo(3))
                .body("dados.perdidas", equalTo(2)).body("dados.depois", equalTo(0));
    }
}
