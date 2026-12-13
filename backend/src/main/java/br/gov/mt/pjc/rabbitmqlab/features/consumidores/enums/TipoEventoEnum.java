package br.gov.mt.pjc.rabbitmqlab.features.consumidores.enums;

/** Tipos de evento do fluxo SSE dos consumidores simulados. PING mantém a conexão viva (a tela ignora). */
public enum TipoEventoEnum {
    INICIADO, ENTREGA, ACK, NACK, REJEICAO, RESPOSTA, REPUBLICADA, PARADO, CANCELADO_PELO_BROKER, BLOQUEADO, DESBLOQUEADO, CARGA, ERRO, PING
}
