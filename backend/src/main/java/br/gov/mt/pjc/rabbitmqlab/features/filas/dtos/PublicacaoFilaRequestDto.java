package br.gov.mt.pjc.rabbitmqlab.features.filas.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** N mensagens pela default exchange: "prefixo-1".."prefixo-N". */
public record PublicacaoFilaRequestDto(@NotBlank(message = "Informe a fila")
                                       @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String fila,
                                       @Min(value = 1, message = "Publique ao menos 1 mensagem")
                                       @Max(value = 500, message = "Até 500 mensagens por vez") int quantidade,
                                       @Size(max = 40, message = "Prefixo até 40 caracteres") String prefixo) {
}
