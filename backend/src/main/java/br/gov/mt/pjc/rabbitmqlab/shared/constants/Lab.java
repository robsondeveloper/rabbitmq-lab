package br.gov.mt.pjc.rabbitmqlab.shared.constants;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Nomes de tudo o que o laboratório cria no RabbitMQ e os endereços que aparecem na CLI equivalente.
 * Centralizados aqui para que a preparação, os services e os testes usem exatamente os mesmos identificadores.
 */
public final class Lab {

    private Lab() {
    }

    // Endereços do HOST (usados na CLI equivalente, para o aluno colar e repetir)
    public static final String GERENCIAMENTO_HOST = "http://localhost:21672";
    public static final String AMQP_HOST = "amqp://localhost:35672/lab";
    public static final String STREAM_HOST = "rabbitmq-stream://localhost:25552/lab";
    public static final String BACKEND_HOST = "http://localhost:28880";
    public static final String FRONTEND_HOST = "http://localhost:25000";

    // Containers (iguais ao docker-compose.yml)
    public static final String CONTAINER_CLI = "rabbitmq-lab-rabbitmq-cli";
    public static final String CONTAINER_NO1 = "rabbitmq-lab-rabbitmq-1";
    public static final List<String> NOS = List.of("rabbit@rabbitmq-1", "rabbit@rabbitmq-2", "rabbit@rabbitmq-3");
    public static final String NO1 = "rabbit@rabbitmq-1";

    // Vhost e usuários (senhas fixas de ESTUDO, iguais ao application.properties)
    public static final String VHOST = "lab";
    public static final String ADMIN = "lab_admin";
    public static final String APP = "lab_app";
    public static final String LEITOR = "lab_leitor";
    /** Permissões de lab_app: recursos lab.* e teste.*, filas temporárias amq.gen-*, default exchange e Direct Reply-To. */
    public static final String PERM_APP_CONFIGURE = "^(lab|teste)\\..*|^amq\\.gen-.*";
    public static final String PERM_APP_WRITE = "^(lab|teste)\\..*|^amq\\.gen-.*|^amq\\.default$";
    public static final String PERM_APP_READ = "^(lab|teste)\\..*|^amq\\.gen-.*|^amq\\.rabbitmq\\.reply-to.*";
    /** lab_leitor: só lê (basic.get/consume) de lab.* */
    public static final String PERM_LEITOR_READ = "^(lab|teste)\\..*";

    // Prefixos
    public static final String PREFIXO_LAB = "lab.";
    public static final String PREFIXO_TESTE = "teste.";

    // Exchanges
    public static final String EX_PEDIDOS = "lab.pedidos";
    public static final String EX_NOTIFICACOES = "lab.notificacoes";
    public static final String EX_DIRETO = "lab.direto";
    public static final String EX_CABECALHOS = "lab.cabecalhos";
    public static final String EX_ALTERNATIVO = "lab.alternativo";
    public static final String EX_DLX = "lab.dlx";

    // Filas
    public static final String TAREFAS_EMAILS = "lab.tarefas.emails";
    public static final String TAREFAS_RELATORIOS = "lab.tarefas.relatorios";
    public static final String TAREFAS_NOTAS = "lab.tarefas.notas";
    public static final String DLQ_TAREFAS = "lab.dlq.tarefas";
    public static final String PEDIDOS_SP = "lab.pedidos.sp";
    public static final String PEDIDOS_RJ = "lab.pedidos.rj";
    public static final String PEDIDOS_CANCELADOS = "lab.pedidos.cancelados";
    public static final String AUDITORIA = "lab.auditoria";
    public static final String NAO_ROTEADAS = "lab.nao-roteadas";
    public static final String DEMO_DURAVEL_PERSISTENTE = "lab.demo.duravel-persistente";
    public static final String DEMO_DURAVEL_TRANSIENTE = "lab.demo.duravel-transiente";
    public static final String DEMO_TRANSIENTE_PERSISTENTE = "lab.demo.transiente-persistente";
    public static final String DEMO_TRANSIENTE_TRANSIENTE = "lab.demo.transiente-transiente";
    public static final String PAGAMENTOS = "lab.pagamentos";
    public static final String PAGAMENTOS_ESPERA = "lab.pagamentos.espera";
    public static final String DLQ_PAGAMENTOS = "lab.dlq.pagamentos";
    public static final String PEDIDOS_QUORUM = "lab.pedidos.quorum";
    public static final String EVENTOS = "lab.eventos";
    public static final String EVENTOS_PARTICIONADOS = "lab.eventos-particionados";
    public static final int PARTICOES = 3;
    public static final String FRETE_CONSULTAS = "lab.frete.consultas";
    public static final String PEDIDOS_PRIORIDADE = "lab.pedidos.prioridade";
    public static final String PEDIDOS_PRIORIDADE_QUORUM = "lab.pedidos.prioridade-quorum";
    public static final String PEDIDOS_SAC = "lab.pedidos.sac";

