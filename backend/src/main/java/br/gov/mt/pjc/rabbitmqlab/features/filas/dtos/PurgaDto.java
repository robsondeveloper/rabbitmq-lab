package br.gov.mt.pjc.rabbitmqlab.features.filas.dtos;

/** queue.purge: quantas mensagens prontas foram removidas (as não confirmadas ficam). */
public record PurgaDto(String fila, long removidas) {
}
