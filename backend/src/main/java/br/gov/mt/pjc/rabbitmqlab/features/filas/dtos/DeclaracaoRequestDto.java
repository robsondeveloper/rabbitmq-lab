package br.gov.mt.pjc.rabbitmqlab.features.filas.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** queue.declare com as flags de durabilidade e ciclo de vida. */
public record DeclaracaoRequestDto(@NotBlank(message = "Informe o nome da fila")
                                   @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String nome,
                                   boolean duravel, boolean exclusiva, boolean autoDelete) {
}
