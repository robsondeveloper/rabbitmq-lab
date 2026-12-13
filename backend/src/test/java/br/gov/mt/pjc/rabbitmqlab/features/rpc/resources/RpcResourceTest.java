package br.gov.mt.pjc.rabbitmqlab.features.rpc.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class RpcResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
        LabTeste.purgar("lab.frete.consultas");
    }

    @Test
    void consultaComDirectReplyToEFilaPropriaETimeoutSemServidor() {
        String sessao = LabTeste.sessao();
        given().contentType(ContentType.JSON).body(Map.of("sessao", sessao, "nome", "servidor-frete", "fila", "lab.frete.consultas",
                "prefetch", 10, "atrasoMs", 0, "modo", "FRETE")).post("/v1/consumidores").then().statusCode(200);
        try {
            given().contentType(ContentType.JSON).body(Map.of("cep", "78000-000", "pesoKg", 2.5, "modo", "DIRECT_REPLY_TO", "quantidade", 3,
                    "timeoutMs", 3000)).post("/v1/rpc/consultar").then().statusCode(200)
                    .body("dados.consultas.size()", equalTo(3))
                    .body("dados.consultas.timeout", everyItem(is(false)))
                    .body("dados.consultas.valor", everyItem(equalTo(31.5f)))
                    .body("dados.consultas.replyTo", everyItem(startsWith("amq.rabbitmq.reply-to.")))
                    .body("chamadas.metodo", not(hasItem("queue.declare")));

            given().contentType(ContentType.JSON).body(Map.of("cep", "78000-000", "pesoKg", 2.5, "modo", "FILA_PROPRIA", "quantidade", 2,
                    "timeoutMs", 3000)).post("/v1/rpc/consultar").then().statusCode(200)
                    .body("dados.consultas.timeout", everyItem(is(false)))
                    .body("dados.consultas.replyTo", everyItem(startsWith("amq.gen-")))
                    .body("chamadas[0].metodo", equalTo("queue.declare"));
        } finally {
            given().queryParam("sessao", sessao).delete("/v1/consumidores").then().statusCode(200);
        }
        given().contentType(ContentType.JSON).body(Map.of("cep", "78000-000", "pesoKg", 1, "modo", "DIRECT_REPLY_TO", "quantidade", 1,
                "timeoutMs", 500)).post("/v1/rpc/consultar").then().statusCode(200)
                .body("dados.consultas[0].timeout", is(true));
    }
}
