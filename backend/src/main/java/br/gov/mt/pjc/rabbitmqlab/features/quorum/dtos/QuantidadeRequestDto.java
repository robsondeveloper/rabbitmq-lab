package br.gov.mt.pjc.rabbitmqlab.features.quorum.dtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Quantas mensagens publicar ou consumir. */
public record QuantidadeRequestDto(@Min(value = 1, message = "Quantidade de 1 a 500")
                                   @Max(value = 500, message = "Quantidade de 1 a 500") int quantidade) {
}
