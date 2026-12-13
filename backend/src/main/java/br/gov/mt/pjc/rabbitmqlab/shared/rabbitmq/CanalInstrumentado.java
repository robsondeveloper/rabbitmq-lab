package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MascaraUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MensagensUtils;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.ConfirmListener;
import com.rabbitmq.client.GetResponse;
import com.rabbitmq.client.ShutdownSignalException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Ponto único de instrumentação do AMQP 0-9-1: envolve um {@link Channel} e registra cada método do protocolo como uma
 * {@link ChamadaDto} (alvo AMQP, método, vhost/exchange/routing key, reply code, duração, CLI equivalente).
 *
 * <p>Erros de canal (o broker fecha o canal com 403, 404, 406...) viram {@link RecusadoException} com o código e o texto
 * do broker; códigos "esperados" (ex.: 404 de um queue.declare passivo) são aceitos e o método devolve null. Depois de um
 * erro o canal é reaberto sozinho no próximo método.
 *
 * <p>Também acompanha, por canal, as confirmações do broker ({@code ConfirmListener}) e as devoluções
 * ({@code basic.return} de mensagens mandatory sem rota).
 */
public class CanalInstrumentado implements AutoCloseable {

    /** Uma mensagem devolvida pelo broker (basic.return). */
    public record Retorno(int codigo, String texto, String exchange, String routingKey, String corpo) {
    }

    /** Resultado da espera por publisher confirms. */
    public record Confirmacao(int acks, int nacks, boolean tempoEsgotado, List<Retorno> retornos) {
    }

    @FunctionalInterface
    private interface Operacao<T> {
        T executar(Channel canal) throws Exception;
    }

    private final Supplier<Channel> abrir;
    private final String identidade;
    /** A conexão está bloqueada pelo broker (connection.blocked)? Então fechar o canal também travaria: aborta. */
    private java.util.function.BooleanSupplier bloqueada = () -> false;
    private final Consumer<ChamadaDto> destino;
    private Channel canal;

    private final List<Retorno> retornos = new CopyOnWriteArrayList<>();
    private final NavigableSet<Long> pendentes = new ConcurrentSkipListSet<>();
    private final AtomicInteger acks = new AtomicInteger();
    private final AtomicInteger nacks = new AtomicInteger();
    private boolean confirmando;

    public CanalInstrumentado(Supplier<Channel> abrir, String identidade, Consumer<ChamadaDto> destino) {
        this.abrir = abrir;
        this.identidade = identidade;
        this.destino = destino;
    }

    /** O canal aberto (reaberto se o broker o fechou num erro anterior). */
    public synchronized Channel canal() {
        if (canal == null || !canal.isOpen()) {
            canal = abrir.get();
            confirmando = false;
            canal.addReturnListener(r -> retornos.add(new Retorno(r.getReplyCode(), r.getReplyText(), r.getExchange(),
                    r.getRoutingKey(), MensagensUtils.texto(r.getBody()))));
            canal.addConfirmListener(new ConfirmListener() {
                @Override
                public void handleAck(long tag, boolean multiplo) {
                    acks.addAndGet(confirmar(tag, multiplo));
                }

                @Override
                public void handleNack(long tag, boolean multiplo) {
                    nacks.addAndGet(confirmar(tag, multiplo));
                }
            });
        }
        return canal;
    }

    private int confirmar(long tag, boolean multiplo) {
        if (!multiplo) {
            return pendentes.remove(tag) ? 1 : 0;
        }
        NavigableSet<Long> confirmados = pendentes.headSet(tag, true);
        int quantidade = confirmados.size();
        confirmados.clear();
        return quantidade;
    }

    public String identidade() {
        return identidade;
    }

    public CanalInstrumentado bloqueio(java.util.function.BooleanSupplier bloqueada) {
        this.bloqueada = bloqueada;
        return this;
    }

    public boolean bloqueada() {
        return bloqueada.getAsBoolean();
    }

