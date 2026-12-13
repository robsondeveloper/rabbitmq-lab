package br.gov.mt.pjc.rabbitmqlab.features.observabilidade.services;

import br.gov.mt.pjc.rabbitmqlab.features.observabilidade.dtos.MetricasDto;
import br.gov.mt.pjc.rabbitmqlab.features.observabilidade.dtos.PainelDto;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.http.RespostaHttp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.PrometheusClient;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Módulo 10: taxas e contagens da API de gerenciamento e as mesmas medidas no formato Prometheus. */
@ApplicationScoped
public class ObservabilidadeService {

    public static final int MAX_LINHAS = 200;
    /** Métrica Prometheus por fila → campo equivalente na API de gerenciamento. */
    private static final Map<String, String> EQUIVALENTES = Map.of(
            "rabbitmq_queue_messages_ready", "messages_ready",
            "rabbitmq_queue_messages_unacked", "messages_unacknowledged",
            "rabbitmq_queue_messages", "messages",
            "rabbitmq_queue_consumers", "consumers");

    @Inject
    GerenciamentoClient gerenciamento;

    @Inject
    PrometheusClient prometheus;

    public PainelDto painel() {
        JsonNode overview = gerenciamento.get("/api/overview?columns=message_stats,queue_totals");
        JsonNode estatisticas = overview.path("message_stats");
        PainelDto.TaxasDto taxas = new PainelDto.TaxasDto(taxa(estatisticas, "publish_details"), taxa(estatisticas, "deliver_get_details"),
                taxa(estatisticas, "ack_details"), taxa(estatisticas, "redeliver_details"));
        JsonNode totais = overview.path("queue_totals");
        JsonNode filas = gerenciamento.get("/api/queues/" + Lab.VHOST
                + "?columns=name,type,messages_ready,messages_unacknowledged,consumers,consumer_capacity,consumer_utilisation,message_stats");
        List<PainelDto.FilaPainelDto> lista = new ArrayList<>();
        for (JsonNode fila : filas) {
            String nome = JsonUtils.texto(fila, "name");
            if (!Lab.doLabOuTeste(nome) || "stream".equals(JsonUtils.texto(fila, "type"))) {
                continue;
            }
            JsonNode capacidade = fila.has("consumer_capacity") ? fila.path("consumer_capacity") : fila.path("consumer_utilisation");
            lista.add(new PainelDto.FilaPainelDto(nome, JsonUtils.numero(fila, "messages_ready", 0),
                    JsonUtils.numero(fila, "messages_unacknowledged", 0), JsonUtils.numero(fila, "consumers", 0),
                    capacidade.isNumber() ? JsonUtils.arredondar(capacidade.asDouble(), 2) : null,
                    taxa(fila.path("message_stats"), "publish_details"), taxa(fila.path("message_stats"), "deliver_get_details")));
        }
        return new PainelDto(taxas, new PainelDto.TotaisPainelDto(JsonUtils.numero(totais, "messages", 0),
                JsonUtils.numero(totais, "messages_ready", 0), JsonUtils.numero(totais, "messages_unacknowledged", 0)), lista);
    }

    /**
     * Lê {@code caminho} do endpoint Prometheus do nó 1 e devolve as linhas que contêm {@code filtro}. Se o filtro é uma
     * fila, compara as métricas por fila com a API de gerenciamento.
     */
    public MetricasDto prometheus(String caminho, String filtro) {
        RespostaHttp resposta = prometheus.get(caminho);
        String[] todas = resposta.getTexto() == null ? new String[0] : resposta.getTexto().split("\n");
        List<String> linhas = new ArrayList<>();
        int filtradas = 0;
        for (String linha : todas) {
            boolean comentario = linha.startsWith("#");
            if (filtro == null || filtro.isBlank() ? !comentario : linha.contains(filtro)) {
                filtradas++;
                if (linhas.size() < MAX_LINHAS) {
                    linhas.add(linha);
                }
            }
        }
        List<MetricasDto.ComparacaoDto> comparacao = new ArrayList<>();
        String observacao = null;
        if (filtro != null && Lab.doLabOuTeste(filtro)) {
            JsonNode fila = gerenciamento.getOuNulo(GerenciamentoClient.fila(filtro)
                    + "?columns=name,node,leader,messages,messages_ready,messages_unacknowledged,consumers");
            if (fila != null) {
                String rotulo = "queue=\"" + filtro + "\"";
                for (Map.Entry<String, String> par : EQUIVALENTES.entrySet()) {
                    Double valor = null;
                    for (String linha : todas) {
                        if (linha.startsWith(par.getKey() + "{") && linha.contains(rotulo)) {
                            valor = Double.parseDouble(linha.substring(linha.lastIndexOf(' ') + 1));
                        }
                    }
                    comparacao.add(new MetricasDto.ComparacaoDto(par.getKey(), valor, JsonUtils.numero(fila, par.getValue(), 0), par.getValue()));
                }
                comparacao.sort((a, b) -> a.metrica().compareTo(b.metrica()));
                String no = JsonUtils.texto(fila, "leader") != null ? JsonUtils.texto(fila, "leader") : JsonUtils.texto(fila, "node");
                boolean semMetrica = comparacao.stream().allMatch(c -> c.prometheus() == null);
                observacao = semMetrica && !Lab.NO1.equals(no)
                        ? "O endpoint lido é o do nó 1, e cada nó só exporta as filas que hospeda (a líder de " + filtro + " está em " + no
                        + "). A API de gerenciamento agrega o cluster inteiro."
                        : "A API atualiza a cada 5 s (collect_statistics_interval) e o Prometheus a cada leitura: diferenças pequenas são normais.";
            }
        }
        return new MetricasDto(caminho, todas.length, filtradas, linhas, comparacao, observacao);
    }

    private static double taxa(JsonNode estatisticas, String campo) {
        JsonNode valor = estatisticas.path(campo).path("rate");
        return valor.isNumber() ? JsonUtils.arredondar(valor.asDouble(), 1) : 0;
    }
}
