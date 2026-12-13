package br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** exchange.declare (durável), com alternate exchange opcional. */
public record ExchangeRequestDto(@NotBlank(message = "Informe o nome da exchange")
                                 @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String nome,
                                 @NotBlank(message = "Informe o tipo")
                                 @Pattern(regexp = Padroes.TIPO_EXCHANGE, message = Padroes.MENSAGEM_TIPO_EXCHANGE) String tipo,
                                 @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String alternateExchange) {
}
