package br.gov.mt.pjc.rabbitmqlab.features.roteamento.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class RoteamentoResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
    }

    @Test
    void topicEntregaNasFilasQueCasamComOPadrao() {
        given().contentType(ContentType.JSON)
                .body(Map.of("exchange", "lab.pedidos", "routingKey", "pedido.criado.sp", "corpo", "{\"pedido\":1}", "mandatory", true))
                .post("/v1/roteamento/publicar").then().statusCode(200)
                .body("dados.confirmada", is(true)).body("dados.devolvida", nullValue())
                .body("dados.entregas.findAll { it.recebeu }.fila", containsInAnyOrder("lab.pedidos.sp", "lab.auditoria"))
                .body("dados.viaAlternateExchange", is(false))
                .body("chamadas.find { it.metodo == 'basic.publish' }.caminho", equalTo("lab/lab.pedidos/pedido.criado.sp"))
                .body("chamadas.find { it.metodo == 'basic.publish' }.cabecalhos", hasItem("mandatory: true"));
    }

    @Test
    void semRotaComMandatoryVoltaBasicReturn312() {
        given().contentType(ContentType.JSON).body(Map.of("exchange", "lab.direto", "routingKey", "mg", "corpo", "x", "mandatory", true))
                .post("/v1/roteamento/publicar").then().statusCode(200)
                .body("dados.devolvida.codigo", equalTo(312)).body("dados.devolvida.texto", equalTo("NO_ROUTE"))
                .body("chamadas.metodo", hasItem("basic.return"));
    }

    @Test
    void alternateExchangeRecebeONaoRoteado() {
        given().contentType(ContentType.JSON).body(Map.of("exchange", "lab.pedidos", "routingKey", "entrega.saiu.mg", "corpo", "x"))
                .post("/v1/roteamento/publicar").then().statusCode(200)
                .body("dados.viaAlternateExchange", is(true))
                .body("dados.entregas.findAll { it.recebeu }.fila", contains("lab.nao-roteadas"));
    }

    @Test
    void headersComXMatchAllEAny() {
        given().contentType(ContentType.JSON).body(Map.of("exchange", "lab.cabecalhos", "corpo", "x",
                        "cabecalhos", Map.of("tipo", "pedido", "uf", "sp")))
                .post("/v1/roteamento/publicar").then().statusCode(200)
                .body("dados.entregas.findAll { it.recebeu }.fila", contains("lab.pedidos.sp"));
        given().contentType(ContentType.JSON).body(Map.of("exchange", "lab.cabecalhos", "corpo", "x", "cabecalhos", Map.of("vip", "sim")))
                .post("/v1/roteamento/publicar").then().statusCode(200)
                .body("dados.entregas.findAll { it.recebeu }.fila", contains("lab.auditoria"));
    }

    @Test
    void novoBindingPassaARotear() {
        Map<String, Object> binding = Map.of("exchange", "lab.pedidos", "fila", "lab.pedidos.rj", "routingKey", "teste.*.rj");
        try {
            given().contentType(ContentType.JSON).body(binding).post("/v1/roteamento/bindings").then().statusCode(200)
                    .body("chamadas[0].metodo", equalTo("queue.bind"))
                    .body("chamadas[0].cli", containsString("declare binding --source lab.pedidos"));
            given().contentType(ContentType.JSON).body(Map.of("exchange", "lab.pedidos", "routingKey", "teste.criado.rj", "corpo", "x"))
                    .post("/v1/roteamento/publicar").then().statusCode(200)
                    .body("dados.entregas.findAll { it.recebeu }.fila", contains("lab.pedidos.rj"));
        } finally {
            given().contentType(ContentType.JSON).body(binding).post("/v1/roteamento/bindings/remover").then().statusCode(200);
            LabTeste.purgar("lab.pedidos.rj");
        }
        given().get("/v1/roteamento/topologia").then().statusCode(200)
                .body("dados.exchanges.nome", hasItems("lab.pedidos", "lab.direto", "lab.cabecalhos", "lab.notificacoes", "lab.dlx"))
                .body("dados.exchanges.find { it.nome == 'lab.pedidos' }.argumentos.alternate-exchange", equalTo("lab.alternativo"));
    }
}
