package br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos;

import br.gov.mt.pjc.rabbitmqlab.features.consumidores.enums.ModoConsumidorEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Um consumidor simulado: roda no backend, com canal próprio, e pertence à sessão da tela. */
public record ConsumidorRequestDto(@NotBlank(message = "Informe a sessão")
                                   @Pattern(regexp = Padroes.SESSAO, message = Padroes.MENSAGEM_SESSAO) String sessao,
                                   @NotBlank(message = "Informe o nome do consumidor")
                                   @Pattern(regexp = Padroes.CONSUMIDOR, message = Padroes.MENSAGEM_CONSUMIDOR) String nome,
                                   @NotBlank(message = "Informe a fila")
                                   @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String fila,
                                   @Min(value = 0, message = "Prefetch de 0 (sem limite) a 1000")
                                   @Max(value = 1000, message = "Prefetch de 0 (sem limite) a 1000") int prefetch,
                                   @Min(value = 0, message = "Atraso de 0 a 10000 ms")
                                   @Max(value = 10000, message = "Atraso de 0 a 10000 ms") long atrasoMs,
                                   @NotNull(message = "Informe o modo") ModoConsumidorEnum modo,
                                   @Min(value = -10, message = "x-priority de -10 a 10")
                                   @Max(value = 10, message = "x-priority de -10 a 10") Integer prioridade,
                                   @Size(max = 60, message = "Offset até 60 caracteres") String offset,
                                   @Min(value = 1, message = "maxTentativas de 1 a 10")
                                   @Max(value = 10, message = "maxTentativas de 1 a 10") Integer maxTentativas) {
}
