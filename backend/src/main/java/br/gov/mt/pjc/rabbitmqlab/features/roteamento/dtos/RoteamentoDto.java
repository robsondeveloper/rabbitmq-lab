package br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos;

import java.util.List;

/**
 * Resultado de uma publicação: as filas candidatas contadas antes e depois (queue.declare passivo), a devolução
 * (basic.return, mandatory sem rota) e se a mensagem chegou pela alternate exchange.
 */
public record RoteamentoDto(String exchange, String routingKey, boolean confirmada, DevolucaoDto devolvida, List<EntregaDto> entregas,
                            boolean viaAlternateExchange) {

    public record DevolucaoDto(int codigo, String texto) {
    }

    public record EntregaDto(String fila, long antes, long depois, boolean recebeu) {
    }
}
