package br.gov.mt.pjc.rabbitmqlab.features.streams.services;

import br.gov.mt.pjc.rabbitmqlab.features.streams.dtos.EstadoStreamsDto;
import br.gov.mt.pjc.rabbitmqlab.features.streams.dtos.LeituraStreamDto;
import br.gov.mt.pjc.rabbitmqlab.features.streams.dtos.LeituraStreamRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.streams.dtos.PublicacaoStreamDto;
import br.gov.mt.pjc.rabbitmqlab.features.streams.enums.ProtocoloLeituraEnum;
import br.gov.mt.pjc.rabbitmqlab.features.streams.enums.TipoOffsetEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MensagemDto;
import br.gov.mt.pjc.rabbitmqlab.shared.http.LabIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CanalInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.StreamInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MensagensUtils;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.DefaultConsumer;
import com.rabbitmq.client.Envelope;
import com.rabbitmq.stream.OffsetSpecification;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Módulo 7: stream (log append-only), leitura por offset sem apagar, offset armazenado e super stream. */
@ApplicationScoped
public class StreamsService {

    private static final Duration OCIOSO = Duration.ofMillis(1500);
    private static final String[] TIPOS = {"criado", "pago", "enviado", "entregue"};
    private static final AtomicLong SEQUENCIA = new AtomicLong(System.currentTimeMillis() / 1000 % 100000);

    @Inject
    StreamInstrumentado streams;

    @Inject
    ConexoesAmqp conexoes;

    @Inject
    GerenciamentoClient gerenciamento;

    public EstadoStreamsDto estado() {
        JsonNode filas = gerenciamento.get("/api/queues/" + Lab.VHOST + "?columns=name,type,messages,leader,node,members,arguments");
        EstadoStreamsDto.StreamDto principal = null;
        List<EstadoStreamsDto.StreamDto> particoes = new ArrayList<>();
        for (JsonNode fila : filas) {
            String nome = JsonUtils.texto(fila, "name");
            if (!"stream".equals(JsonUtils.texto(fila, "type"))) {
                continue;
            }
            EstadoStreamsDto.StreamDto dto = new EstadoStreamsDto.StreamDto(nome, JsonUtils.numero(fila, "messages", 0),
                    JsonUtils.texto(fila, "leader") != null ? JsonUtils.texto(fila, "leader") : JsonUtils.texto(fila, "node"),
                    JsonUtils.textos(fila.path("members")), JsonUtils.paraMapa(fila.path("arguments")));
            if (Lab.EVENTOS.equals(nome)) {
                principal = dto;
            } else if (nome.startsWith(Lab.EVENTOS_PARTICIONADOS + "-")) {
                particoes.add(dto);
            }
        }
        if (principal == null) {
            throw new LabIndisponivelException("O stream " + Lab.EVENTOS + " não existe. Use Preparar dados na tela Início.");
        }
        particoes.sort((a, b) -> a.nome().compareTo(b.nome()));
        return new EstadoStreamsDto(principal, particoes);
    }

    /** Eventos "evento-N pedido P tipo"; no super stream a chave de roteamento é o id do pedido. */
    public PublicacaoStreamDto publicar(int quantidade, boolean superStream) {
        List<String> corpos = new ArrayList<>();
        List<String> pedidos = new ArrayList<>();
        for (int i = 0; i < quantidade; i++) {
            long numero = SEQUENCIA.incrementAndGet();
            String pedido = String.valueOf(1001 + (i % 10));
            pedidos.add(pedido);
            corpos.add("evento-" + numero + " pedido " + pedido + " " + TIPOS[(i / 10) % TIPOS.length]);
        }
        String destino = superStream ? Lab.EVENTOS_PARTICIONADOS : Lab.EVENTOS;
        Map<String, Integer> particoes = streams.publicar(destino, corpos, superStream ? pedidos::get : null);
        int confirmadas = particoes.values().stream().mapToInt(Integer::intValue).sum();
        return new PublicacaoStreamDto(destino, quantidade, confirmadas, superStream ? particoes : Map.of());
    }

