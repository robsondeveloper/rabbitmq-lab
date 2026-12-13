package br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos;

import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.enums.ModoInterrupcaoEnum;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Consumir com auto-ack ou ack manual, processar algumas mensagens e "cair". */
public record InterrupcaoRequestDto(@NotNull(message = "Informe o modo: AUTO_ACK ou ACK_MANUAL") ModoInterrupcaoEnum modo,
                                    @Min(value = 0, message = "Processe de 0 a 10 mensagens")
                                    @Max(value = 10, message = "Processe de 0 a 10 mensagens") int processar) {
}
