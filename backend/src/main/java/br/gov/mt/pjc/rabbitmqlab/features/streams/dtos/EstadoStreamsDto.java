package br.gov.mt.pjc.rabbitmqlab.features.streams.dtos;

import java.util.List;
import java.util.Map;

/** O stream lab.eventos e as partições do super stream. */
public record EstadoStreamsDto(StreamDto stream, List<StreamDto> particoes) {

    public record StreamDto(String nome, long mensagens, String lider, List<String> membros, Map<String, Object> argumentos) {
    }
}
