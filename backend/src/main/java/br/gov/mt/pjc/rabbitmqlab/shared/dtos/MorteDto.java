package br.gov.mt.pjc.rabbitmqlab.shared.dtos;

import java.util.List;

/**
 * Uma entrada do cabeçalho {@code x-death}: em qual fila a mensagem morreu, por qual motivo (rejected, expired, maxlen,
 * delivery_limit), quantas vezes, e com qual exchange/routing keys ela tinha chegado lá.
 */
public record MorteDto(String fila, String motivo, long contagem, String exchange, List<String> routingKeys, String hora) {
}
