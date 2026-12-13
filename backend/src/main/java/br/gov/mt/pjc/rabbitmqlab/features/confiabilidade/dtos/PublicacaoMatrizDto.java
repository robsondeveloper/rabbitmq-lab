package br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;

import java.util.List;

/** Filas transientes recriadas (sumiram no reinício) e a publicação em cada célula. */
public record PublicacaoMatrizDto(List<String> recriadas, List<PublicacaoDto> publicacoes) {
}
