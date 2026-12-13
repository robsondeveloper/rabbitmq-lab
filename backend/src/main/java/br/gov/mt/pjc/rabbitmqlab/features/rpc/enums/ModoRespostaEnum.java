package br.gov.mt.pjc.rabbitmqlab.features.rpc.enums;

import lombok.Getter;

@Getter
public enum ModoRespostaEnum {
    FILA_PROPRIA("Fila de resposta exclusiva com nome gerado pelo broker (amq.gen-...)"),
    DIRECT_REPLY_TO("Pseudo-fila amq.rabbitmq.reply-to: sem declarar fila, consumo no-ack no mesmo canal");

    private final String descricao;

    ModoRespostaEnum(String descricao) {
        this.descricao = descricao;
    }
}
