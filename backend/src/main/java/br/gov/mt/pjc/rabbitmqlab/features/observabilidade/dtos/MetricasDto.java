package br.gov.mt.pjc.rabbitmqlab.features.observabilidade.dtos;

import java.util.List;

/** Leitura crua do endpoint Prometheus: linhas filtradas e a comparação com a API de gerenciamento. */
public record MetricasDto(String caminho, int totalLinhas, int linhasFiltradas, List<String> linhas, List<ComparacaoDto> comparacao,
                          String observacao) {

    public record ComparacaoDto(String metrica, Double prometheus, Long api, String campoApi) {
    }
}