    // ------------------------------------------------------------------ declarações

    public AMQP.Queue.DeclareOk declararFila(String fila, boolean duravel, boolean exclusiva, boolean autoDelete, Map<String, Object> args) {
        List<String> cabecalhos = new ArrayList<>(List.of("durable: " + duravel, "exclusive: " + exclusiva, "auto_delete: " + autoDelete));
        if (args != null && !args.isEmpty()) {
            cabecalhos.add("arguments: " + CliUtils.json(args));
        }
        String tipo = args == null ? "classic" : String.valueOf(args.getOrDefault("x-queue-type", "classic"));
        String cli = CliUtils.declararFila(fila, tipo, duravel, autoDelete, args);
        if (exclusiva) {
            cli = CliUtils.aproximado(cli, "a API HTTP não declara filas exclusivas: elas pertencem a uma conexão AMQP");
        }
        return executar("queue.declare", caminho(fila), cli, cabecalhos, null, Set.of(),
                c -> c.queueDeclare(fila, duravel, exclusiva, autoDelete, args), ok -> declaracao(ok));
    }

    /** Fila com nome gerado pelo broker (amq.gen-...), exclusiva e auto-delete: a fila de resposta de um RPC. */
    public AMQP.Queue.DeclareOk declararFilaTemporaria() {
        return executar("queue.declare", caminho(""), CliUtils.semEquivalente(
                        "fila sem nome (o broker gera amq.gen-...), exclusiva e auto-delete: só existe enquanto a conexão existir"),
                List.of("durable: false", "exclusive: true", "auto_delete: true", "queue: \"\" (nome gerado pelo broker)"), null, Set.of(),
                Channel::queueDeclare, ok -> "queue: " + ok.getQueue() + ", " + declaracao(ok));
    }

    /** queue.declare passivo: confere que a fila existe e devolve as contagens; null se não existe (404 aceito). */
    public AMQP.Queue.DeclareOk contarFila(String fila) {
        return executar("queue.declare", caminho(fila), CliUtils.contarFila(fila), List.of("passive: true"), null,
                Set.of(CodigosAmqp.NOT_FOUND), c -> c.queueDeclarePassive(fila), ok -> declaracao(ok));
    }

    public void declararExchange(String nome, String tipo, boolean duravel, Map<String, Object> args) {
        List<String> cabecalhos = new ArrayList<>(List.of("type: " + tipo, "durable: " + duravel));
        if (args != null && !args.isEmpty()) {
            cabecalhos.add("arguments: " + CliUtils.json(args));
        }
        executar("exchange.declare", caminho(nome), CliUtils.declararExchange(nome, tipo, duravel, args), cabecalhos, null, Set.of(),
                c -> c.exchangeDeclare(nome, tipo, duravel, false, args), ok -> "exchange.declare-ok");
    }

    public void apagarExchange(String nome) {
        executar("exchange.delete", caminho(nome), CliUtils.apagarExchange(nome), List.of(), null, Set.of(),
                c -> c.exchangeDelete(nome), ok -> "exchange.delete-ok");
    }

    public void ligar(String fila, String exchange, String routingKey, Map<String, Object> args) {
        executar("queue.bind", caminho(exchange, routingKey), CliUtils.binding(true, exchange, fila, routingKey, args),
                cabecalhosBinding(fila, args), null, Set.of(), c -> c.queueBind(fila, exchange, routingKey, args), ok -> "queue.bind-ok");
    }

    public void desligar(String fila, String exchange, String routingKey, Map<String, Object> args) {
        executar("queue.unbind", caminho(exchange, routingKey), CliUtils.binding(false, exchange, fila, routingKey, args),
                cabecalhosBinding(fila, args), null, Set.of(), c -> c.queueUnbind(fila, exchange, routingKey, args), ok -> "queue.unbind-ok");
    }

