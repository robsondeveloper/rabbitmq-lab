package br.gov.mt.pjc.rabbitmqlab.shared.dtos;

import java.util.Map;

/** Propriedades AMQP 0-9-1 da mensagem (basic properties). O x-death fica também em headers, como chegou. */
public record PropriedadesDto(String contentType, Integer deliveryMode, Integer priority, String expiration, String messageId,
                              String correlationId, String replyTo, String timestamp, Map<String, Object> headers) {
}
