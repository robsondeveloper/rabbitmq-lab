package br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** queue.bind / queue.unbind entre uma exchange e uma fila do lab. */
public record BindingRequestDto(@NotBlank(message = "Informe a exchange")
                                @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String exchange,
                                @NotBlank(message = "Informe a fila")
                                @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String fila,
                                @Pattern(regexp = Padroes.BINDING_KEY, message = Padroes.MENSAGEM_ROUTING_KEY) String routingKey,
                                @Size(max = 10, message = "Até 10 argumentos") Map<String, Object> argumentos) {
}
