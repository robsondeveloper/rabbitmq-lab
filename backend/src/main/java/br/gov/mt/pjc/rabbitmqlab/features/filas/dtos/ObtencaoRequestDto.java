package br.gov.mt.pjc.rabbitmqlab.features.filas.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import br.gov.mt.pjc.rabbitmqlab.shared.enums.AcaoEntregaEnum;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** basic.get e o que fazer com a mensagem. */
public record ObtencaoRequestDto(@NotBlank(message = "Informe a fila")
                                 @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String fila,
                                 @NotNull(message = "Informe a ação: ACK, NACK_REQUEUE, REJECT ou REJECT_REQUEUE") AcaoEntregaEnum acao) {
}
