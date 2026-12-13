package br.gov.mt.pjc.rabbitmqlab.shared.dtos;

/**
 * Resultado de uma ou mais publicações.
 *
 * @param destino     "lab//lab.tarefas.emails" (default exchange) ou "lab/lab.pedidos/pedido.criado.sp"
 * @param confirmadas acks do broker (publisher confirms); igual a publicadas quando tudo foi aceito
 * @param nacks       basic.nack do broker (ex.: x-overflow=reject-publish com a fila cheia)
 * @param devolvidas  basic.return (mandatory sem rota)
 */
public record PublicacaoDto(String destino, int publicadas, int confirmadas, int nacks, int devolvidas) {
}
