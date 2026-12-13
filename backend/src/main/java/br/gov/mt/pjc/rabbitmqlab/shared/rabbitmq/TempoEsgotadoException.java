package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

/** Uma espera terminou sem resposta (confirmação do broker, resposta de RPC): vira 504. */
public class TempoEsgotadoException extends RuntimeException {

    public TempoEsgotadoException(String mensagem) {
        super(mensagem);
    }
}
