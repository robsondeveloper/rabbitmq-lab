package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ConsumoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.EstadoFilaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.http.LabIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.GetResponse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** Operações AMQP repetidas em várias telas: publicar N mensagens com confirmação, obter em lote, estado da fila. */
@ApplicationScoped
public class OperacoesAmqp {

    public static final Duration ESPERA_CONFIRMACAO = Duration.ofSeconds(5);
    public static final AMQP.BasicProperties PERSISTENTE_TEXTO = new AMQP.BasicProperties.Builder()
            .deliveryMode(2).contentType("text/plain").build();

    @Inject
    ConexoesAmqp conexoes;

    @Inject
    GerenciamentoClient gerenciamento;

    /** Uma mensagem a publicar. */
    public record Envio(String corpo, AMQP.BasicProperties propriedades) {
    }

    /**
     * confirm.select + N × basic.publish + espera os basic.ack/nack (até 5 s). Sem confirmação no prazo:
     * {@link RabbitIndisponivelException} (503) — a quorum queue sem maioria não confirma.
     */
    public PublicacaoDto publicar(String exchange, String routingKey, boolean mandatory, int quantidade, IntFunction<Envio> envio) {
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            return publicar(canal, exchange, routingKey, mandatory, quantidade, envio);
        }
    }

    public PublicacaoDto publicar(CanalInstrumentado canal, String exchange, String routingKey, boolean mandatory, int quantidade,
                                  IntFunction<Envio> envio) {
        canal.ligarConfirmacoes();
        for (int i = 0; i < quantidade; i++) {
            Envio mensagem = envio.apply(i);
            canal.publicar(exchange, routingKey, mandatory, mensagem.propriedades(), mensagem.corpo());
        }
        String caminho = CanalInstrumentado.caminho(exchange, routingKey);
        CanalInstrumentado.Confirmacao confirmacao = canal.esperarConfirmacoes(ESPERA_CONFIRMACAO, caminho);
        int devolvidas = confirmacao.retornos().size();
        if (confirmacao.tempoEsgotado()) {
            ConexoesAmqp.EventoBloqueio bloqueio = conexoes.bloqueioAtivo();
            if (bloqueio != null) {
                throw new RabbitIndisponivelException("Nenhuma confirmação em " + ESPERA_CONFIRMACAO.toSeconds() + " s. "
                        + ConexoesAmqp.explicarBloqueio(bloqueio));
            }
            throw new RabbitIndisponivelException("O broker não confirmou " + (quantidade - confirmacao.acks() - confirmacao.nacks()) + " de "
                    + quantidade + " publicação(ões) em " + ESPERA_CONFIRMACAO.toSeconds() + " s. Numa quorum queue isso acontece quando a "
                    + "maioria das réplicas está fora (2 de 3 nós parados): sem quórum, nada é confirmado. Suba os nós "
                    + "(docker compose start rabbitmq-2 rabbitmq-3) e tente de novo.");
        }
        return new PublicacaoDto(Lab.VHOST + "/" + exchange + "/" + routingKey, quantidade, confirmacao.acks(), confirmacao.nacks(), devolvidas);
    }

    /** Publica pela default exchange (routing key = nome da fila), mensagens persistentes "prefixo-1".."prefixo-N". */
    public PublicacaoDto publicarNaFila(String fila, int quantidade, String prefixo) {
        return publicar("", fila, false, quantidade, i -> new Envio(prefixo + "-" + (i + 1), PERSISTENTE_TEXTO));
    }

    /** basic.get + basic.ack até {@code maximo} mensagens ou a fila esvaziar. */
    public ConsumoDto obterLote(String fila, int maximo) {
        List<String> corpos = new ArrayList<>();
        List<Integer> prioridades = new ArrayList<>();
        Integer restantes = null;
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            for (int i = 0; i < maximo; i++) {
                GetResponse resposta = canal.obter(fila, false, "ack_requeue_false");
                if (resposta == null) {
                    restantes = 0;
                    break;
                }
                canal.ack(resposta.getEnvelope().getDeliveryTag(), fila);
                corpos.add(new String(resposta.getBody(), StandardCharsets.UTF_8));
                prioridades.add(resposta.getProps().getPriority());
                restantes = resposta.getMessageCount();
            }
        }
        return new ConsumoDto(fila, corpos.size(), restantes, corpos, prioridades);
    }

    /** GET /api/queues/lab/<fila>; 503 orientando a preparar se a fila não existe. */
    public EstadoFilaDto estado(String fila) {
        JsonNode no = gerenciamento.getOuNulo(GerenciamentoClient.fila(fila));
        if (no == null) {
            throw new LabIndisponivelException("A fila " + fila + " não existe no vhost lab. Use Preparar dados na tela Início.");
        }
        return estado(no);
    }

    public static EstadoFilaDto estado(JsonNode no) {
        List<EstadoFilaDto.ConsumidorFilaDto> consumidores = new ArrayList<>();
        for (JsonNode consumidor : no.path("consumer_details")) {
            JsonNode prioridade = consumidor.path("arguments").path("x-priority");
            consumidores.add(new EstadoFilaDto.ConsumidorFilaDto(JsonUtils.texto(consumidor, "consumer_tag"),
                    (int) JsonUtils.numero(consumidor, "prefetch_count", 0), JsonUtils.logico(consumidor, "ack_required"),
                    !consumidor.has("active") || JsonUtils.logico(consumidor, "active"),
                    prioridade.isNumber() ? prioridade.asInt() : null));
        }
        String lider = JsonUtils.texto(no, "leader") != null ? JsonUtils.texto(no, "leader") : JsonUtils.texto(no, "node");
        return new EstadoFilaDto(JsonUtils.texto(no, "name"), JsonUtils.texto(no, "type"), JsonUtils.logico(no, "durable"),
                JsonUtils.logico(no, "exclusive"), JsonUtils.logico(no, "auto_delete"), JsonUtils.paraMapa(no.path("arguments")),
                JsonUtils.texto(no, "policy"), JsonUtils.numero(no, "messages", 0), JsonUtils.numero(no, "messages_ready", 0),
                JsonUtils.numero(no, "messages_unacknowledged", 0), lider, JsonUtils.textos(no.path("members")),
                JsonUtils.textos(no.path("online")), JsonUtils.texto(no, "single_active_consumer_tag"), consumidores);
    }

    /** queue.declare passivo: contagem exata e imediata (a API de gerenciamento tem até 5 s de atraso). */
    public long contar(CanalInstrumentado canal, String fila) {
        AMQP.Queue.DeclareOk ok = canal.contarFila(fila);
        return ok == null ? -1 : ok.getMessageCount();
    }
}
