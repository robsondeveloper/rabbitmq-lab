package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.http.DependenciaIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.http.HttpInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.http.PedidoHttp;
import br.gov.mt.pjc.rabbitmqlab.shared.http.Requisicao;
import br.gov.mt.pjc.rabbitmqlab.shared.http.RespostaHttp;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * Cliente da API HTTP de gerenciamento ({@code /api/...}) com o usuário lab_admin. A execução e o registro da chamada
 * ficam no {@link HttpInstrumentado}; aqui se monta a URL, a autenticação e a CLI equivalente
 * ({@code curl -s -u lab_admin 'http://localhost:21672/api/...'}).
 *
 * <p>Com várias URLs configuradas (no compose: os três nós), se uma não responder tenta a próxima: o aluno pode parar o
 * nó 1 e o backend continua enxergando o cluster pelos outros nós.
 */
@ApplicationScoped
public class GerenciamentoClient {

    public static final String JSON = "application/json";

    @Inject
    HttpInstrumentado http;

    @ConfigProperty(name = "rabbitmq.url-gerenciamento")
    String urls;

    @ConfigProperty(name = "rabbitmq.usuario")
    String usuario;

    @ConfigProperty(name = "rabbitmq.senha")
    String senha;

    private List<String> bases;
    private String autorizacao;

    @PostConstruct
    void inicializar() {
        bases = Arrays.stream(urls.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        autorizacao = "Basic " + Base64.getEncoder().encodeToString((usuario + ":" + senha).getBytes(StandardCharsets.UTF_8));
    }

    /** A primeira URL configurada (para logs e mensagens). */
    public String url() {
        return bases.getFirst();
    }

    /** Executa e devolve a resposta qualquer que seja o status (o service decide o que fazer). */
    public RespostaHttp executar(Requisicao requisicao) {
        DependenciaIndisponivelException ultima = null;
        for (String base : bases) {
            try {
                return executarEm(base, requisicao);
            } catch (DependenciaIndisponivelException e) {
                ultima = e;
            }
        }
        throw new RabbitIndisponivelException("A API de gerenciamento não respondeu em nenhum nó (" + String.join(", ", bases)
                + "). " + (ultima == null ? "" : ultima.getMessage()), ultima);
    }

    private RespostaHttp executarEm(String base, Requisicao requisicao) {
        String corpo = requisicao.getCorpo() == null ? null : new String(requisicao.getCorpo(), StandardCharsets.UTF_8);
        PedidoHttp.PedidoHttpBuilder pedido = PedidoHttp.builder()
                .alvo(ChamadaDto.ALVO_GERENCIAMENTO)
                .metodo(requisicao.getMetodo())
                .url(base + requisicao.getCaminho())
                .caminho(requisicao.getCaminho())
                .corpo(requisicao.getCorpo())
                .identidade("usuário " + usuario)
                .cli(requisicao.getCli() != null ? requisicao.getCli()
                        : CliUtils.curlGerenciamento(requisicao.getMetodo(), requisicao.getCaminho(), corpo))
                .statusAceitos(requisicao.getAceitos())
                .aceitarTodos(requisicao.isAceitarTodos())
                .registrada(!requisicao.isSilenciosa())
                .timeout(requisicao.getTimeout() != null ? requisicao.getTimeout() : Duration.ofSeconds(15))
                .servico("RabbitMQ (API de gerenciamento em " + base + ")")
                .cabecalho("Authorization", autorizacao);
        requisicao.getCabecalhos().forEach(pedido::cabecalho);
        if (requisicao.getCorpo() != null) {
            pedido.cabecalho("Content-Type", requisicao.getTipoConteudo() != null ? requisicao.getTipoConteudo() : JSON);
        }
        return http.executar(pedido.build());
    }

    /** Executa e exige sucesso (2xx ou um status aceito); senão lança {@link RecusadoException}. */
    public RespostaHttp exigir(Requisicao requisicao) {
        RespostaHttp resposta = executar(requisicao);
        if (!resposta.sucesso() && !requisicao.getAceitos().contains(resposta.getStatus())) {
            throw new RecusadoException("API de gerenciamento", resposta.getStatus(), null,
                    HttpInstrumentado.mensagemErro(resposta), requisicao.getMetodo(), requisicao.getCaminho());
        }
        return resposta;
    }

    public JsonNode get(String caminho) {
        return exigir(Requisicao.get(caminho)).getJson();
    }

    /** GET que aceita 404: devolve null quando o objeto não existe. */
    public JsonNode getOuNulo(String caminho) {
        RespostaHttp resposta = exigir(Requisicao.get(caminho).aceitar(404));
        return resposta.getStatus() == 404 ? null : resposta.getJson();
    }

    /** PUT/POST com corpo JSON. */
    public RespostaHttp enviar(String metodo, String caminho, Object corpo) {
        return exigir(Requisicao.de(metodo, caminho).texto(CliUtils.json(corpo), JSON));
    }

    public RespostaHttp apagar(String caminho) {
        return exigir(Requisicao.delete(caminho).aceitar(404));
    }

    /** GET em silêncio, sem exceção (health check, espera da subida). */
    public JsonNode silencioso(String caminho) {
        try {
            RespostaHttp resposta = executar(Requisicao.get(caminho).silenciosa().timeout(Duration.ofSeconds(3)));
            return resposta.sucesso() ? resposta.getJson() : null;
        } catch (RabbitIndisponivelException e) {
            return null;
        }
    }

    /** Caminho de uma fila na API: /api/queues/lab/lab.tarefas.emails */
    public static String fila(String nome) {
        return "/api/queues/" + Lab.VHOST + "/" + codificar(nome);
    }

    public static String exchange(String nome) {
        return "/api/exchanges/" + Lab.VHOST + "/" + codificar(nome);
    }

    /** Codifica um segmento de caminho (nomes do lab são seguros; o vhost "/" vira %2F). */
    public static String codificar(String segmento) {
        return java.net.URLEncoder.encode(segmento, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
