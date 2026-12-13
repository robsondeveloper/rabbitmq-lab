package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

/**
 * O RabbitMQ não respondeu, não tem quórum ou bloqueou os publicadores: vira 503 com uma mensagem que diz ao aluno o que
 * está acontecendo e o que fazer.
 */
public class RabbitIndisponivelException extends RuntimeException {

    public RabbitIndisponivelException(String mensagem) {
        super(mensagem);
    }

    public RabbitIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
