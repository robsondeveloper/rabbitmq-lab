package br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MensagemDto;

/** Um evento do fluxo SSE: entrega, ack, parada... com a chamada AMQP/stream correspondente para o terminal. */
public record EventoConsumidorDto(String tipo, String consumidor, String fila, String hora, MensagemDto mensagem, String detalhe,
                                  ChamadaDto chamada) {
}
