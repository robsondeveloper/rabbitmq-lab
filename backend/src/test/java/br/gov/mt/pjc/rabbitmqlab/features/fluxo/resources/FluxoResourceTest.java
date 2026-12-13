package br.gov.mt.pjc.rabbitmqlab.features.fluxo.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class FluxoResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
    }

    @ParameterizedTest
    @ValueSource(strings = {"lab.pedidos.prioridade", "lab.pedidos.prioridade-quorum"})
    void vipFuraAFila(String fila) {
        LabTeste.purgar(fila);
        given().contentType(ContentType.JSON).body(Map.of("fila", fila, "normais", 5, "vip", 2)).post("/v1/fluxo/prioridade/publicar")
                .then().statusCode(200).body("dados.confirmadas", equalTo(7));
        given().contentType(ContentType.JSON).body(Map.of("fila", fila)).post("/v1/fluxo/prioridade/consumir").then().statusCode(200)
                .body("dados.corpos", contains("vip-1", "vip-2", "normal-01", "normal-02", "normal-03", "normal-04", "normal-05"));
    }

    @Test
    void semAlarmeAPublicacaoDeTesteEConfirmada() {
        given().get("/v1/fluxo/alarmes").then().statusCode(200)
                .body("dados.conexaoBloqueada", is(false))
                .body("dados.nos.alarmeMemoria", everyItem(is(false)));
        given().contentType(ContentType.JSON).body("{}").post("/v1/fluxo/publicar-teste").then().statusCode(200).body("dados.confirmadas", equalTo(1));
        LabTeste.purgar("lab.tarefas.emails");
    }
}
