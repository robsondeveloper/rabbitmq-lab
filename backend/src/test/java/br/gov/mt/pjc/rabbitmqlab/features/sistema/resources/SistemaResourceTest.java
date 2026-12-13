package br.gov.mt.pjc.rabbitmqlab.features.sistema.resources;

import br.gov.mt.pjc.rabbitmqlab.apoio.LabTeste;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class SistemaResourceTest {

    @BeforeEach
    void prontoParaTestar() {
        LabTeste.aguardarLabPronto();
    }

    @Test
    void deveMostrarOClusterEAPreparacaoIdempotente() {
        given().get("/v1/sistema/saude").then().statusCode(200)
                .body("dados.estado", equalTo("ATIVO"))
                .body("dados.versao", equalTo("4.4.1"));

        given().get("/v1/sistema/status").then().statusCode(200)
                .body("dados.nos.size()", equalTo(3))
                .body("dados.nos.emExecucao", everyItem(is(true)))
                .body("dados.armazenamentoMetadados", equalTo("Khepri (Raft)"))
                .body("dados.filas.nome", hasItems("lab.pedidos.quorum", "lab.eventos", "lab.pagamentos"))
                .body("dados.filas.find { it.nome == 'lab.pedidos.quorum' }.membros.size()", equalTo(3))
                .body("chamadas.alvo", everyItem(equalTo("GERENCIAMENTO")))
                .body("chamadas[0].cli", startsWith("curl -s -u lab_admin"))
                .body("chamadas[0].cabecalhos", hasItem(startsWith("Authorization: Basic ")))
                .body("chamadas[0].cabecalhos", hasItem(endsWith("••••")));

        // A primeira passada recria o que um reinício de nó possa ter levado (filas transientes); a segunda é a prova
        LabTeste.preparar();
        given().contentType(ContentType.JSON).post("/v1/sistema/preparar").then().statusCode(200)
                .body("dados.passos.size()", equalTo(52))
                .body("dados.passos.situacao", everyItem(equalTo("JA_EXISTIA")));

        given().get("/v1/sistema/credenciais").then().statusCode(200)
                .body("dados.enderecos.url", hasItems("http://localhost:21672", "amqp://localhost:35672/lab"))
                .body("dados.usuarios.nome", contains("lab_admin", "lab_app", "lab_leitor"));
    }

    @Test
    void deveResponderEmPortuguesQuandoOMetodoNaoExiste() {
        given().get("/v1/sistema/preparar").then().statusCode(405).body("mensagem", containsString("Método HTTP não permitido"));
    }
}
