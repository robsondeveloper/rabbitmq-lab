package br.gov.mt.pjc.rabbitmqlab.shared.dtos;

import java.util.List;

/** Mensagens obtidas com basic.get (+ basic.ack) até a quantidade pedida ou a fila esvaziar. */
public record ConsumoDto(String fila, int obtidas, Integer restantes, List<String> corpos, List<Integer> prioridades) {
}
