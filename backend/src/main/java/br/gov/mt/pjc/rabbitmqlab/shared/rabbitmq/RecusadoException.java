package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

import lombok.Getter;

/**
 * O RabbitMQ recusou uma operação: um método AMQP fechou o canal com um reply code (403 ACCESS_REFUSED,
 * 404 NOT_FOUND, 406 PRECONDITION_FAILED...) ou a API de gerenciamento respondeu 4xx/5xx. O manipulador de exceções
 * traduz o código para o status HTTP do backend.
 */
@Getter
public class RecusadoException extends RuntimeException {

    /** "AMQP", "protocolo stream" ou "API de gerenciamento". */
    private final String origem;
    /** Reply code do AMQP, código do stream ou status HTTP. */
    private final int codigo;
    /** Nome do código: PRECONDITION_FAILED, NOT_FOUND... (ou null). */
    private final String nomeCodigo;
    private final String metodo;
    private final String caminho;

    public RecusadoException(String origem, int codigo, String nomeCodigo, String mensagem, String metodo, String caminho) {
        super(mensagem);
        this.origem = origem;
        this.codigo = codigo;
        this.nomeCodigo = nomeCodigo;
        this.metodo = metodo;
        this.caminho = caminho;
    }
}
