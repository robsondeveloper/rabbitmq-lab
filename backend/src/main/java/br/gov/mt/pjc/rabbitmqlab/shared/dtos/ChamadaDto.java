package br.gov.mt.pjc.rabbitmqlab.shared.dtos;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Uma chamada feita pelo backend ao RabbitMQ: um método AMQP 0-9-1, uma operação do protocolo stream, uma requisição
 * à API de gerenciamento ou ao endpoint Prometheus. É o que o terminal do frontend mostra.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ChamadaDto {
    public static final String ALVO_AMQP = "AMQP";
    public static final String ALVO_STREAM = "STREAM";
    public static final String ALVO_GERENCIAMENTO = "GERENCIAMENTO";
    public static final String ALVO_PROMETHEUS = "PROMETHEUS";

    /** Método das entregas empurradas pelo broker aos consumidores simulados (fluxo SSE). */
    public static final String METODO_EVENTO = "EVENTO";

    private String alvo;
    /** CLI equivalente (rabbitmqadmin v2, rabbitmqctl, rabbitmq-streams, curl) ou "# sem equivalente na CLI: ...". */
    private String cli;
    /** Método AMQP (basic.publish), operação stream (subscribe), verbo HTTP ou EVENTO. */
    private String metodo;
    /** lab/exchange/routing key, lab/fila, lab/stream ou /api/... */
    private String caminho;
    /** Reply code do AMQP (200 = ok), código do protocolo stream (1 = ok), status HTTP ou null. */
    private Integer status;
    private double duracaoMs;
    /** "usuário lab_app", "usuário lab_admin", "consumer consumidor-A", "broker"... */
    private String identidade;
    /** Flags, propriedades da mensagem e cabeçalhos HTTP relevantes; os recebidos vêm com o prefixo "← ". */
    private List<String> cabecalhos;
    /** Enviado (mascarado e truncado). */
    private String corpo;
    /** Recebido (mascarado e truncado). */
    private String resposta;
    private String erro;
}
