package br.gov.mt.pjc.rabbitmqlab.features.console.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Uma chamada livre à API de gerenciamento (sob /api/). */
public record ConsoleHttpRequestDto(@NotBlank(message = "Informe o método")
                                    @Pattern(regexp = Padroes.METODO, message = Padroes.MENSAGEM_METODO) String metodo,
                                    @NotBlank(message = "Informe o caminho (ex.: /api/queues/lab)")
                                    @Size(max = 500, message = "Caminho até 500 caracteres") String caminho,
                                    @Size(max = 100_000, message = "Corpo até 100 mil caracteres") String corpo) {
}
