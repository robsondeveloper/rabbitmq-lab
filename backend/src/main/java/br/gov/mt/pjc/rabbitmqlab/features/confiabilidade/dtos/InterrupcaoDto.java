package br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos;

/**
 * Antes e depois da queda do consumidor: entregues ao cliente, processadas (com ack, no manual), perdidas (auto-ack:
 * estavam no cliente) e devolvidas à fila (ack manual: sem ack).
 */
public record InterrupcaoDto(String modo, long antes, int entregues, int processadas, int perdidas, int devolvidas, long depois) {
}
