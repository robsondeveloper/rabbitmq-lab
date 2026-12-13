package br.gov.mt.pjc.rabbitmqlab.features.console.dtos;

/** Status HTTP (ou reply code do AMQP), a resposta como texto e o tipo de conteúdo. */
public record ConsoleRespostaDto(int status, String resposta, String tipoConteudo) {
}