    public int purgar(String fila) {
        AMQP.Queue.PurgeOk ok = executar("queue.purge", caminho(fila), CliUtils.purgar(fila), List.of(), null, Set.of(),
                c -> c.queuePurge(fila), r -> "message_count: " + r.getMessageCount() + " (removidas)");
        return ok.getMessageCount();
    }

    public int apagarFila(String fila) {
        AMQP.Queue.DeleteOk ok = executar("queue.delete", caminho(fila), CliUtils.apagarFila(fila), List.of(), null, Set.of(),
                c -> c.queueDelete(fila), r -> "message_count: " + r.getMessageCount() + " (descartadas com a fila)");
        return ok.getMessageCount();
    }

    // ------------------------------------------------------------------ publicação

    public void qos(int prefetch, String fila) {
        executar("basic.qos", caminho(fila), CliUtils.semEquivalente("basic.qos limita a " + prefetch
                        + " as entregas sem ack por consumidor neste canal (prefetch)"),
                List.of("prefetch_count: " + prefetch, "global: false"), null, Set.of(), c -> {
                    c.basicQos(prefetch);
                    return null;
                }, ok -> "basic.qos-ok");
    }

    public void ligarConfirmacoes() {
        if (confirmando && canal != null && canal.isOpen()) {
            return;
        }
        executar("confirm.select", "lab", CliUtils.semEquivalente("confirm.select liga os publisher confirms no canal: o broker passa a "
                        + "responder basic.ack/basic.nack para cada publicação (o rabbitmqadmin publish message responde \"routed\")"),
                List.of(), null, Set.of(), Channel::confirmSelect, ok -> "confirm.select-ok");
        // Canal novo (ou reaberto): começa a contagem do zero
        pendentes.clear();
        acks.set(0);
        nacks.set(0);
        confirmando = true;
    }

    /** basic.publish (assíncrono: o broker não responde; com confirmações, a resposta vem em esperarConfirmacoes). */
    public void publicar(String exchange, String routingKey, boolean mandatory, AMQP.BasicProperties props, String corpo) {
        List<String> cabecalhos = new ArrayList<>();
        if (mandatory) {
            cabecalhos.add("mandatory: true");
        }
        cabecalhos.addAll(MensagensUtils.descreverPropriedades(props));
        byte[] bytes = corpo == null ? new byte[0] : corpo.getBytes(StandardCharsets.UTF_8);
        executar("basic.publish", caminho(exchange, routingKey),
                CliUtils.publicar(exchange, routingKey, corpo, MensagensUtils.propriedadesCli(props)), cabecalhos, corpo, Set.of(), c -> {
                    if (confirmando) {
                        pendentes.add(c.getNextPublishSeqNo());
                    }
                    c.basicPublish(exchange, routingKey, mandatory, props, bytes);
                    return null;
                }, ok -> null);
    }

