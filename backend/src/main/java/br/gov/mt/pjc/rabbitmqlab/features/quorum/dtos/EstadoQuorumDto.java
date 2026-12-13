package br.gov.mt.pjc.rabbitmqlab.features.quorum.dtos;

import java.util.List;

/** Líder, réplicas (online?) e se a fila tem maioria (2 de 3) para aceitar publicações. */
public record EstadoQuorumDto(String fila, String lider, long mensagens, boolean temQuorum, String estado, List<MembroDto> membros,
                              List<NoQuorumDto> nos) {

    public record MembroDto(String no, boolean online, boolean lider) {
    }

    public record NoQuorumDto(String nome, boolean emExecucao) {
    }
}
