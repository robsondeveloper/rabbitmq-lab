package br.gov.mt.pjc.rabbitmqlab.features.consumidores.services;

import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.ConsumidorDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.ConsumidorRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.enums.ModoConsumidorEnum;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.enums.TipoEventoEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MensagemDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CanalInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CodigosAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.StreamInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MascaraUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MensagensUtils;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.DefaultConsumer;
import com.rabbitmq.client.Envelope;
import com.rabbitmq.client.ShutdownSignalException;
import com.rabbitmq.stream.OffsetSpecification;
import lombok.Getter;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Um consumidor que roda no backend com canal próprio (na conexão "consumidores simulados"). Cada entrega, ack, nack,
 * reject e resposta vira um evento da sessão, com a chamada AMQP (ou stream) correspondente.
 *
 * <p>Dois "envelopes" sobre o mesmo canal: {@code canalRequisicao} registra no terminal da requisição que iniciou ou
 * parou o consumidor (basic.qos, basic.consume, basic.cancel); {@code canalEventos} guarda a chamada para o evento SSE.
 */
public class ConsumidorSimulado {

    public static final String CABECALHO_TENTATIVAS = "x-tentativas";

    @Getter
    private final String nome;
    @Getter
    private final String fila;
    @Getter
    private final ModoConsumidorEnum modo;
    private final int prefetch;
    private final long atrasoMs;
    private final Integer prioridade;
    private final int maxTentativas;
    private final String offset;
    @Getter
    private final String tag;
    private final SessaoConsumidores sessao;

    private final AtomicLong recebidas = new AtomicLong();
    private final AtomicLong confirmadas = new AtomicLong();
    private final AtomicLong rejeitadas = new AtomicLong();
    private final AtomicReference<ChamadaDto> ultima = new AtomicReference<>();

    private CanalInstrumentado canalEventos;
    private CanalInstrumentado canalRequisicao;
    private com.rabbitmq.stream.Consumer consumidorStream;
    private volatile boolean parando;
    private volatile boolean abrupto;

    public ConsumidorSimulado(ConsumidorRequestDto pedido, SessaoConsumidores sessao) {
        this.nome = pedido.nome();
        this.fila = pedido.fila();
        this.modo = pedido.modo();
        this.prefetch = pedido.prefetch();
        this.atrasoMs = pedido.atrasoMs();
        this.prioridade = pedido.prioridade();
        this.maxTentativas = pedido.maxTentativas() == null ? 3 : pedido.maxTentativas();
        this.offset = pedido.offset();
        this.sessao = sessao;
        this.tag = nome + "-" + sessao.getId().substring(0, Math.min(4, sessao.getId().length()));
    }

    // ------------------------------------------------------------------ início e parada

    /** basic.qos + basic.consume (as chamadas vão para {@code registroRequisicao}, o terminal da requisição). */
    public void iniciarAmqp(ConexoesAmqp conexoes, Consumer<ChamadaDto> registroRequisicao) {
        String identidade = conexoes.identidadeApp() + " (consumer " + nome + ")";
        Channel canal = ConexoesAmqp.abrirCanal(conexoes.conexao(ConexoesAmqp.Uso.CONSUMIDORES));
        canalEventos = new CanalInstrumentado(() -> canal, identidade, ultima::set);
        canalRequisicao = new CanalInstrumentado(() -> canal, identidade, registroRequisicao);
        boolean autoAck = modo == ModoConsumidorEnum.AUTO_ACK;
        if (!autoAck) {
            canalRequisicao.qos(prefetch, fila);
        }
        Map<String, Object> argumentos = prioridade == null ? Map.of() : Map.of("x-priority", prioridade);
        canalRequisicao.consumir(fila, autoAck, tag, argumentos, new DefaultConsumer(canal) {
            @Override
            public void handleDelivery(String consumerTag, Envelope envelope, AMQP.BasicProperties props, byte[] corpo) {
                entregar(envelope, props, corpo);
            }

            @Override
            public void handleCancel(String consumerTag) {
                parando = true;
                sessao.getConsumidores().remove(nome);
                sessao.emitir(TipoEventoEnum.CANCELADO_PELO_BROKER, nome, fila, null,
                        "O broker cancelou o consumidor (basic.cancel do servidor): a fila foi apagada ou o nó dela saiu do ar", null);
            }

            @Override
            public void handleShutdownSignal(String consumerTag, ShutdownSignalException sinal) {
                if (!parando) {
                    CodigosAmqp.Fechamento fechamento = CodigosAmqp.fechamento(sinal);
                    sessao.emitir(TipoEventoEnum.ERRO, nome, fila, null, "Canal fechado: "
                            + (fechamento == null ? sinal.getMessage() : fechamento.codigo() + " " + fechamento.texto())
                            + (sinal.isHardError() ? ". A conexão caiu: o cliente tenta reconectar em outro nó e recriar o consumidor." : ""), null);
                }
            }

            @Override
            public void handleRecoverOk(String consumerTag) {
                sessao.emitir(TipoEventoEnum.INICIADO, nome, fila, null, "Consumidor recuperado após a reconexão (recuperação automática do cliente)", null);
            }
        });
        sessao.emitir(TipoEventoEnum.INICIADO, nome, fila, null, descricaoInicio(), null);
    }