    /**
     * Espera os basic.ack/basic.nack do broker de todas as publicações feitas desde o confirm.select (ou desde a última
     * espera) e registra uma chamada com a contagem, mais uma chamada por basic.return recebido.
     */
    public Confirmacao esperarConfirmacoes(Duration limite, String caminhoChamada) {
        long inicio = System.nanoTime();
        boolean esgotado = false;
        String erro = null;
        try {
            canal().waitForConfirms(limite.toMillis());
        } catch (TimeoutException e) {
            esgotado = true;
            erro = "Nenhuma confirmação em " + limite.toSeconds() + " s: " + pendentes.size() + " publicação(ões) sem resposta do broker";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            esgotado = true;
        } catch (ShutdownSignalException e) {
            CodigosAmqp.Fechamento fechamento = CodigosAmqp.fechamento(e);
            if (fechamento != null) {
                erro = "Canal fechado pelo broker: " + fechamento.codigo() + " " + fechamento.texto();
                registrar("channel.close", caminhoChamada, fechamento.codigo(), RegistroChamadas.duracaoMs(inicio), "broker (publisher confirms)",
                        List.of(), null, null, erro, cliConfirmacao());
                throw recusado("basic.publish", caminhoChamada, fechamento);
            }
            throw new RabbitIndisponivelException("A conexão caiu enquanto o backend esperava as confirmações: " + e.getMessage(), e);
        }
        // Conta tudo o que chegou desde a última espera: o broker costuma confirmar ANTES de o backend chegar aqui
        // (fotografar o contador no início da espera perdia esses acks). O cliente chama os ConfirmListeners antes de
        // tirar a tag dos pendentes, então depois do waitForConfirms a contagem está completa.
        int novosAcks = acks.getAndSet(0);
        int novosNacks = nacks.getAndSet(0);
        List<Retorno> devolvidas = registrarRetornos();
        String metodo = novosNacks > 0 ? "basic.nack" : "basic.ack";
        registrar(metodo, caminhoChamada, esgotado ? null : CodigosAmqp.OK, RegistroChamadas.duracaoMs(inicio), "broker (publisher confirms)",
                List.of("acks: " + novosAcks, "nacks: " + novosNacks), null,
                novosAcks + " confirmada(s) pelo broker" + (novosNacks > 0 ? ", " + novosNacks + " recusada(s) (basic.nack)" : "")
                        + (devolvidas.isEmpty() ? "" : "; " + devolvidas.size() + " devolvida(s) antes da confirmação (basic.return)"),
                erro, cliConfirmacao());
        return new Confirmacao(novosAcks, novosNacks, esgotado, devolvidas);
    }

    /** Devoluções (basic.return) recebidas e ainda não registradas. */
    public List<Retorno> registrarRetornos() {
        List<Retorno> novos = List.copyOf(retornos);
        retornos.clear();
        for (Retorno r : novos) {
            registrar("basic.return", caminho(r.exchange(), r.routingKey()), r.codigo(), 0, "broker",
                    List.of("reply_code: " + r.codigo() + " " + CodigosAmqp.nome(r.codigo())), null,
                    r.texto() + ": mandatory=true e nenhuma fila ligada a esta routing key; o broker devolveu a mensagem", null,
                    CliUtils.semEquivalente("basic.return é enviado pelo broker ao publicador (o rabbitmqadmin publish message mostra \"routed\": false)"));
        }
        return novos;
    }

    private static String cliConfirmacao() {
        return CliUtils.semEquivalente("o broker confirma (basic.ack) ou recusa (basic.nack) cada publicação depois de aceitá-la "
                + "(gravada em disco, se persistente; replicada, se quorum)");
    }

    // ------------------------------------------------------------------ consumo

    public GetResponse obter(String fila, boolean autoAck, String modoAckCli) {
        return executar("basic.get", caminho(fila), CliUtils.obter(fila, 1, modoAckCli), List.of("no_ack: " + autoAck), null, Set.of(),
                c -> c.basicGet(fila, autoAck), r -> r == null ? "basic.get-empty (fila vazia)"
                        : "delivery_tag: " + r.getEnvelope().getDeliveryTag() + ", redelivered: " + r.getEnvelope().isRedeliver()
                        + ", message_count: " + r.getMessageCount() + " (restantes), corpo: " + MascaraUtils.truncar(MensagensUtils.texto(r.getBody()), 500));
    }

    public void ack(long tag, String fila) {
        executar("basic.ack", caminho(fila), CliUtils.semEquivalente("basic.ack confirma a entrega " + tag
                        + " deste canal (com o rabbitmqadmin: get messages --ack-mode ack_requeue_false)"),
                List.of("delivery_tag: " + tag, "multiple: false"), null, Set.of(), c -> {
                    c.basicAck(tag, false);
                    return null;
                }, ok -> "mensagem removida da fila");
    }

