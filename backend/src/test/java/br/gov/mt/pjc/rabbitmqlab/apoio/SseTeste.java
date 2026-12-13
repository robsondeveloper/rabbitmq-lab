package br.gov.mt.pjc.rabbitmqlab.apoio;

import io.restassured.RestAssured;
import io.restassured.path.json.JsonPath;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/** Abre o fluxo SSE dos consumidores de uma sessão e guarda os eventos (linhas "data:"). Fechar = cancelar. */
public final class SseTeste implements AutoCloseable {

    private final List<JsonPath> eventos = new CopyOnWriteArrayList<>();
    private final CompletableFuture<HttpResponse<Void>> resposta;
    private final HttpClient cliente = HttpClient.newHttpClient();

    public SseTeste(String sessao) {
        URI uri = URI.create(RestAssured.baseURI + ":" + RestAssured.port + "/v1/consumidores/eventos?sessao=" + sessao);
        HttpRequest pedido = HttpRequest.newBuilder(uri).header("Accept", "text/event-stream").build();
        resposta = cliente.sendAsync(pedido, HttpResponse.BodyHandlers.fromLineSubscriber(new java.util.concurrent.Flow.Subscriber<>() {
            @Override
            public void onSubscribe(java.util.concurrent.Flow.Subscription assinatura) {
                assinatura.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(String linha) {
                if (linha.startsWith("data:")) {
                    eventos.add(new JsonPath(linha.substring(5).trim()));
                }
            }

            @Override
            public void onError(Throwable erro) {
            }

            @Override
            public void onComplete() {
            }
        }));
        LabTeste.dormir(500);
    }

    public List<JsonPath> eventos() {
        return eventos;
    }

    public long contar(String tipo) {
        return eventos.stream().filter(e -> tipo.equals(e.getString("tipo"))).count();
    }

    /** Espera até haver {@code quantidade} eventos que satisfazem o filtro. */
    public void aguardar(String oQue, Predicate<JsonPath> filtro, long quantidade, Duration limite) {
        LabTeste.aguardar(oQue, limite, () -> eventos.stream().filter(filtro).count(), n -> n >= quantidade);
    }

    @Override
    public void close() {
        resposta.cancel(true);
        cliente.shutdownNow();
    }
}
