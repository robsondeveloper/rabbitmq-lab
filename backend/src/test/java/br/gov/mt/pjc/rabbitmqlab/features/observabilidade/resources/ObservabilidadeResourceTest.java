package br.gov.mt.pjc.rabbitmqlab.features.observabilidade.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

/** O Prometheus (15692) só existe na rede do compose: rode com -Dquarkus.test.profile=compose. */
@QuarkusTest
class ObservabilidadeResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
    }

    @Test
    void painelEPrometheusMostramOMesmoNumero() {
        LabTeste.purgar("lab.auditoria");
        given().contentType(ContentType.JSON).body(Map.of("fila", "lab.auditoria", "quantidade", 4)).post("/v1/filas/publicar").then()
                .statusCode(200);
        given().get("/v1/observabilidade/painel").then().statusCode(200)
                .body("dados.filas.nome", hasItem("lab.auditoria"))
                .body("chamadas.caminho", hasItem(startsWith("/api/overview")));
        // As métricas da fila são emitidas pelo próprio processo da fila de tempos em tempos: espera o valor chegar
        LabTeste.aguardar("o Prometheus mostrar 4 prontas", Duration.ofSeconds(15),
                () -> given().queryParam("caminho", "/metrics/per-object").queryParam("filtro", "lab.auditoria")
                        .get("/v1/observabilidade/prometheus").jsonPath()
                        .getFloat("dados.comparacao.find { it.metrica == 'rabbitmq_queue_messages_ready' }.prometheus"), v -> v == 4.0f);
        given().queryParam("caminho", "/metrics/per-object").queryParam("filtro", "lab.auditoria").get("/v1/observabilidade/prometheus")
                .then().statusCode(200)
                .body("dados.totalLinhas", greaterThan(100))
                .body("dados.linhas", hasItem(startsWith("rabbitmq_queue_messages_ready{vhost=\"lab\",queue=\"lab.auditoria\"}")))
                .body("dados.comparacao.find { it.metrica == 'rabbitmq_queue_messages_ready' }.prometheus", equalTo(4.0f))
                .body("chamadas[0].alvo", equalTo("PROMETHEUS"))
                .body("chamadas[0].cli", equalTo("docker exec -it rabbitmq-lab-rabbitmq-1 wget -qO- 'http://localhost:15692/metrics/per-object'"));
        LabTeste.purgar("lab.auditoria");
    }

    @Test
    void geradorDeCargaLigaEDesliga() {
        String sessao = LabTeste.sessao();
        String fila = LabTeste.nome("carga");
        given().contentType(ContentType.JSON).body(Map.of("nome", fila, "duravel", true)).post("/v1/filas/declarar").then().statusCode(200);
        try {
            given().contentType(ContentType.JSON).body(Map.of("sessao", sessao, "ligado", true, "porSegundo", 20, "fila", fila))
                    .post("/v1/observabilidade/carga").then().statusCode(200).body("dados.ligado", is(true));
            LabTeste.dormir(1500);
            given().contentType(ContentType.JSON).body(Map.of("sessao", sessao, "ligado", false, "porSegundo", 20, "fila", fila))
                    .post("/v1/observabilidade/carga").then().statusCode(200)
                    .body("dados.ligado", is(false)).body("dados.publicadas", greaterThan(10));
        } finally {
            LabTeste.apagarFila(fila);
        }
    }
}