    public void nack(long tag, boolean requeue, String fila) {
        executar("basic.nack", caminho(fila), CliUtils.semEquivalente("basic.nack recusa a entrega " + tag
                        + (requeue ? " e a devolve à fila (com o rabbitmqadmin: get messages --ack-mode reject_requeue_true)" : "")),
                List.of("delivery_tag: " + tag, "multiple: false", "requeue: " + requeue), null, Set.of(), c -> {
                    c.basicNack(tag, false, requeue);
                    return null;
                }, ok -> requeue ? "devolvida à fila (volta com redelivered=true)" : "descartada ou enviada à DLX");
    }

    public void reject(long tag, boolean requeue, String fila) {
        executar("basic.reject", caminho(fila), CliUtils.semEquivalente("basic.reject recusa a entrega " + tag
                        + (requeue ? " e a devolve à fila" : " sem devolver: vai para a dead letter exchange, se a fila tiver uma")
                        + " (com o rabbitmqadmin: get messages --ack-mode " + (requeue ? "reject_requeue_true" : "reject_requeue_false") + ")"),
                List.of("delivery_tag: " + tag, "requeue: " + requeue), null, Set.of(), c -> {
                    c.basicReject(tag, requeue);
                    return null;
                }, ok -> requeue ? "devolvida à fila" : "rejeitada (DLX, se houver)");
    }

    public String consumir(String fila, boolean autoAck, String tag, Map<String, Object> args, com.rabbitmq.client.Consumer consumidor) {
        List<String> cabecalhos = new ArrayList<>(List.of("consumer_tag: " + tag, "no_ack: " + autoAck));
        if (args != null && !args.isEmpty()) {
            cabecalhos.add("arguments: " + CliUtils.json(args));
        }
        return executar("basic.consume", caminho(fila), CliUtils.semEquivalente("basic.consume registra um consumidor: o broker passa a "
                        + "empurrar as mensagens (basic.deliver). Para ver os consumidores: docker exec -it " + Lab.CONTAINER_CLI
                        + " rabbitmqadmin list consumers"), cabecalhos, null, Set.of(),
                c -> c.basicConsume(fila, autoAck, tag, false, false, args, consumidor), t -> "basic.consume-ok: " + t);
    }

    public void cancelar(String tag, String fila) {
        executar("basic.cancel", caminho(fila), CliUtils.semEquivalente("basic.cancel encerra o consumidor " + tag
                        + " (as mensagens sem ack voltam para a fila)"), List.of("consumer_tag: " + tag), null,
                Set.of(CodigosAmqp.NOT_FOUND), c -> {
                    c.basicCancel(tag);
                    return null;
                }, ok -> "basic.cancel-ok");
    }

    /** Fecha o canal de repente, sem cancelar nem confirmar nada (simula a queda do consumidor). */
    public void abortar() {
        Channel atual = canal;
        if (atual != null && atual.isOpen()) {
            try {
                atual.abort();
            } catch (Exception e) {
                // já fechando
            }
        }
    }

    @Override
    public void close() {
        Channel atual = canal;
        if (atual != null && atual.isOpen() && bloqueada.getAsBoolean()) {
            // numa conexão bloqueada até o channel.close espera: fecha em segundo plano, sem segurar a requisição
            Thread.ofVirtual().name("fechar-canal-bloqueado").start(this::abortar);
            return;
        }
        if (atual != null && atual.isOpen()) {
            try {
                atual.close();
            } catch (Exception e) {
                // canal já fechado pelo broker
            }
        }
    }

    // ------------------------------------------------------------------ execução e registro

