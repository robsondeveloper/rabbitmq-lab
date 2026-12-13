package br.gov.mt.pjc.rabbitmqlab.features.fluxo.dtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Pedidos normais (sem priority) e VIP (priority 9) numa das filas com prioridade. */
public record PrioridadeRequestDto(@NotBlank(message = "Informe a fila")
                                   @Pattern(regexp = "^lab\\.pedidos\\.prioridade(-quorum)?$",
                                           message = "Use lab.pedidos.prioridade ou lab.pedidos.prioridade-quorum") String fila,
                                   @Min(value = 0, message = "Normais de 0 a 100")
                                   @Max(value = 100, message = "Normais de 0 a 100") int normais,
                                   @Min(value = 0, message = "VIP de 0 a 20")
                                   @Max(value = 20, message = "VIP de 0 a 20") int vip) {
}
