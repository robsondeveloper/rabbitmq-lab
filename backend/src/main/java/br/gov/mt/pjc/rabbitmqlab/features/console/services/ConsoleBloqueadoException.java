package br.gov.mt.pjc.rabbitmqlab.features.console.services;

/** O console recusou a requisição antes de enviá-la ao RabbitMQ (operação que quebraria o laboratório): vira 403. */
public class ConsoleBloqueadoException extends RuntimeException {

    public ConsoleBloqueadoException(String mensagem) {
        super(mensagem);
    }
}