    /** subscribe do protocolo stream a partir do offset pedido. */
    public void iniciarStream(StreamInstrumentado streams, Consumer<ChamadaDto> registroRequisicao) {
        OffsetSpecification especificacao = offset(offset);
        String descricao = offset == null || offset.isBlank() ? "next" : offset;
        long inicio = System.nanoTime();
        consumidorStream = streams.consumidorContinuo(fila, especificacao, (contexto, mensagem) -> {
            if (parando) {
                return;
            }
            recebidas.incrementAndGet();
            MensagemDto dto = MensagensUtils.deStream(mensagem, contexto.offset(), contexto.timestamp());
            sessao.emitir(TipoEventoEnum.ENTREGA, nome, fila, dto, "offset " + contexto.offset() + " (ler não apaga: o stream guarda tudo)",
                    new ChamadaDto(ChamadaDto.ALVO_STREAM, CliUtils.semEquivalente("o broker empurra os chunks do stream ao consumidor (deliver)"),
                            ChamadaDto.METODO_EVENTO, Lab.VHOST + "/" + fila, null, 0, "consumer " + nome,
                            List.of("offset: " + contexto.offset()), MascaraUtils.truncar(dto.corpo(), 500), null, null));
            dormir();
            confirmadas.incrementAndGet();
        });
        registroRequisicao.accept(new ChamadaDto(ChamadaDto.ALVO_STREAM, CliUtils.semEquivalente("subscribe abre um consumidor no protocolo "
                + "stream a partir de " + descricao + "; para ver: " + CliUtils.rabbitmqStreams("list_stream_consumers --vhost " + Lab.VHOST)),
                "subscribe", Lab.VHOST + "/" + fila, StreamInstrumentado.OK, (System.nanoTime() - inicio) / 1e6, streams.identidade(),
                List.of("offset: " + descricao), null, null, null));
        sessao.emitir(TipoEventoEnum.INICIADO, nome, fila, null, "Consumidor do protocolo stream a partir de " + descricao, null);
    }

    /**
     * Parada normal: basic.cancel (as mensagens sem ack voltam à fila). Abrupta: fecha o canal de repente, sem
     * terminar o que já recebeu (simula a queda do processo).
     */
    public void parar(boolean deRepente, Consumer<ChamadaDto> registroRequisicao) {
        if (parando) {
            return;
        }
        parando = true;
        abrupto = deRepente;
        long pendentes = pendentes();
        if (consumidorStream != null) {
            consumidorStream.close();
            sessao.emitir(TipoEventoEnum.PARADO, nome, fila, null, "Consumidor do stream fechado após " + recebidas.get() + " mensagens", null);
            return;
        }
        if (deRepente) {
            canalRequisicao.abortar();
            if (registroRequisicao != null) {
                registroRequisicao.accept(new ChamadaDto(ChamadaDto.ALVO_AMQP, CliUtils.semEquivalente("o canal foi fechado sem basic.cancel: "
                        + "o broker devolve à fila as mensagens entregues e não confirmadas (redelivered=true)"), "channel.close",
                        CanalInstrumentado.caminho(fila), null, 0, canalRequisicao.identidade(), List.of("abrupto: true"), null,
                        "canal fechado de repente", null));
            }
            sessao.emitir(TipoEventoEnum.PARADO, nome, fila, null, "Canal fechado de repente: " + pendentes
                    + " mensagem(ns) recebida(s) e sem ack voltam para a fila"
                    + (modo == ModoConsumidorEnum.AUTO_ACK ? " (no AUTO_ACK não há o que voltar: o que estava no cliente se perdeu)" : ""), null);
            return;
        }
        CanalInstrumentado canal = registroRequisicao == null ? canalEventos : canalRequisicao;
        try {
            canal.cancelar(tag, fila);
        } catch (RuntimeException e) {
            // canal já fechado (nó caiu, broker cancelou)
        }
        canalEventos.close();
        sessao.emitir(TipoEventoEnum.PARADO, nome, fila, null, "basic.cancel: " + recebidas.get() + " recebidas, " + confirmadas.get()
                + " confirmadas", registroRequisicao == null ? ultima.getAndSet(null) : null);
    }

