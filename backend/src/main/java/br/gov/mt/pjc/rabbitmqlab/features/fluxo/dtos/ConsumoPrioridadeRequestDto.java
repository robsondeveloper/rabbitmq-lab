package br.gov.mt.pjc.rabbitmqlab.features.fluxo.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Esvaziar (até 50) uma das filas com prioridade. */
public record ConsumoPrioridadeRequestDto(@NotBlank(message = "Informe a fila")
                                          @Pattern(regexp = "^lab\\.pedidos\\.prioridade(-quorum)?$",
                                                  message = "Use lab.pedidos.prioridade ou lab.pedidos.prioridade-quorum") String fila) {
}