    // DLX e policy
    public static final String POLICY_DLX = "lab-dlx";
    public static final String POLICY_DLX_PADRAO = "^lab\\.tarefas\\.";
    public static final String RK_DLQ = "dlq";
    public static final String RK_ESPERA = "espera";
    public static final String RK_PAGAMENTOS = "pagamentos";
    public static final String RK_TAREFAS = "tarefas";
    public static final int TTL_ESPERA_MS = 5000;
    public static final int DELIVERY_LIMIT_PAGAMENTOS = 5;
    public static final int MAX_LENGTH_TAREFAS = 3;

    /** Direct Reply-To: pseudo-fila do broker para respostas de RPC sem declarar fila. */
    public static final String DIRECT_REPLY_TO = "amq.rabbitmq.reply-to";

    // ------------------------------------------------------------------ definições

    public record ExchangeLab(String nome, String tipo, Map<String, Object> argumentos, String papel) {
    }

    /** tipo: classic, quorum ou stream. */
    public record FilaLab(String nome, String tipo, boolean duravel, Map<String, Object> argumentos, String papel) {
    }

    public record BindingLab(String exchange, String fila, String routingKey, Map<String, Object> argumentos) {
    }

    public static final List<ExchangeLab> EXCHANGES = List.of(
            new ExchangeLab(EX_PEDIDOS, "topic", Map.of("alternate-exchange", EX_ALTERNATIVO),
                    "Eventos de pedidos e pagamentos (topic, com alternate exchange)"),
            new ExchangeLab(EX_NOTIFICACOES, "fanout", Map.of(), "Notificações para todas as filas ligadas (fanout)"),
            new ExchangeLab(EX_DIRETO, "direct", Map.of(), "Roteamento exato por UF (direct)"),
            new ExchangeLab(EX_CABECALHOS, "headers", Map.of(), "Roteamento pelos cabeçalhos da mensagem (headers)"),
            new ExchangeLab(EX_ALTERNATIVO, "fanout", Map.of(), "Alternate exchange: recebe o que lab.pedidos não roteou"),
            new ExchangeLab(EX_DLX, "direct", Map.of(), "Dead letter exchange: mensagens mortas e a fila de espera"));

    public static final List<FilaLab> FILAS = List.of(
            classica(TAREFAS_EMAILS, Map.of(), "Fila de tarefas da loja (DLX pela policy lab-dlx)"),
            classica(TAREFAS_RELATORIOS, mapa("x-max-length", MAX_LENGTH_TAREFAS, "x-overflow", "drop-head"),
                    "Limite de 3 mensagens: descarta a mais antiga (drop-head → DLX pela policy)"),
            classica(TAREFAS_NOTAS, mapa("x-max-length", MAX_LENGTH_TAREFAS, "x-overflow", "reject-publish"),
                    "Limite de 3 mensagens: recusa a publicação (reject-publish → basic.nack)"),
            classica(DLQ_TAREFAS, Map.of(), "DLQ das filas lab.tarefas.* (via policy lab-dlx)"),
            classica(PEDIDOS_SP, Map.of(), "Pedidos de SP"),
            classica(PEDIDOS_RJ, Map.of(), "Pedidos do RJ (sem binding topic: o roteiro cria pedido.*.rj)"),
            classica(PEDIDOS_CANCELADOS, Map.of(), "Cancelamentos de qualquer UF (por tipo de evento)"),
            classica(AUDITORIA, Map.of(), "Auditoria: todo evento de pedido e pagamento"),
            classica(NAO_ROTEADAS, Map.of(), "O que lab.pedidos não conseguiu rotear (via alternate exchange)"),
            classica(DEMO_DURAVEL_PERSISTENTE, Map.of(), "Matriz: fila durável × mensagem persistente"),
            classica(DEMO_DURAVEL_TRANSIENTE, Map.of(), "Matriz: fila durável × mensagem transiente"),
            new FilaLab(DEMO_TRANSIENTE_PERSISTENTE, "classic", false, Map.of(), "Matriz: fila transiente × mensagem persistente"),
            new FilaLab(DEMO_TRANSIENTE_TRANSIENTE, "classic", false, Map.of(), "Matriz: fila transiente × mensagem transiente"),
            new FilaLab(PAGAMENTOS, "quorum", true, mapa("x-queue-type", "quorum", "x-dead-letter-exchange", EX_DLX,
                    "x-dead-letter-routing-key", RK_DLQ, "x-delivery-limit", DELIVERY_LIMIT_PAGAMENTOS),
                    "Pagamentos (quorum, DLX por argumento, delivery-limit 5)"),
            classica(PAGAMENTOS_ESPERA, mapa("x-message-ttl", TTL_ESPERA_MS, "x-dead-letter-exchange", EX_DLX,
                    "x-dead-letter-routing-key", RK_PAGAMENTOS), "Fila de espera: TTL de 5 s e DLX de volta para lab.pagamentos"),
            classica(DLQ_PAGAMENTOS, Map.of(), "DLQ dos pagamentos: expired, rejected, delivery_limit"),
            new FilaLab(PEDIDOS_QUORUM, "quorum", true, mapa("x-queue-type", "quorum"), "Pedidos replicados nos 3 nós (Raft)"),
            new FilaLab(EVENTOS, "stream", true, mapa("x-queue-type", "stream", "x-max-age", "7D",
                    "x-max-length-bytes", 100_000_000L, "x-stream-max-segment-size-bytes", 5_000_000,
                    "x-queue-leader-locator", "client-local"), "Histórico de eventos de pedidos (stream, retenção de 7 dias)"),
            classica(FRETE_CONSULTAS, Map.of(), "Consultas de frete (request/reply)"),
            classica(PEDIDOS_PRIORIDADE, mapa("x-max-priority", 10), "Pedidos com prioridade (clássica, x-max-priority 10)"),
            new FilaLab(PEDIDOS_PRIORIDADE_QUORUM, "quorum", true, mapa("x-queue-type", "quorum"),
                    "Pedidos com prioridade (quorum: prioridade estrita sem argumento)"),
            new FilaLab(PEDIDOS_SAC, "quorum", true, mapa("x-queue-type", "quorum", "x-single-active-consumer", true),
                    "Single active consumer (quorum): um consumidor por vez"));

