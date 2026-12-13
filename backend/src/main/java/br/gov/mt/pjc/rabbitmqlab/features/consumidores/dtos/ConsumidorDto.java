package br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos;

/** Estado de um consumidor simulado; pendentes = recebidas ainda sem ack/nack/reject. */
public record ConsumidorDto(String nome, String fila, String modo, int prefetch, long atrasoMs, Integer prioridade, String tag,
                            long recebidas, long confirmadas, long rejeitadas, long pendentes) {
}
