package br.gov.mt.pjc.rabbitmqlab.features.filas.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MensagemDto;

/** Resultado do basic.get: vazia (basic.get-empty) ou a mensagem e quantas restaram prontas. */
public record ObtencaoDto(boolean vazia, Integer restantes, String acao, MensagemDto mensagem) {
}
