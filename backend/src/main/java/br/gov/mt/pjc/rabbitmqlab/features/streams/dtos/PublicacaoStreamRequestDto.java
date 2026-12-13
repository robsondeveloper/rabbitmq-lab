package br.gov.mt.pjc.rabbitmqlab.features.streams.dtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Producer do protocolo stream: no stream lab.eventos ou no super stream lab.eventos-particionados. */
public record PublicacaoStreamRequestDto(@Min(value = 1, message = "Publique de 1 a 1000 eventos")
                                         @Max(value = 1000, message = "Publique de 1 a 1000 eventos") int quantidade,
                                         boolean superStream) {
}
