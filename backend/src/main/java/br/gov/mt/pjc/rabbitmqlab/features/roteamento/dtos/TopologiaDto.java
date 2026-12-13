package br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos;

import java.util.List;
import java.util.Map;

/** Exchanges do lab com seus bindings, e as filas com a contagem de mensagens. */
public record TopologiaDto(List<ExchangeTopologiaDto> exchanges, List<FilaTopologiaDto> filas) {

    public record ExchangeTopologiaDto(String nome, String tipo, Map<String, Object> argumentos, List<BindingDto> bindings) {
    }

    public record BindingDto(String destino, String tipoDestino, String routingKey, Map<String, Object> argumentos, String propertiesKey) {
    }

    public record FilaTopologiaDto(String nome, long mensagens) {
    }
}
