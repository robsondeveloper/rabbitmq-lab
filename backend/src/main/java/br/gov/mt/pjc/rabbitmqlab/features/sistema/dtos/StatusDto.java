package br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos;

import java.util.List;
import java.util.Map;

/** Visão geral do cluster e do vhost lab para a tela Início. */
public record StatusDto(String versao, String erlang, String cluster, String armazenamentoMetadados, List<NoDto> nos, TotaisDto totais,
                        List<FilaResumoDto> filas, List<ExchangeResumoDto> exchanges, List<ConexaoDto> conexoes, List<String> alarmes) {

    public record NoDto(String nome, boolean emExecucao, long memoriaUsadaBytes, long memoriaLimiteBytes, boolean alarmeMemoria,
                        long discoLivreBytes, long discoLimiteBytes, boolean alarmeDisco, long uptimeSegundos, long processosErlang) {
    }

    public record TotaisDto(long filas, long exchanges, long conexoes, long canais, long consumidores, long mensagens, long prontas,
                            long naoConfirmadas) {
    }

    public record FilaResumoDto(String nome, String tipo, boolean duravel, long mensagens, long prontas, long naoConfirmadas,
                                long consumidores, String no, List<String> membros, String politica, Map<String, Object> argumentos) {
    }

    public record ExchangeResumoDto(String nome, String tipo, boolean duravel, Map<String, Object> argumentos) {
    }

    public record ConexaoDto(String nome, String usuario, String cliente, String no, long canais) {
    }
}
