package br.gov.mt.pjc.rabbitmqlab.features.dlx.services;

import br.gov.mt.pjc.rabbitmqlab.features.dlx.dtos.EstadoDlxDto;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MensagemDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.http.Requisicao;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.OperacoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MensagensUtils;
import com.rabbitmq.client.AMQP;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Módulo 5: TTL, dead letter exchange (argumento e policy), x-max-length, delivery-limit e retentativa com espera. */
@ApplicationScoped
public class DlxService {

    /** Padrão do delivery-limit das quorum queues desde o 4.0. */
    public static final int DELIVERY_LIMIT_PADRAO = 20;
    public static final List<String> FILAS = List.of(Lab.PAGAMENTOS, Lab.PAGAMENTOS_ESPERA, Lab.DLQ_PAGAMENTOS, Lab.TAREFAS_EMAILS,
            Lab.TAREFAS_RELATORIOS, Lab.TAREFAS_NOTAS, Lab.DLQ_TAREFAS);

    @Inject
    GerenciamentoClient gerenciamento;

    @Inject
    OperacoesAmqp operacoes;

    public EstadoDlxDto estado() {
        JsonNode filas = gerenciamento.get("/api/queues/" + Lab.VHOST
                + "?columns=name,type,arguments,policy,messages_ready,messages_unacknowledged,effective_policy_definition");
        List<EstadoDlxDto.FilaDlxDto> lista = new ArrayList<>();
        for (String nome : FILAS) {
            for (JsonNode fila : filas) {
                if (!nome.equals(JsonUtils.texto(fila, "name"))) {
                    continue;
                }
                String tipo = JsonUtils.texto(fila, "type");
                JsonNode limite = fila.path("arguments").path("x-delivery-limit");
                Integer deliveryLimit = limite.isNumber() ? Integer.valueOf(limite.asInt())
                        : "quorum".equals(tipo) ? DELIVERY_LIMIT_PADRAO : null;
                Lab.FilaLab definicao = Lab.fila(nome);
                lista.add(new EstadoDlxDto.FilaDlxDto(nome, definicao == null ? null : definicao.papel(), tipo,
                        JsonUtils.paraMapa(fila.path("arguments")), JsonUtils.texto(fila, "policy"),
                        JsonUtils.numero(fila, "messages_ready", 0), JsonUtils.numero(fila, "messages_unacknowledged", 0), deliveryLimit));
            }
        }
        return new EstadoDlxDto(lista);
    }

    public PublicacaoDto publicar(String fila, int quantidade, Integer expiracaoMs, String corpo) {
        String base = corpo == null || corpo.isBlank() ? "pagamento" : corpo;
        return operacoes.publicar("", fila, false, quantidade, i -> {
            AMQP.BasicProperties.Builder props = new AMQP.BasicProperties.Builder().deliveryMode(2).contentType("text/plain")
                    .messageId("msg-" + System.currentTimeMillis() % 100000 + "-" + (i + 1));
            if (expiracaoMs != null && expiracaoMs > 0) {
                props.expiration(String.valueOf(expiracaoMs));
            }
            return new OperacoesAmqp.Envio(quantidade == 1 ? base : base + "-" + (i + 1), props.build());
        });
    }

    /** Espia sem consumir: POST /api/queues/lab/<fila>/get com ackmode ack_requeue_true. */
    public List<MensagemDto> mensagens(String fila, int quantidade) {
        String caminho = GerenciamentoClient.fila(fila) + "/get";
        Map<String, Object> corpo = Lab.mapa("count", quantidade, "ackmode", "ack_requeue_true", "encoding", "auto", "truncate", 50_000);
        JsonNode resposta = gerenciamento.exigir(Requisicao.post(caminho).texto(CliUtils.json(corpo), GerenciamentoClient.JSON)
                .cli(CliUtils.obter(fila, quantidade, "ack_requeue_true"))).getJson();
        List<MensagemDto> mensagens = new ArrayList<>();
        for (JsonNode mensagem : resposta) {
            mensagens.add(MensagensUtils.deGerenciamento(mensagem));
        }
        return mensagens;
    }
}