    // ------------------------------------------------------------------ entregas

    private void entregar(Envelope envelope, AMQP.BasicProperties props, byte[] corpo) {
        if (parando && abrupto) {
            return;
        }
        recebidas.incrementAndGet();
        MensagemDto mensagem = MensagensUtils.deAmqp(envelope, props, corpo);
        List<String> cabecalhos = new ArrayList<>(List.of("consumer_tag: " + tag, "delivery_tag: " + envelope.getDeliveryTag(),
                "redelivered: " + envelope.isRedeliver()));
        if (mensagem.resumoMortes() != null) {
            cabecalhos.add("x-death: " + mensagem.resumoMortes());
        }
        sessao.emitir(TipoEventoEnum.ENTREGA, nome, fila, mensagem, (envelope.isRedeliver() ? "reentrega" : "entrega")
                        + (atrasoMs > 0 ? "; processando por " + atrasoMs + " ms" : ""),
                new ChamadaDto(ChamadaDto.ALVO_AMQP, CliUtils.semEquivalente("basic.deliver é empurrado pelo broker ao consumidor"),
                        ChamadaDto.METODO_EVENTO, CanalInstrumentado.caminho(fila), null, 0, "consumer " + nome, cabecalhos,
                        MascaraUtils.truncar(mensagem.corpo(), 500), null, null));
        dormir();
        if (parando && abrupto) {
            return;
        }
        long entrega = envelope.getDeliveryTag();
        try {
            switch (modo) {
                case ACK -> {
                    canalEventos.ack(entrega, fila);
                    confirmadas.incrementAndGet();
                    emitirUltima(TipoEventoEnum.ACK, "processada e confirmada");
                }
                case NACK_REQUEUE -> {
                    canalEventos.nack(entrega, true, fila);
                    rejeitadas.incrementAndGet();
                    emitirUltima(TipoEventoEnum.NACK, "basic.nack requeue=true: volta para a fila (redelivered=true)");
                }
                case REJECT -> {
                    canalEventos.reject(entrega, false, fila);
                    rejeitadas.incrementAndGet();
                    emitirUltima(TipoEventoEnum.REJEICAO, "basic.reject requeue=false: descartada ou enviada à DLX da fila");
                }
                case REJECT_REQUEUE -> {
                    canalEventos.reject(entrega, true, fila);
                    rejeitadas.incrementAndGet();
                    emitirUltima(TipoEventoEnum.REJEICAO, "basic.reject requeue=true: volta para a fila (numa quorum queue, conta para o delivery-limit)");
                }
                case AUTO_ACK -> confirmadas.incrementAndGet();
                case RETENTAR -> retentar(entrega, props, mensagem);
                case FRETE -> responderFrete(entrega, props, mensagem);
                default -> {
                }
            }
        } catch (RuntimeException e) {
            if (!parando) {
                sessao.emitir(TipoEventoEnum.ERRO, nome, fila, null, e.getMessage(), ultima.getAndSet(null));
            }
        }
    }

    /** Falha sempre: até maxTentativas voltas pela fila de espera (TTL 5 s), depois basic.reject para a DLQ. */
    private void retentar(long entrega, AMQP.BasicProperties props, MensagemDto mensagem) {
        int tentativas = tentativas(props);
        if (tentativas < maxTentativas) {
            Map<String, Object> cabecalhos = new HashMap<>();
            cabecalhos.put(CABECALHO_TENTATIVAS, tentativas + 1);
            AMQP.BasicProperties novas = new AMQP.BasicProperties.Builder().deliveryMode(2)
                    .contentType(props.getContentType()).messageId(props.getMessageId()).headers(cabecalhos).build();
            canalEventos.publicar(Lab.EX_DLX, Lab.RK_ESPERA, false, novas, mensagem.corpo());
            ChamadaDto publicacao = ultima.getAndSet(null);
            canalEventos.ack(entrega, fila);
            rejeitadas.incrementAndGet();
            sessao.emitir(TipoEventoEnum.REPUBLICADA, nome, fila, null, "Falhou (tentativa " + (tentativas + 1) + " de " + maxTentativas
                    + "): republicada em " + Lab.EX_DLX + " com routing key " + Lab.RK_ESPERA + " → " + Lab.PAGAMENTOS_ESPERA
                    + " (TTL " + Lab.TTL_ESPERA_MS / 1000 + " s) → volta para " + fila + "; a original recebeu basic.ack", publicacao);
        } else {
            canalEventos.reject(entrega, false, fila);
            rejeitadas.incrementAndGet();
            emitirUltima(TipoEventoEnum.REJEICAO, "Esgotou " + maxTentativas + " tentativas: basic.reject requeue=false → DLX da fila ("
                    + Lab.EX_DLX + ", routing key " + Lab.RK_DLQ + ") → " + Lab.DLQ_PAGAMENTOS);
        }
    }

