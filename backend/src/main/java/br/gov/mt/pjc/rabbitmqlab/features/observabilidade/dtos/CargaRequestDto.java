package br.gov.mt.pjc.rabbitmqlab.features.observabilidade.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Liga/desliga o gerador de carga da sessão. */
public record CargaRequestDto(@NotBlank(message = "Informe a sessão")
                              @Pattern(regexp = Padroes.SESSAO, message = Padroes.MENSAGEM_SESSAO) String sessao,
                              boolean ligado,
                              @Min(value = 1, message = "De 1 a 200 mensagens por segundo")
                              @Max(value = 200, message = "De 1 a 200 mensagens por segundo") int porSegundo,
                              @NotBlank(message = "Informe a fila")
                              @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String fila) {
}
