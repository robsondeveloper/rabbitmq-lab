package br.gov.mt.pjc.rabbitmqlab.features.consumidores.enums;

import lombok.Getter;

/** Como o consumidor simulado trata cada entrega. */
@Getter
public enum ModoConsumidorEnum {
    ACK("Processa e confirma (basic.ack)"),
    NACK_REQUEUE("Recusa e devolve à fila (basic.nack requeue=true): não conta para o delivery-limit desde o 4.3"),
    REJECT("Rejeita sem devolver (basic.reject requeue=false): vai para a DLX, se houver"),
    REJECT_REQUEUE("Rejeita e devolve (basic.reject requeue=true): conta para o delivery-limit da quorum queue"),
    AUTO_ACK("Sem ack: o broker considera entregue ao enviar (no_ack=true)"),
    RETENTAR("Falha sempre: republica na fila de espera (TTL) até maxTentativas e então rejeita para a DLQ"),
    FRETE("Servidor RPC: responde em reply_to com o correlation_id"),
    STREAM("Consumidor do protocolo stream a partir de um offset");

    private final String descricao;

    ModoConsumidorEnum(String descricao) {
        this.descricao = descricao;
    }
}