    /** Servidor RPC: lê {cep, pesoKg}, responde em reply_to (default exchange) com o mesmo correlation_id e confirma. */
    private void responderFrete(long entrega, AMQP.BasicProperties props, MensagemDto mensagem) {
        if (props.getReplyTo() == null) {
            canalEventos.reject(entrega, false, fila);
            rejeitadas.incrementAndGet();
            emitirUltima(TipoEventoEnum.REJEICAO, "Consulta sem reply_to: não há para onde responder (rejeitada)");
            return;
        }
        JsonNode consulta;
        try {
            consulta = JsonUtils.de(mensagem.corpo());
        } catch (RuntimeException e) {
            consulta = JsonUtils.objeto();
        }
        String cep = JsonUtils.texto(consulta, "cep");
        double peso = JsonUtils.decimal(consulta, "pesoKg", 1);
        TabelaFrete.Cotacao cotacao = TabelaFrete.cotar(cep, peso);
        String resposta = JsonUtils.MAPPER.writeValueAsString(Lab.mapa("cep", cep, "pesoKg", peso, "valor", cotacao.valor(),
                "prazoDias", cotacao.prazoDias(), "respondidoEm", Instant.now().toString(), "servidor", nome));
        AMQP.BasicProperties propsResposta = new AMQP.BasicProperties.Builder().correlationId(props.getCorrelationId())
                .contentType("application/json").build();
        canalEventos.publicar("", props.getReplyTo(), false, propsResposta, resposta);
        ChamadaDto publicacao = ultima.getAndSet(null);
        canalEventos.ack(entrega, fila);
        confirmadas.incrementAndGet();
        sessao.emitir(TipoEventoEnum.RESPOSTA, nome, fila, null, "Respondeu " + props.getCorrelationId() + " em " + props.getReplyTo()
                + ": R$ " + cotacao.valor() + ", " + cotacao.prazoDias() + " dias", publicacao);
    }

    // ------------------------------------------------------------------ apoio

    private void emitirUltima(TipoEventoEnum tipo, String detalhe) {
        sessao.emitir(tipo, nome, fila, null, detalhe, ultima.getAndSet(null));
    }

    private void dormir() {
        if (atrasoMs <= 0) {
            return;
        }
        try {
            Thread.sleep(atrasoMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static int tentativas(AMQP.BasicProperties props) {
        Object valor = props.getHeaders() == null ? null : props.getHeaders().get(CABECALHO_TENTATIVAS);
        return valor instanceof Number numero ? numero.intValue() : 0;
    }

    /** first | last | next | offset:<n> | timestamp:<ISO-8601>. */
    public static OffsetSpecification offset(String texto) {
        if (texto == null || texto.isBlank() || texto.equals("next")) {
            return OffsetSpecification.next();
        }
        if (texto.equals("first")) {
            return OffsetSpecification.first();
        }
        if (texto.equals("last")) {
            return OffsetSpecification.last();
        }
        if (texto.startsWith("offset:")) {
            try {
                return OffsetSpecification.offset(Long.parseLong(texto.substring(7).trim()));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Offset inválido: use offset:<número>, por exemplo offset:10");
            }
        }
        if (texto.startsWith("timestamp:")) {
            try {
                return OffsetSpecification.timestamp(Instant.parse(texto.substring(10).trim()).toEpochMilli());
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Timestamp inválido: use timestamp:<ISO-8601>, por exemplo timestamp:2026-12-13T15:00:00Z");
            }
        }
        throw new IllegalArgumentException("Offset inválido: first, last, next, offset:<n> ou timestamp:<ISO-8601>");
    }

    private String descricaoInicio() {
        return modo.getDescricao() + (modo == ModoConsumidorEnum.AUTO_ACK ? "" : "; prefetch " + (prefetch == 0 ? "ilimitado" : prefetch))
                + (atrasoMs > 0 ? "; " + atrasoMs + " ms por mensagem" : "") + (prioridade == null ? "" : "; x-priority " + prioridade)
                + (modo == ModoConsumidorEnum.RETENTAR ? "; até " + maxTentativas + " tentativas" : "");
    }

    public long pendentes() {
        return modo == ModoConsumidorEnum.AUTO_ACK || modo == ModoConsumidorEnum.STREAM ? 0
                : Math.max(0, recebidas.get() - confirmadas.get() - rejeitadas.get());
    }

    public ConsumidorDto dto() {
        return new ConsumidorDto(nome, fila, modo.name(), prefetch, atrasoMs, prioridade, tag, recebidas.get(), confirmadas.get(),
                rejeitadas.get(), pendentes());
    }
}
