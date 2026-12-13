package br.gov.mt.pjc.rabbitmqlab.features.streams.enums;

/** Ler um stream pelo protocolo stream (porta 5552) ou por AMQP 0-9-1 (basic.consume com x-stream-offset). */
public enum ProtocoloLeituraEnum {
    STREAM, AMQP
}