    private <T> T executar(String metodo, String caminho, String cli, List<String> cabecalhos, String corpo, Set<Integer> aceitos,
                           Operacao<T> operacao, java.util.function.Function<T, String> resposta) {
        long inicio = System.nanoTime();
        try {
            T valor = operacao.executar(canal());
            registrar(metodo, caminho, CodigosAmqp.OK, RegistroChamadas.duracaoMs(inicio), identidade, cabecalhos, corpo,
                    resposta.apply(valor), null, cli);
            return valor;
        } catch (RabbitIndisponivelException | RecusadoException e) {
            throw e;
        } catch (Exception e) {
            double duracao = RegistroChamadas.duracaoMs(inicio);
            CodigosAmqp.Fechamento fechamento = CodigosAmqp.fechamento(e);
            if (fechamento != null && aceitos.contains(fechamento.codigo())) {
                registrar(metodo, caminho, fechamento.codigo(), duracao, identidade, cabecalhos, corpo,
                        CodigosAmqp.nome(fechamento.codigo()) + " (esperado): " + fechamento.texto(), null, cli);
                return null;
            }
            if (fechamento != null && !fechamento.daConexao() && fechamento.codigo() != 320) {
                registrar(metodo, caminho, fechamento.codigo(), duracao, identidade, cabecalhos, corpo, null,
                        CodigosAmqp.nome(fechamento.codigo()) + ": " + fechamento.texto(), cli);
                throw recusado(metodo, caminho, fechamento);
            }
            if (CodigosAmqp.timeout(e)) {
                registrar(metodo, caminho, null, duracao, identidade, cabecalhos, corpo, null,
                        "Sem resposta do broker em " + ConexoesAmqp.TIMEOUT_RPC_MS / 1000 + " s", cli);
                throw new RabbitIndisponivelException("O broker não respondeu ao " + metodo + " em " + ConexoesAmqp.TIMEOUT_RPC_MS / 1000
                        + " s. Causas comuns no lab: nó parado no meio da operação, fila sem quórum ou conexão bloqueada pelo alarme de "
                        + "memória (tela Prioridades e fluxo).", e);
            }
            String detalhe = fechamento != null ? fechamento.codigo() + " " + fechamento.texto() : e.getClass().getSimpleName() + ": " + e.getMessage();
            registrar(metodo, caminho, fechamento == null ? null : fechamento.codigo(), duracao, identidade, cabecalhos, corpo, null,
                    "Conexão perdida: " + detalhe, cli);
            throw new RabbitIndisponivelException("A conexão AMQP caiu durante o " + metodo + " (" + detalhe + "). O cliente reconecta "
                    + "sozinho em outro nó; tente de novo em alguns segundos.", e);
        }
    }

    private RecusadoException recusado(String metodo, String caminho, CodigosAmqp.Fechamento fechamento) {
        return new RecusadoException("AMQP", fechamento.codigo(), CodigosAmqp.nome(fechamento.codigo()),
                "O RabbitMQ recusou o " + metodo + " (" + fechamento.codigo() + " " + CodigosAmqp.nome(fechamento.codigo()) + "): "
                        + fechamento.texto(), metodo, caminho);
    }

    private void registrar(String metodo, String caminho, Integer status, double duracao, String quem, List<String> cabecalhos,
                           String corpo, String resposta, String erro, String cli) {
        if (destino == null) {
            return;
        }
        destino.accept(new ChamadaDto(ChamadaDto.ALVO_AMQP, cli, metodo, caminho, status, duracao, quem, cabecalhos,
                MascaraUtils.truncar(corpo), MascaraUtils.truncar(resposta), erro));
    }

    private static String declaracao(AMQP.Queue.DeclareOk ok) {
        return "message_count: " + ok.getMessageCount() + ", consumer_count: " + ok.getConsumerCount();
    }

    private static List<String> cabecalhosBinding(String fila, Map<String, Object> args) {
        List<String> cabecalhos = new ArrayList<>(List.of("queue: " + fila));
        if (args != null && !args.isEmpty()) {
            cabecalhos.add("arguments: " + CliUtils.json(args));
        }
        return cabecalhos;
    }

    /** "lab/lab.tarefas.emails" */
    public static String caminho(String fila) {
        return Lab.VHOST + "/" + fila;
    }

    /** "lab/lab.pedidos/pedido.criado.sp" ("" = default exchange: "lab//lab.tarefas.emails"). */
    public static String caminho(String exchange, String routingKey) {
        return Lab.VHOST + "/" + (exchange == null ? "" : exchange) + "/" + (routingKey == null ? "" : routingKey);
    }
}
