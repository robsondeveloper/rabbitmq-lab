package br.gov.mt.pjc.rabbitmqlab.features.dlx.dtos;

import java.util.List;
import java.util.Map;

/** As filas do módulo (principal, espera, DLQs, filas com limite) com argumentos, policy e contagens. */
public record EstadoDlxDto(List<FilaDlxDto> filas) {

    /** deliveryLimit vem do argumento x-delivery-limit (ou do padrão 20 das quorum queues no 4.x). */
    public record FilaDlxDto(String nome, String papel, String tipo, Map<String, Object> argumentos, String politica, long prontas,
                             long naoConfirmadas, Integer deliveryLimit) {
    }
}
