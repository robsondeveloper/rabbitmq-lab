package br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos;

/** Badge de status: ATIVO, DEGRADADO ou INDISPONIVEL, com a versão do RabbitMQ. */
public record SaudeDto(String estado, String versao, double latenciaMs, String detalhe) {
}
