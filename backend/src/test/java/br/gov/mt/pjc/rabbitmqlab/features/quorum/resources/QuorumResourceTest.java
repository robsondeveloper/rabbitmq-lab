package br.gov.mt.pjc.rabbitmqlab.features.quorum.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class QuorumResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
        LabTeste.purgar("lab.pedidos.quorum");
    }

    @Test
    void filaQuorumTemTresMembrosEConfirmaComMaioria() {
        given().get("/v1/quorum/estado").then().statusCode(200)
                .body("dados.membros.size()", equalTo(3))
                .body("dados.membros.online", everyItem(is(true)))
                .body("dados.temQuorum", is(true))
                .body("dados.lider", startsWith("rabbit@rabbitmq-"));

        given().contentType(ContentType.JSON).body(Map.of("quantidade", 5)).post("/v1/quorum/publicar").then().statusCode(200)
                .body("dados.confirmadas", equalTo(5));
        given().contentType(ContentType.JSON).body(Map.of("quantidade", 10)).post("/v1/quorum/consumir").then().statusCode(200)
                .body("dados.obtidas", equalTo(5)).body("dados.restantes", equalTo(0))
                .body("dados.corpos[0]", endsWith("-001"));
    }
}
