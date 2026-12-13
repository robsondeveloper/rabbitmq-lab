package br.gov.mt.pjc.rabbitmqlab.apoio;

import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static io.restassured.RestAssured.given;

/**
 * Apoio dos testes de integração. Eles falam com o RabbitMQ de verdade: em dev, localhost:35672/21672/25552; no compose
 * (-Dquarkus.test.profile=compose, na rede do compose), os três nós pelo nome. Filas criadas pelos testes usam o
 * prefixo teste. e são apagadas no fim.
 */
public final class LabTeste {

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private LabTeste() {
    }

    /** Espera o lab ficar ATIVO; se faltar algo (primeira subida), roda o preparar. */
    public static void aguardarLabPronto() {
        aguardar("o lab ficar ATIVO", Duration.ofSeconds(120), () -> {
            JsonPath saude = given().get("/v1/sistema/saude").jsonPath();
            String estado = saude.getString("dados.estado");
            if (!"ATIVO".equals(estado)) {
                given().contentType(ContentType.JSON).post("/v1/sistema/preparar");
            }
            return estado;
        }, "ATIVO"::equals);
    }

    /** Roda o preparar (idempotente): recria o que estiver faltando. */
    public static void preparar() {
        given().contentType(ContentType.JSON).post("/v1/sistema/preparar").then().statusCode(200);
    }

    /** "teste.filas-3fa9c1": nomes únicos por execução. */
    public static String nome(String base) {
        return "teste." + base + "-" + HexFormat.of().formatHex(ALEATORIO.generateSeed(3));
    }

    /** "sessao-teste-3fa9c1a2": id de sessão de tela. */
    public static String sessao() {
        return "sessao-teste-" + HexFormat.of().formatHex(ALEATORIO.generateSeed(4));
    }

    public static void purgar(String fila) {
        given().contentType(ContentType.JSON).body(Map.of("fila", fila)).post("/v1/filas/purgar").then().statusCode(200);
    }

    public static void apagarFila(String fila) {
        given().delete("/v1/filas/" + fila);
    }

    public static <T> T aguardar(String oQue, Duration limite, Supplier<T> leitura, Predicate<T> pronto) {
        long fim = System.nanoTime() + limite.toNanos();
        T valor = leitura.get();
        while (!pronto.test(valor)) {
            if (System.nanoTime() > fim) {
                throw new AssertionError("Tempo esgotado esperando " + oQue + " (último valor: " + valor + ")");
            }
            dormir(500);
            valor = leitura.get();
        }
        return valor;
    }

    public static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }
}
