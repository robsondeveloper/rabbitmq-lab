package br.gov.mt.pjc.rabbitmqlab.features.console.dtos;

import br.gov.mt.pjc.rabbitmqlab.features.console.enums.OperacaoAmqpEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Publicar ou obter com lab_app ou lab_leitor (para ver o 403 ACCESS_REFUSED). */
public record ConsoleAmqpRequestDto(@NotNull(message = "Informe a operação: PUBLICAR ou OBTER") OperacaoAmqpEnum operacao,
                                    @NotBlank(message = "Informe o usuário")
                                    @Pattern(regexp = "^(lab_app|lab_leitor)$", message = "Usuário: lab_app ou lab_leitor") String usuario,
                                    @Size(max = 200, message = "Exchange até 200 caracteres") String exchange,
                                    @Pattern(regexp = Padroes.ROUTING_KEY, message = Padroes.MENSAGEM_ROUTING_KEY) String routingKey,
                                    @Size(max = 200, message = "Fila até 200 caracteres") String fila,
                                    @Size(max = 100_000, message = "Corpo até 100 mil caracteres") String corpo) {
}
