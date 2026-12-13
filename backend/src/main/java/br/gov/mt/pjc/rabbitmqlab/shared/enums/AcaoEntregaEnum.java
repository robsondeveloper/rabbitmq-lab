package br.gov.mt.pjc.rabbitmqlab.shared.enums;

import lombok.Getter;

/** O que fazer com uma mensagem recebida (basic.get ou basic.deliver). */
@Getter
public enum AcaoEntregaEnum {
    ACK("basic.ack: confirma e o broker remove a mensagem", "ack_requeue_false"),
    NACK_REQUEUE("basic.nack requeue=true: devolve à fila (volta com redelivered=true)", "reject_requeue_true"),
    REJECT("basic.reject requeue=false: descarta ou manda para a DLX", "reject_requeue_false"),
    REJECT_REQUEUE("basic.reject requeue=true: devolve à fila (conta para o delivery-limit da quorum queue)", "reject_requeue_true");

    private final String descricao;
    /** --ack-mode equivalente do rabbitmqadmin get messages. */
    private final String modoCli;

    AcaoEntregaEnum(String descricao, String modoCli) {
        this.descricao = descricao;
        this.modoCli = modoCli;
    }
}
