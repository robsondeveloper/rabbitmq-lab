package br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** Uma publicação numa exchange do lab; cabecalhos são usados pela exchange headers. */
public record RoteamentoRequestDto(@NotNull(message = "Informe a exchange (\"\" para a default exchange)")
                                   @Pattern(regexp = Padroes.EXCHANGE_PUBLICACAO, message = Padroes.MENSAGEM_EXCHANGE_PUBLICACAO) String exchange,
                                   @Pattern(regexp = Padroes.ROUTING_KEY, message = Padroes.MENSAGEM_ROUTING_KEY) String routingKey,
                                   @Size(max = 100_000, message = "Corpo até 100 mil caracteres") String corpo,
                                   boolean mandatory,
                                   @Size(max = 10, message = "Até 10 cabeçalhos") Map<String, String> cabecalhos) {
}
