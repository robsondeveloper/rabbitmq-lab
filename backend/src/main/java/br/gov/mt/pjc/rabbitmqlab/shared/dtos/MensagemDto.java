package br.gov.mt.pjc.rabbitmqlab.shared.dtos;

import java.util.List;

/**
 * Uma mensagem recebida (basic.get, basic.deliver, espiada pela API de gerenciamento ou lida de um stream).
 *
 * @param deliveryTag   número da entrega no canal (null quando espiada pela API ou lida de stream)
 * @param offset        posição no stream (null em filas)
 * @param mortes        o x-death interpretado (mais recente primeiro)
 * @param resumoMortes  "expired ×1 em lab.pagamentos; rejected ×3 em lab.pagamentos" ou null
 */
public record MensagemDto(String corpo, String exchange, String routingKey, boolean redelivered, Long deliveryTag, Long offset,
                          PropriedadesDto propriedades, List<MorteDto> mortes, String resumoMortes) {
}
