package br.gov.mt.pjc.rabbitmqlab.features.filas.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Só o nome da fila (purgar). */
public record FilaRequestDto(@NotBlank(message = "Informe a fila")
                             @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String fila) {
}
