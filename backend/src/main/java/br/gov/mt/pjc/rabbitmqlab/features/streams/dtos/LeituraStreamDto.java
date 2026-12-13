package br.gov.mt.pjc.rabbitmqlab.features.streams.dtos;

import java.util.List;

/** Mensagens lidas (ler não apaga), o offset armazenado do consumidor e o intervalo lido. */
public record LeituraStreamDto(List<EventoLidoDto> mensagens, Long offsetArmazenado, Long offsetInicial, Long offsetFinal) {

    public record EventoLidoDto(Long offset, String hora, String corpo, String particao) {
    }
}