    public static final List<BindingLab> BINDINGS = List.of(
            new BindingLab(EX_PEDIDOS, PEDIDOS_SP, "*.*.sp", Map.of()),
            new BindingLab(EX_PEDIDOS, PEDIDOS_CANCELADOS, "pedido.cancelado.*", Map.of()),
            new BindingLab(EX_PEDIDOS, AUDITORIA, "pedido.#", Map.of()),
            new BindingLab(EX_PEDIDOS, AUDITORIA, "pagamento.#", Map.of()),
            new BindingLab(EX_NOTIFICACOES, TAREFAS_EMAILS, "", Map.of()),
            new BindingLab(EX_NOTIFICACOES, AUDITORIA, "", Map.of()),
            new BindingLab(EX_DIRETO, PEDIDOS_SP, "sp", Map.of()),
            new BindingLab(EX_DIRETO, PEDIDOS_RJ, "rj", Map.of()),
            new BindingLab(EX_CABECALHOS, PEDIDOS_SP, "", mapa("x-match", "all", "tipo", "pedido", "uf", "sp")),
            new BindingLab(EX_CABECALHOS, AUDITORIA, "", mapa("x-match", "any", "prioridade", "alta", "vip", "sim")),
            new BindingLab(EX_ALTERNATIVO, NAO_ROTEADAS, "", Map.of()),
            new BindingLab(EX_DLX, DLQ_PAGAMENTOS, RK_DLQ, Map.of()),
            new BindingLab(EX_DLX, PAGAMENTOS_ESPERA, RK_ESPERA, Map.of()),
            new BindingLab(EX_DLX, PAGAMENTOS, RK_PAGAMENTOS, Map.of()),
            new BindingLab(EX_DLX, DLQ_TAREFAS, RK_TAREFAS, Map.of()));

    /** Definição da policy lab-dlx: DLX aplicada por policy às filas lab.tarefas.* (e não por argumento). */
    public static Map<String, Object> definicaoPolicyDlx() {
        return mapa("dead-letter-exchange", EX_DLX, "dead-letter-routing-key", RK_TAREFAS);
    }

    /** As 4 células da matriz de durabilidade: fila, fila durável?, mensagem persistente? */
    public record CelulaMatriz(String fila, boolean filaDuravel, boolean mensagemPersistente) {
    }

    public static final List<CelulaMatriz> MATRIZ = List.of(
            new CelulaMatriz(DEMO_DURAVEL_PERSISTENTE, true, true),
            new CelulaMatriz(DEMO_DURAVEL_TRANSIENTE, true, false),
            new CelulaMatriz(DEMO_TRANSIENTE_PERSISTENTE, false, true),
            new CelulaMatriz(DEMO_TRANSIENTE_TRANSIENTE, false, false));

    public static FilaLab fila(String nome) {
        return FILAS.stream().filter(f -> f.nome().equals(nome)).findFirst().orElse(null);
    }

    public static boolean doLabOuTeste(String nome) {
        return nome != null && (nome.startsWith(PREFIXO_LAB) || nome.startsWith(PREFIXO_TESTE));
    }

    private static FilaLab classica(String nome, Map<String, Object> argumentos, String papel) {
        return new FilaLab(nome, "classic", true, argumentos, papel);
    }

    /** Mapa com ordem previsível (Map.of embaralha): aparece igual no terminal e na CLI. */
    public static Map<String, Object> mapa(Object... pares) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            mapa.put((String) pares[i], pares[i + 1]);
        }
        return mapa;
    }
}
