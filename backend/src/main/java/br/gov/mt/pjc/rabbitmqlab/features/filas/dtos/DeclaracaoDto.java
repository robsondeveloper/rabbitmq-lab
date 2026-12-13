package br.gov.mt.pjc.rabbitmqlab.features.filas.dtos;

/** Resultado do queue.declare; existeAposFecharConexao mostra que a fila exclusiva some com a conexão. */
public record DeclaracaoDto(String nome, long mensagens, long consumidores, boolean existeAposFecharConexao) {
}
