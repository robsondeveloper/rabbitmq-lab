package br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos;

/** Gerador de carga da sessão: publica porSegundo mensagens por segundo na fila enquanto ligado. */
public record CargaDto(boolean ligado, int porSegundo, String fila, long publicadas) {
}
