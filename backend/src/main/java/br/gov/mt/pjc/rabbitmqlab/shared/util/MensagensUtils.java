package br.gov.mt.pjc.rabbitmqlab.shared.util;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MensagemDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MorteDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PropriedadesDto;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Envelope;
import com.rabbitmq.client.GetResponse;
import com.rabbitmq.stream.Message;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Converte o que chega do RabbitMQ (AMQP, API de gerenciamento, stream) em {@link MensagemDto}. */
public final class MensagensUtils {

    private MensagensUtils() {
    }

    public static MensagemDto deGet(GetResponse resposta) {
        return deAmqp(resposta.getEnvelope(), resposta.getProps(), resposta.getBody());
    }

    public static MensagemDto deAmqp(Envelope envelope, AMQP.BasicProperties props, byte[] corpo) {
        PropriedadesDto propriedades = propriedades(props);
        List<MorteDto> mortes = XDeathUtils.mortes(propriedades.headers());
        return new MensagemDto(texto(corpo), envelope.getExchange(), envelope.getRoutingKey(), envelope.isRedeliver(),
                envelope.getDeliveryTag(), offsetDeStream(propriedades.headers()), propriedades, mortes, XDeathUtils.resumo(mortes));
    }

    public static PropriedadesDto propriedades(AMQP.BasicProperties props) {
        if (props == null) {
            return new PropriedadesDto(null, null, null, null, null, null, null, null, Map.of());
        }
        return new PropriedadesDto(props.getContentType(), props.getDeliveryMode(), props.getPriority(), props.getExpiration(),
                props.getMessageId(), props.getCorrelationId(), props.getReplyTo(),
                props.getTimestamp() == null ? null : props.getTimestamp().toInstant().toString(),
                XDeathUtils.normalizarCabecalhos(props.getHeaders()));
    }

    /**
     * Mensagem espiada pela API de gerenciamento ({@code POST /api/queues/lab/<fila>/get}): {@code payload},
     * {@code properties}, {@code exchange}, {@code routing_key}, {@code redelivered}.
     */
    public static MensagemDto deGerenciamento(JsonNode no) {
        JsonNode props = no.path("properties");
        Map<String, Object> cabecalhos = JsonUtils.paraMapa(props.path("headers"));
        PropriedadesDto propriedades = new PropriedadesDto(
                JsonUtils.texto(props, "content_type"),
                inteiro(props, "delivery_mode"),
                inteiro(props, "priority"),
                JsonUtils.texto(props, "expiration"),
                JsonUtils.texto(props, "message_id"),
                JsonUtils.texto(props, "correlation_id"),
                JsonUtils.texto(props, "reply_to"),
                props.path("timestamp").isNumber() ? Instant.ofEpochSecond(props.path("timestamp").asLong()).toString() : null,
                cabecalhos);
        List<MorteDto> mortes = XDeathUtils.mortes(cabecalhos);
        return new MensagemDto(JsonUtils.texto(no, "payload"), JsonUtils.texto(no, "exchange"), JsonUtils.texto(no, "routing_key"),
                JsonUtils.logico(no, "redelivered"), null, null, propriedades, mortes, XDeathUtils.resumo(mortes));
    }

    /** Mensagem lida pelo protocolo stream (AMQP 1.0 por dentro: properties e application properties). */
    public static MensagemDto deStream(Message mensagem, long offset, long timestamp) {
        Map<String, Object> cabecalhos = new LinkedHashMap<>();
        if (mensagem.getApplicationProperties() != null) {
            mensagem.getApplicationProperties().forEach((chave, valor) -> cabecalhos.put(chave, String.valueOf(valor)));
        }
        String messageId = mensagem.getProperties() == null ? null : mensagem.getProperties().getMessageIdAsString();
        PropriedadesDto propriedades = new PropriedadesDto(
                mensagem.getProperties() == null ? null : mensagem.getProperties().getContentType(),
                null, null, null, messageId, null, null, Instant.ofEpochMilli(timestamp).toString(), cabecalhos);
        return new MensagemDto(texto(mensagem.getBodyAsBinary()), "", "", false, null, offset, propriedades, List.of(), null);
    }

    /** No consumo AMQP de um stream, o broker informa o offset no cabeçalho x-stream-offset. */
    private static Long offsetDeStream(Map<String, Object> cabecalhos) {
        Object offset = cabecalhos == null ? null : cabecalhos.get("x-stream-offset");
        return offset instanceof Number numero ? numero.longValue() : null;
    }

    /** Propriedades para a CLI e o terminal: só as definidas, com os nomes da API HTTP (delivery_mode, priority...). */
    public static Map<String, Object> propriedadesCli(AMQP.BasicProperties props) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        if (props == null) {
            return mapa;
        }
        if (props.getDeliveryMode() != null) mapa.put("delivery_mode", props.getDeliveryMode());
        if (props.getContentType() != null) mapa.put("content_type", props.getContentType());
        if (props.getPriority() != null) mapa.put("priority", props.getPriority());
        if (props.getExpiration() != null) mapa.put("expiration", props.getExpiration());
        if (props.getMessageId() != null) mapa.put("message_id", props.getMessageId());
        if (props.getCorrelationId() != null) mapa.put("correlation_id", props.getCorrelationId());
        if (props.getReplyTo() != null) mapa.put("reply_to", props.getReplyTo());
        if (props.getHeaders() != null && !props.getHeaders().isEmpty()) {
            mapa.put("headers", XDeathUtils.normalizarCabecalhos(props.getHeaders()));
        }
        return mapa;
    }

    /** "delivery_mode: 2 (persistente)", "priority: 9"... para os cabeçalhos da chamada. */
    public static List<String> descreverPropriedades(AMQP.BasicProperties props) {
        List<String> linhas = new ArrayList<>();
        propriedadesCli(props).forEach((chave, valor) -> {
            String extra = "";
            if ("delivery_mode".equals(chave)) {
                extra = Integer.valueOf(2).equals(valor) ? " (persistente)" : " (transiente)";
            }
            linhas.add(chave + ": " + (valor instanceof Map<?, ?> ? JsonUtils.MAPPER.writeValueAsString(valor) : valor) + extra);
        });
        return linhas;
    }

    public static String texto(byte[] corpo) {
        return corpo == null ? "" : new String(corpo, StandardCharsets.UTF_8);
    }

    private static Integer inteiro(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        return valor.isNumber() ? valor.asInt() : null;
    }
}
