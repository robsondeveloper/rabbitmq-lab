package br.gov.mt.pjc.rabbitmqlab.shared.http;

/**
 * Algo de que a operação depende ainda não está pronto (o vhost lab ou uma fila do lab não existe):
 * vira 503 com uma mensagem que diz o que fazer.
 */
public class LabIndisponivelException extends RuntimeException {

    public LabIndisponivelException(String mensagem) {
        super(mensagem);
    }
}
