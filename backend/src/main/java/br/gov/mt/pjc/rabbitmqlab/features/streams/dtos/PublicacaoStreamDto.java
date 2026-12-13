package br.gov.mt.pjc.rabbitmqlab.features.streams.dtos;

import java.util.Map;

/** Eventos publicados e confirmados; no super stream, quantos foram para cada partição. */
public record PublicacaoStreamDto(String destino, int publicadas, int confirmadas, Map<String, Integer> particoes) {
}
