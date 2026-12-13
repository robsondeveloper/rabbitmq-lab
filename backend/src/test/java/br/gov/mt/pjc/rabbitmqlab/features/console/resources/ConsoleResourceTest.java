package br.gov.mt.pjc.rabbitmqlab.features.console.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class ConsoleResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
    }

    @Test
    void chamadaLivreEErroDoRabbitVoltamComoResposta() {
        given().contentType(ContentType.JSON).body(Map.of("metodo", "GET", "caminho", "/api/queues/lab")).post("/v1/console/http").then()
                .statusCode(200).body("dados.status", equalTo(200)).body("dados.resposta", containsString("lab.auditoria"));
        given().contentType(ContentType.JSON).body(Map.of("metodo", "GET", "caminho", "/api/queues/lab/nao-existe")).post("/v1/console/http")
                .then().statusCode(200).body("dados.status", equalTo(404));
    }

    @Test
    void bloqueiaApagarOVhostPadrao() {
        given().contentType(ContentType.JSON).body(Map.of("metodo", "DELETE", "caminho", "/api/vhosts/%2F")).post("/v1/console/http").then()
                .statusCode(403).body("mensagem", containsString("vhost padrão"));
    }

    @Test
    void leitorNaoPublicaMasLe() {
        given().contentType(ContentType.JSON).body(Map.of("operacao", "PUBLICAR", "usuario", "lab_leitor", "exchange", "lab.pedidos",
                "routingKey", "pedido.criado.sp", "corpo", "x")).post("/v1/console/amqp").then().statusCode(200)
                .body("dados.status", equalTo(403)).body("dados.resposta", containsString("ACCESS_REFUSED"))
                .body("chamadas.identidade", hasItem("usuário lab_leitor"));
        given().contentType(ContentType.JSON).body(Map.of("operacao", "OBTER", "usuario", "lab_leitor", "fila", "lab.nao-roteadas"))
                .post("/v1/console/amqp").then().statusCode(200).body("dados.status", equalTo(200));
    }
}
