package br.gov.mt.pjc.rabbitmqlab.shared.http;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MascaraUtils;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.MissingNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Ponto único de instrumentação do HTTP (API de gerenciamento e métricas Prometheus): executa a requisição com o
 * {@code HttpClient} do JDK e registra uma {@link ChamadaDto} (mascarada e truncada) em {@link RegistroChamadas}.
 * O AMQP e o protocolo stream são instrumentados à parte ({@code CanalInstrumentado}, {@code StreamInstrumentado}).
 */
@ApplicationScoped
public class HttpInstrumentado {

    private static final Logger LOG = Logger.getLogger(HttpInstrumentado.class);
    private static final Duration TIMEOUT_PADRAO = Duration.ofSeconds(30);
    /** Cabeçalhos de resposta que o terminal mostra (os demais são ruído). */
    private static final Set<String> CABECALHOS_RESPOSTA = Set.of(
            "content-type", "content-length", "location");

    @Inject
    JsonMapper json;

    @Inject
    RegistroChamadas registro;

    private HttpClient http;

    @PostConstruct
    void inicializar() {
        http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * Executa e devolve a resposta qualquer que seja o status.
     *
     * @throws DependenciaIndisponivelException se o serviço não responder
     */
    public RespostaHttp executar(PedidoHttp pedido) {
        HttpRequest.Builder construtor = HttpRequest.newBuilder(URI.create(pedido.getUrl()))
                .timeout(pedido.getTimeout() == null ? TIMEOUT_PADRAO : pedido.getTimeout());
        pedido.getCabecalhos().forEach(construtor::header);
        construtor.method(pedido.getMetodo(), pedido.getCorpo() == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(pedido.getCorpo()));

        long inicio = System.nanoTime();
        try {
            HttpResponse<byte[]> respostaHttp = http.send(construtor.build(), HttpResponse.BodyHandlers.ofByteArray());
            double duracao = RegistroChamadas.duracaoMs(inicio);
            Map<String, String> cabecalhos = new LinkedHashMap<>();
            respostaHttp.headers().map().forEach((nome, valores) -> {
                if (!valores.isEmpty()) {
                    cabecalhos.put(nome.toLowerCase(Locale.ROOT), valores.getFirst());
                }
            });
            byte[] bytes = respostaHttp.body() == null ? new byte[0] : respostaHttp.body();
            String tipo = cabecalhos.getOrDefault("content-type", "");
            String texto = MascaraUtils.textual(tipo) || tipo.isEmpty() ? new String(bytes, StandardCharsets.UTF_8) : null;
            RespostaHttp resposta = new RespostaHttp(respostaHttp.statusCode(), bytes, texto, lerJson(texto), cabecalhos, duracao);
            LOG.debugf("%s %s -> %d (%.1f ms)", pedido.getMetodo(), pedido.getCaminho(), resposta.getStatus(), duracao);
            boolean esperado = pedido.isAceitarTodos() || resposta.sucesso() || pedido.getStatusAceitos().contains(resposta.getStatus());
            registrar(pedido, resposta.getStatus(), duracao, resposta, esperado ? null : mensagemErro(resposta));
            return resposta;
        } catch (HttpTimeoutException e) {
            registrar(pedido, null, RegistroChamadas.duracaoMs(inicio), null, "Timeout: o " + pedido.getServico() + " não respondeu");
            throw new DependenciaIndisponivelException(pedido.getServico(), base(pedido.getUrl()), true, e);
        } catch (IOException e) {
            registrar(pedido, null, RegistroChamadas.duracaoMs(inicio), null,
                    "Sem resposta do " + pedido.getServico() + ": " + e.getClass().getSimpleName());
            throw new DependenciaIndisponivelException(pedido.getServico(), base(pedido.getUrl()), false, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DependenciaIndisponivelException(pedido.getServico(), base(pedido.getUrl()), false, e);
        }
    }

    /**
     * Mensagem de erro legível. A API de gerenciamento responde {@code {"error": "not_found", "reason": "Object Not Found"}}.
     */
    public static String mensagemErro(RespostaHttp resposta) {
        JsonNode motivo = resposta.getJson().path("reason");
        JsonNode erro = resposta.getJson().path("error");
        if (motivo.isString() && !motivo.asString().isBlank()) {
            return (erro.isString() ? erro.asString() + ": " : "") + motivo.asString();
        }
        if (erro.isString() && !erro.asString().isBlank()) {
            return erro.asString();
        }
        String texto = resposta.getTexto();
        if (texto != null && !texto.isBlank() && texto.length() < 300 && !texto.trim().startsWith("<")) {
            return "HTTP " + resposta.getStatus() + ": " + texto.trim();
        }
        return "HTTP " + resposta.getStatus();
    }

    private void registrar(PedidoHttp pedido, Integer status, double duracao, RespostaHttp resposta, String erro) {
        if (!pedido.isRegistrada() || !RegistroChamadas.ativo()) {
            return;
        }
        registro.registrar(paraChamada(pedido, status, duracao, resposta, erro));
    }

    /** Monta a chamada mascarada. */
    public ChamadaDto paraChamada(PedidoHttp pedido, Integer status, double duracao, RespostaHttp resposta, String erro) {
        List<String> cabecalhos = new ArrayList<>();
        pedido.getCabecalhos().forEach((nome, valor) -> cabecalhos.add(nome + ": " + MascaraUtils.mascararCabecalho(nome, valor)));
        if (resposta != null) {
            resposta.getCabecalhos().forEach((nome, valor) -> {
                if (CABECALHOS_RESPOSTA.contains(nome)) {
                    cabecalhos.add("← " + nome + ": " + valor);
                }
            });
        }
        return new ChamadaDto(
                pedido.getAlvo(),
                pedido.getCli(),
                pedido.getMetodo(),
                pedido.getCaminho(),
                status,
                duracao,
                pedido.getIdentidade(),
                cabecalhos,
                textoCorpo(pedido),
                resposta == null ? null : textoResposta(resposta),
                erro);
    }

    private String textoCorpo(PedidoHttp pedido) {
        if (pedido.getCorpo() == null) {
            return null;
        }
        String tipo = pedido.getCabecalhos().getOrDefault("Content-Type", "");
        if (!MascaraUtils.textual(tipo)) {
            return MascaraUtils.resumoBinario(pedido.getCorpo().length, tipo);
        }
        return formatar(new String(pedido.getCorpo(), StandardCharsets.UTF_8));
    }

    private String textoResposta(RespostaHttp resposta) {
        if (resposta.getTexto() == null) {
            return MascaraUtils.resumoBinario(resposta.getBytes().length, resposta.cabecalho("content-type"));
        }
        if (resposta.getTexto().isBlank()) {
            return null;
        }
        return formatar(resposta.getTexto());
    }

    /** JSON mascarado e compacto; texto cru truncado. */
    private String formatar(String texto) {
        JsonNode no = lerJson(texto);
        return MascaraUtils.truncar(no.isMissingNode() ? texto : json.writeValueAsString(MascaraUtils.mascarar(no)));
    }

    public JsonNode lerJson(String corpo) {
        if (corpo == null || corpo.isBlank()) {
            return MissingNode.getInstance();
        }
        String aparado = corpo.trim();
        if (!aparado.startsWith("{") && !aparado.startsWith("[")) {
            return MissingNode.getInstance();
        }
        try {
            return json.readTree(aparado);
        } catch (JacksonException e) {
            return MissingNode.getInstance();
        }
    }

    private static String base(String url) {
        URI uri = URI.create(url);
        return uri.getScheme() + "://" + uri.getAuthority();
    }
}
