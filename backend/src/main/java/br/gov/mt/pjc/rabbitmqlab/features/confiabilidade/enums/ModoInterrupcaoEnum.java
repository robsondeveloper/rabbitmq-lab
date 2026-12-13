package br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.enums;

import lombok.Getter;

@Getter
public enum ModoInterrupcaoEnum {
    AUTO_ACK("no_ack=true: o broker remove a mensagem ao enviar; o que estava no cliente se perde na queda"),
    ACK_MANUAL("ack manual com prefetch 10: o que não recebeu basic.ack volta para a fila");

    private final String descricao;

    ModoInterrupcaoEnum(String descricao) {
        this.descricao = descricao;
    }
}
