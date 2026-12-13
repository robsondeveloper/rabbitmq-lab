package br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos;

import java.util.List;

/** As 4 combinações fila durável/transiente × mensagem persistente/transiente e o uptime do nó 1 (reiniciou?). */
public record MatrizDto(List<CelulaDto> celulas, Long uptimeNo1Segundos) {

    public record CelulaDto(String fila, boolean filaDuravel, boolean mensagemPersistente, boolean existe, long mensagens, String no) {
    }
}
