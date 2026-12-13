package br.gov.mt.pjc.rabbitmqlab.shared.dtos;

import java.util.List;
import java.util.Map;

/**
 * Estado de uma fila pela API de gerenciamento (números com até 5 s de atraso: intervalo de coleta das estatísticas).
 *
 * @param lider           nó líder (quorum/stream) ou nó onde a fila clássica vive
 * @param membros         réplicas (quorum/stream); vazio nas clássicas
 * @param online          réplicas em execução
 * @param consumidorAtivo single active consumer: tag do consumidor ativo
 */
public record EstadoFilaDto(String nome, String tipo, boolean duravel, boolean exclusiva, boolean autoDelete, Map<String, Object> argumentos,
                            String politica, long mensagens, long prontas, long naoConfirmadas, String lider, List<String> membros,
                            List<String> online, String consumidorAtivo, List<ConsumidorFilaDto> consumidores) {

    public record ConsumidorFilaDto(String tag, int prefetch, boolean ackManual, boolean ativo, Integer prioridade) {
    }
}
