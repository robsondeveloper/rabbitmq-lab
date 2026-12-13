package br.gov.mt.pjc.rabbitmqlab.features.dlx.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Publicação pela default exchange com TTL por mensagem (propriedade expiration) opcional. */
public record PublicacaoDlxRequestDto(@NotBlank(message = "Informe a fila")
                                      @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String fila,
                                      @Min(value = 1, message = "Publique de 1 a 50 mensagens")
                                      @Max(value = 50, message = "Publique de 1 a 50 mensagens") int quantidade,
                                      @Min(value = 0, message = "expiracaoMs de 0 a 600000")
                                      @Max(value = 600_000, message = "expiracaoMs de 0 a 600000") Integer expiracaoMs,
                                      @Size(max = 10_000, message = "Corpo até 10 mil caracteres") String corpo) {
}
