package br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos;

import java.util.List;

/** Resultado do preparar (ou do recriar). */
public record PreparacaoDto(List<PassoPreparacaoDto> passos) {
}