    public LeituraStreamDto ler(LeituraStreamRequestDto pedido) {
        ProtocoloLeituraEnum protocolo = pedido.protocolo() == null ? ProtocoloLeituraEnum.STREAM : pedido.protocolo();
        if (protocolo == ProtocoloLeituraEnum.AMQP) {
            if (pedido.offset() == TipoOffsetEnum.ARMAZENADO || pedido.superStream()) {
                throw new IllegalArgumentException("Offset armazenado e super stream só existem no protocolo STREAM: por AMQP o próprio "
                        + "cliente precisa guardar a posição");
            }
            return lerAmqp(pedido);
        }
        String stream = pedido.superStream() ? Lab.EVENTOS_PARTICIONADOS : Lab.EVENTOS;
        OffsetSpecification especificacao = switch (pedido.offset()) {
            case FIRST -> OffsetSpecification.first();
            case LAST -> OffsetSpecification.last();
            case NEXT -> OffsetSpecification.next();
            case OFFSET -> OffsetSpecification.offset(numero(pedido.valor()));
            case TIMESTAMP -> OffsetSpecification.timestamp(instante(pedido.valor()).toEpochMilli());
            case ARMAZENADO -> OffsetSpecification.first();
        };
        if (pedido.offset() == TipoOffsetEnum.ARMAZENADO && (pedido.consumidor() == null || pedido.consumidor().isBlank())) {
            throw new IllegalArgumentException("Para ler do offset armazenado, informe o nome do consumidor");
        }
        StreamInstrumentado.Leitura leitura = streams.ler(stream, especificacao, descricao(pedido), pedido.maximo(), OCIOSO,
                pedido.consumidor(), pedido.armazenar(), pedido.superStream());
        List<LeituraStreamDto.EventoLidoDto> mensagens = leitura.mensagens().stream()
                .map(lida -> evento(lida.mensagem(), lida.particao())).toList();
        return montar(mensagens, leitura.offsetArmazenado());
    }

    /** basic.qos + basic.consume com x-stream-offset (ack manual é obrigatório em streams por AMQP). */
    private LeituraStreamDto lerAmqp(LeituraStreamRequestDto pedido) {
        Object offset = switch (pedido.offset()) {
            case FIRST -> "first";
            case LAST -> "last";
            case NEXT -> "next";
            case OFFSET -> numero(pedido.valor());
            case TIMESTAMP -> Date.from(instante(pedido.valor()));
            default -> "first";
        };
        LinkedBlockingQueue<MensagemDto> recebidas = new LinkedBlockingQueue<>();
        AtomicLong ultima = new AtomicLong(System.nanoTime());
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            canal.qos(Math.min(pedido.maximo(), 100), Lab.EVENTOS);
            String tag = "leitura-amqp-" + System.nanoTime() % 100000;
            canal.consumir(Lab.EVENTOS, false, tag, Map.of("x-stream-offset", offset), new DefaultConsumer(canal.canal()) {
                @Override
                public void handleDelivery(String consumerTag, Envelope envelope, AMQP.BasicProperties props, byte[] corpo) {
                    if (recebidas.size() < pedido.maximo()) {
                        recebidas.add(MensagensUtils.deAmqp(envelope, props, corpo));
                        ultima.set(System.nanoTime());
                    }
                    try {
                        getChannel().basicAck(envelope.getDeliveryTag(), false);
                    } catch (Exception e) {
                        // canal fechando
                    }
                }
            });
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            while (recebidas.size() < pedido.maximo() && System.nanoTime() < limite && System.nanoTime() - ultima.get() < OCIOSO.toNanos()) {
                dormir();
            }
            canal.cancelar(tag, Lab.EVENTOS);
        }
        List<LeituraStreamDto.EventoLidoDto> mensagens = new ArrayList<>(recebidas).stream().map(m -> evento(m, null)).toList();
        return montar(mensagens, null);
    }

    private static LeituraStreamDto montar(List<LeituraStreamDto.EventoLidoDto> mensagens, Long armazenado) {
        Long inicial = mensagens.isEmpty() ? null : mensagens.getFirst().offset();
        Long fim = mensagens.isEmpty() ? null : mensagens.getLast().offset();
        return new LeituraStreamDto(mensagens, armazenado, inicial, fim);
    }

    private static LeituraStreamDto.EventoLidoDto evento(MensagemDto mensagem, String particao) {
        return new LeituraStreamDto.EventoLidoDto(mensagem.offset(), mensagem.propriedades().timestamp(), mensagem.corpo(), particao);
    }

    private static String descricao(LeituraStreamRequestDto pedido) {
        return switch (pedido.offset()) {
            case OFFSET -> "offset " + pedido.valor();
            case TIMESTAMP -> "timestamp " + pedido.valor();
            case ARMAZENADO -> "armazenado";
            default -> pedido.offset().name().toLowerCase();
        };
    }

    private static long numero(String valor) {
        try {
            return Long.parseLong(valor == null ? "" : valor.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Para OFFSET, informe em valor um número inteiro (ex.: 10)");
        }
    }

    private static Instant instante(String valor) {
        try {
            return Instant.parse(valor == null ? "" : valor.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Para TIMESTAMP, informe em valor uma data ISO-8601 (ex.: 2026-12-13T15:00:00Z)");
        }
    }

    private static void dormir() {
        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
