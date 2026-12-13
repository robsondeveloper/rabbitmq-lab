package br.gov.mt.pjc.rabbitmqlab.features.quorum.destrutivo;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

/**
 * Teste destrutivo (fora da execução padrão): exige UM nó parado antes de rodar, informado em lab.no-parado.
 *
 * <pre>
 * docker compose stop rabbitmq-3
 * ... mvn -B test -Dquarkus.test.profile=compose -Dgrupos.excluidos=nenhum -Dtest=QuorumNoParadoTest -Dlab.no-parado=rabbit@rabbitmq-3
 * docker compose start rabbitmq-3
 * </pre>
 */
@QuarkusTest
@Tag("destrutivo")
class QuorumNoParadoTest {

    @Test
    void comUmNoParadoAFilaQuorumContinuaAceitando() {
        String parado = System.getProperty("lab.no-parado", "rabbit@rabbitmq-3");
        given().get("/v1/quorum/estado").then().statusCode(200)
                .body("dados.temQuorum", is(true))
                .body("dados.membros.find { it.no == '" + parado + "' }.online", is(false))
                .body("dados.lider", not(equalTo(parado)));
        given().contentType(ContentType.JSON).body(Map.of("quantidade", 3)).post("/v1/quorum/publicar").then().statusCode(200)
                .body("dados.confirmadas", equalTo(3));
        given().contentType(ContentType.JSON).body(Map.of("quantidade", 3)).post("/v1/quorum/consumir").then().statusCode(200)
                .body("dados.obtidas", equalTo(3));
        given().get("/v1/sistema/saude").then().body("dados.estado", equalTo("DEGRADADO"));
    }
}
