package br.gov.mt.pjc.rabbitmqlab.features.fluxo.dtos;

import java.util.List;

/** Memória e alarmes por nó, e o estado de bloqueio das conexões do backend (connection.blocked). */
public record AlarmesDto(List<NoAlarmeDto> nos, boolean conexaoBloqueada, String motivo, String desde) {

    public record NoAlarmeDto(String nome, long memoriaUsadaBytes, long memoriaLimiteBytes, boolean alarmeMemoria, boolean alarmeDisco) {
    }
}
