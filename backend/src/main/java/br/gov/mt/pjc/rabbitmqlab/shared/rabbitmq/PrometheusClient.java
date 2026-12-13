package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.http.DependenciaIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.http.HttpInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.http.PedidoHttp;
import br.gov.mt.pjc.rabbitmqlab.shared.http.RespostaHttp;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;

/**
 * Lê as métricas do plugin rabbitmq_prometheus (porta 15692, só na rede interna do compose). A CLI equivalente roda
 * dentro do nó 1 ({@code docker exec ... wget -qO- http://localhost:15692/metrics}).
 */
@ApplicationScoped
public class PrometheusClient {

    @Inject
    HttpInstrumentado http;

    @ConfigProperty(name = "rabbitmq.url-prometheus")
    String url;

    public RespostaHttp get(String caminho) {
        try {
            RespostaHttp resposta = http.executar(PedidoHttp.builder()
                    .alvo(ChamadaDto.ALVO_PROMETHEUS)
                    .metodo("GET")
                    .url(url + caminho)
                    .caminho(caminho)
                    .identidade("anônimo (endpoint de métricas sem autenticação)")
                    .cli(CliUtils.wgetPrometheus(caminho))
                    .timeout(Duration.ofSeconds(10))
                    .servico("endpoint Prometheus do RabbitMQ")
                    .build());
            if (!resposta.sucesso()) {
                throw new RecusadoException("Prometheus", resposta.getStatus(), null, HttpInstrumentado.mensagemErro(resposta), "GET", caminho);
            }
            return resposta;
        } catch (DependenciaIndisponivelException e) {
            throw new RabbitIndisponivelException("O endpoint Prometheus (" + url + ") não respondeu. Ele só existe na rede interna do "
                    + "compose: com o backend em ./mvnw quarkus:dev no host ele não é alcançável (use o backend do compose).", e);
        }
    }
}
