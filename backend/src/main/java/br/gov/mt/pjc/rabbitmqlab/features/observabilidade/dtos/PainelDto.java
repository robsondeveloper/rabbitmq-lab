package br.gov.mt.pjc.rabbitmqlab.features.observabilidade.dtos;

import java.util.List;

/** Taxas do cluster (msg/s), totais e, por fila do lab, prontas/sem ack/consumidores/utilização. */
public record PainelDto(TaxasDto taxas, TotaisPainelDto totais, List<FilaPainelDto> filas) {

    public record TaxasDto(double publicacao, double entrega, double ack, double redelivery) {
    }

    public record TotaisPainelDto(long mensagens, long prontas, long naoConfirmadas) {
    }

    /** utilizacao: consumer_capacity (0 a 1) — fração do tempo em que os consumidores podiam receber mais. */
    public record FilaPainelDto(String nome, long prontas, long naoConfirmadas, long consumidores, Double utilizacao, double taxaPublicacao,
                                double taxaEntrega) {
    }
}
