package br.gov.mt.pjc.rabbitmqlab.features.rpc.dtos;

import java.util.List;

/** Cada consulta com o correlation_id, o reply_to usado, a cotação e o tempo de ida e volta (ou timeout). */
public record ConsultasFreteDto(String modo, List<ConsultaFreteDto> consultas) {

    public record ConsultaFreteDto(String correlationId, String replyTo, String cep, Double valor, Integer prazoDias, double duracaoMs,
                                   boolean timeout) {
    }
}
