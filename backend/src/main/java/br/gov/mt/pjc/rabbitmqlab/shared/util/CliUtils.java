package br.gov.mt.pjc.rabbitmqlab.shared.util;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Monta, para cada chamada, a <b>CLI equivalente</b> com os endereços do HOST ou o container indicado, para o aluno
 * colar e repetir:
 *
 * <ul>
 *   <li>AMQP: {@code docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin <comando>} (rabbitmqadmin <b>v2</b>, já
 *       configurado para rabbitmq-1:15672, vhost lab, usuário lab_admin) ou {@code rabbitmqctl} no nó 1;</li>
 *   <li>stream: {@code docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-streams ...};</li>
 *   <li>API de gerenciamento: {@code curl -s -u lab_admin ... 'http://localhost:21672/api/...'} (o curl pede a senha);</li>
 *   <li>métodos sem equivalente ({@code basic.consume}, {@code basic.qos}): {@code # sem equivalente na CLI: ...}.</li>
 * </ul>
 *
 * Valores com espaço, aspas ou caracteres especiais vão entre aspas simples (a aspa simples interna vira {@code '\''}).
 */
public final class CliUtils {

    public static final int LIMITE_CORPO_CLI = 4000;
    public static final String SEM_EQUIVALENTE = "# sem equivalente na CLI: ";
    public static final String APROXIMADO = "  # aproximado: ";

    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** Caracteres que dispensam aspas no shell. */
    private static final Pattern SEGURO = Pattern.compile("^[A-Za-z0-9._/:=,@+%-]+$");

    private CliUtils() {
    }

    // ------------------------------------------------------------------ prefixos

    /** "docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin " + argumentos. */
    public static String rabbitmqadmin(String argumentos) {
        return "docker exec -it " + Lab.CONTAINER_CLI + " rabbitmqadmin " + argumentos;
    }

    /** "docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl " + argumentos. */
    public static String rabbitmqctl(String argumentos) {
        return "docker exec -it " + Lab.CONTAINER_NO1 + " rabbitmqctl " + argumentos;
    }

    public static String rabbitmqQueues(String argumentos) {
        return "docker exec -it " + Lab.CONTAINER_NO1 + " rabbitmq-queues " + argumentos;
    }

    public static String rabbitmqStreams(String argumentos) {
        return "docker exec -it " + Lab.CONTAINER_NO1 + " rabbitmq-streams " + argumentos;
    }

    public static String semEquivalente(String explicacao) {
        return SEM_EQUIVALENTE + explicacao;
    }

    /** "comando  # aproximado: motivo": o comando vem primeiro para poder ser colado. */
    public static String aproximado(String comando, String motivo) {
        return comando + APROXIMADO + motivo;
    }

    // ------------------------------------------------------------------ AMQP → rabbitmqadmin v2

    public static String declararFila(String fila, String tipo, boolean duravel, boolean autoDelete, Map<String, Object> argumentos) {
        StringBuilder linha = new StringBuilder("declare queue --name ").append(aspas(fila))
                .append(" --type ").append(tipo == null ? "classic" : tipo)
                .append(" --durable ").append(duravel)
                .append(" --auto-delete ").append(autoDelete);
        Map<String, Object> semTipo = new LinkedHashMap<>(argumentos == null ? Map.of() : argumentos);
        semTipo.remove("x-queue-type");
        if (!semTipo.isEmpty()) {
            linha.append(" --arguments ").append(aspas(json(semTipo)));
        }
        return rabbitmqadmin(linha.toString());
    }

    public static String declararExchange(String nome, String tipo, boolean duravel, Map<String, Object> argumentos) {
        StringBuilder linha = new StringBuilder("declare exchange --name ").append(aspas(nome))
                .append(" --type ").append(tipo).append(" --durable ").append(duravel);
        if (argumentos != null && !argumentos.isEmpty()) {
            linha.append(" --arguments ").append(aspas(json(argumentos)));
        }
        return rabbitmqadmin(linha.toString());
    }

    public static String binding(boolean criar, String exchange, String fila, String routingKey, Map<String, Object> argumentos) {
        StringBuilder linha = new StringBuilder(criar ? "declare binding" : "delete binding")
                .append(" --source ").append(aspas(exchange))
                .append(" --destination-type queue --destination ").append(aspas(fila))
                .append(" --routing-key ").append(aspas(routingKey == null ? "" : routingKey));
        if (argumentos != null && !argumentos.isEmpty()) {
            linha.append(" --arguments ").append(aspas(json(argumentos)));
        }
        return rabbitmqadmin(linha.toString());
    }

    /**
     * "rabbitmqadmin publish message --exchange lab.pedidos --routing-key pedido.criado.sp --payload '...' --properties '{...}'".
     * O rabbitmqadmin publica pela API HTTP (mesmo efeito do basic.publish; a resposta diz se a mensagem foi roteada).
     */
    public static String publicar(String exchange, String routingKey, String corpo, Map<String, Object> propriedades) {
        StringBuilder linha = new StringBuilder("publish message");
        if (exchange != null && !exchange.isEmpty()) {
            linha.append(" --exchange ").append(aspas(exchange));
        }
        linha.append(" --routing-key ").append(aspas(routingKey == null ? "" : routingKey));
        String payload = corpo == null ? "" : corpo;
        if (payload.length() > LIMITE_CORPO_CLI) {
            linha.append(" --payload-file corpo.txt  # corpo de ").append(payload.length()).append(" caracteres: salve o campo corpo em corpo.txt");
        } else {
            linha.append(" --payload ").append(aspas(payload));
        }
        if (propriedades != null && !propriedades.isEmpty()) {
            linha.append(" --properties ").append(aspas(json(propriedades)));
        }
        return rabbitmqadmin(linha.toString());
    }

    /** ack_requeue_false (ACK), reject_requeue_true (NACK/REJECT com requeue), reject_requeue_false (REJECT). */
    public static String obter(String fila, int quantidade, String modoAck) {
        return rabbitmqadmin("get messages --queue " + aspas(fila) + " --count " + quantidade + " --ack-mode " + modoAck);
    }

    public static String purgar(String fila) {
        return rabbitmqadmin("purge queue --name " + aspas(fila));
    }

    public static String apagarFila(String fila) {
        return rabbitmqadmin("delete queue --name " + aspas(fila));
    }

    public static String apagarExchange(String exchange) {
        return rabbitmqadmin("delete exchange --name " + aspas(exchange));
    }

    /** Contagem exata das mensagens prontas de uma fila (o queue.declare passivo não tem comando próprio). */
    public static String contarFila(String fila) {
        return aproximado(rabbitmqctl("list_queues -p " + Lab.VHOST + " name messages_ready messages_unacknowledged consumers | grep -F "
                + aspas(fila)), "queue.declare passivo só confere que a fila existe e devolve as contagens");
    }

    // ------------------------------------------------------------------ HTTP

    /** "curl -s -u lab_admin -X PUT 'http://localhost:21672/api/...' -H 'Content-Type: application/json' --data-binary '...'" */
    public static String curlGerenciamento(String metodo, String caminho, String corpo) {
        StringBuilder linha = new StringBuilder("curl -s -u ").append(Lab.ADMIN);
        if ("HEAD".equals(metodo)) {
            linha.append(" -I");
        } else if (!"GET".equals(metodo)) {
            linha.append(" -X ").append(metodo);
        }
        linha.append(" '").append((Lab.GERENCIAMENTO_HOST + caminho).replace("'", "'\\''")).append('\'');
        if (corpo != null && !corpo.isEmpty()) {
            linha.append(" -H 'Content-Type: application/json'");
            if (corpo.length() > LIMITE_CORPO_CLI) {
                linha.append(" --data-binary @corpo.json  # corpo de ").append(corpo.length()).append(" caracteres: salve o campo corpo em corpo.json");
            } else {
                linha.append(" --data-binary ").append(aspas(corpo));
            }
        }
        return linha.toString();
    }

    /** As métricas Prometheus (15692) não são publicadas no host: a CLI roda dentro do nó 1. */
    public static String wgetPrometheus(String caminho) {
        return "docker exec -it " + Lab.CONTAINER_NO1 + " wget -qO- '" + ("http://localhost:15692" + caminho).replace("'", "'\\''") + "'";
    }

    // ------------------------------------------------------------------ apoio

    /** Valor entre aspas simples quando necessário: a aspa simples interna vira '\'' (fecha, aspa escapada, reabre). */
    public static String aspas(String valor) {
        if (valor == null) {
            return "''";
        }
        if (!valor.isEmpty() && SEGURO.matcher(valor).matches()) {
            return valor;
        }
        return "'" + valor.replace("'", "'\\''") + "'";
    }

    public static String json(Object valor) {
        return JSON.writeValueAsString(valor);
    }
}
