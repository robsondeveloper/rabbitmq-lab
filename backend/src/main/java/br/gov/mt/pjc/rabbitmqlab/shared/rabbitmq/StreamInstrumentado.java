package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MensagemDto;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MascaraUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MensagensUtils;
import com.rabbitmq.stream.Address;
import com.rabbitmq.stream.ConfirmationStatus;
import com.rabbitmq.stream.Consumer;
import com.rabbitmq.stream.ConsumerBuilder;
import com.rabbitmq.stream.Environment;
import com.rabbitmq.stream.EnvironmentBuilder;
import com.rabbitmq.stream.Message;
import com.rabbitmq.stream.MessageHandler;
import com.rabbitmq.stream.NoOffsetException;
import com.rabbitmq.stream.OffsetSpecification;
import com.rabbitmq.stream.Producer;
import com.rabbitmq.stream.StreamCreator;
import com.rabbitmq.stream.StreamException;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/**
 * Ponto único de instrumentação do protocolo stream ({@code com.rabbitmq:stream-client}): cada operação (declare,
 * publish, subscribe, store_offset, query_offset) vira uma {@link ChamadaDto} com alvo STREAM.
 *
 * <p>O {@link Environment} conecta com lab_app no vhost lab. No host ({@code rabbitmq.stream-endereco-fixo=true}) um
 * {@code AddressResolver} manda TODA conexão para localhost:25552 (o nó 1): o endereço que o líder anuncia
 * (rabbitmq-2:5552) não existe fora do compose.
 */
@ApplicationScoped
public class StreamInstrumentado {

    /** Código de resposta OK do protocolo stream. */
    public static final int OK = 1;
    private static final String IDENTIDADE_PADRAO = "usuário ";

    @ConfigProperty(name = "rabbitmq.host")
    String hosts;

    @ConfigProperty(name = "rabbitmq.porta-stream")
    int porta;

    @ConfigProperty(name = "rabbitmq.stream-endereco-fixo")
    boolean enderecoFixo;

    @ConfigProperty(name = "lab.usuario-app")
    String usuario;

    @ConfigProperty(name = "lab.senha-app")
    String senha;

    @Inject
    RegistroChamadas registro;

    @Inject
    GerenciamentoClient gerenciamento;

    private volatile Environment ambiente;

    /** Uma mensagem lida, com a partição de origem (super stream). */
    public record Lida(MensagemDto mensagem, String particao) {
    }

    public record Leitura(List<Lida> mensagens, Long offsetArmazenado) {
    }

    public synchronized Environment ambiente() {
        if (ambiente == null) {
            String primeiro = hosts.split(",")[0].trim();
            EnvironmentBuilder construtor = Environment.builder()
                    .uris(Arrays.stream(hosts.split(",")).map(String::trim).filter(h -> !h.isEmpty())
                            .map(h -> "rabbitmq-stream://" + usuario + ":" + senha + "@" + h + ":" + porta + "/" + Lab.VHOST).toList())
                    .rpcTimeout(Duration.ofSeconds(5))
                    .id("rabbitmq-lab-backend");
            if (enderecoFixo) {
                Address fixo = new Address(primeiro, porta);
                construtor.addressResolver(endereco -> fixo);
            }
            try {
                ambiente = construtor.build();
            } catch (StreamException e) {
                throw new RabbitIndisponivelException("Não foi possível conectar pelo protocolo stream em " + hosts + ":" + porta
                        + " (" + e.getMessage() + "). O cluster está no ar e o vhost lab existe?", e);
            }
        }
        return ambiente;
    }

    public String identidade() {
        return IDENTIDADE_PADRAO + usuario;
    }

    // ------------------------------------------------------------------ declare

    public boolean existe(String stream) {
        return ambiente().streamExists(stream);
    }

    /** Super stream: uma exchange + N streams (partições) ligados com as chaves "0".."N-1". */
    public void criarSuperStream(String nome, int particoes) {
        long inicio = System.nanoTime();
        String cli = CliUtils.rabbitmqStreams("add_super_stream " + nome + " --partitions " + particoes + " --vhost " + Lab.VHOST);
        try {
            ambiente().streamCreator().name(nome).leaderLocator(StreamCreator.LeaderLocator.CLIENT_LOCAL)
                    .superStream().partitions(particoes).creator().create();
            registrar("declare", nome, OK, inicio, identidade(), List.of("super stream", "partições: " + particoes), null,
                    "criados: exchange " + nome + " e streams " + nome + "-0.." + nome + "-" + (particoes - 1), null, cli);
        } catch (StreamException e) {
            registrar("declare", nome, (int) e.getCode(), inicio, identidade(), List.of("super stream"), null, null, e.getMessage(), cli);
            throw erro("declare", nome, e);
        }
    }

    // ------------------------------------------------------------------ publish

    /**
     * Publica e espera as confirmações (até 10 s). Com {@code roteamento} != null, publica no super stream {@code destino}
     * (o producer escolhe a partição pelo hash da chave); devolve quantas mensagens foram confirmadas por partição.
     */
    public Map<String, Integer> publicar(String destino, List<String> corpos, Function<Integer, String> roteamento) {
        boolean superStream = roteamento != null;
        exigirLiderAlcancavel(destino, superStream);
        long inicio = System.nanoTime();
        String cli = CliUtils.aproximado(CliUtils.rabbitmqadmin("publish message --routing-key " + (superStream ? "0 --exchange " + destino : destino)
                        + " --payload " + CliUtils.aspas(corpos.isEmpty() ? "" : corpos.getFirst())),
                "o protocolo stream não tem CLI de publicação; o rabbitmqadmin publica pela API HTTP (AMQP por dentro)");
        Map<String, Integer> porParticao = new ConcurrentHashMap<>();
        AtomicInteger confirmadas = new AtomicInteger();
        AtomicInteger recusadas = new AtomicInteger();
        CountDownLatch pendentes = new CountDownLatch(corpos.size());
        Producer producer = null;
        try {
            var construtor = ambiente().producerBuilder();
            if (superStream) {
                construtor.superStream(destino).routing(m -> m.getApplicationProperties().get("pedido").toString()).producerBuilder();
            } else {
                construtor.stream(destino);
            }
            producer = construtor.confirmTimeout(Duration.ofSeconds(10)).build();
            for (int i = 0; i < corpos.size(); i++) {
                String chave = superStream ? roteamento.apply(i) : String.valueOf(i);
                Message mensagem = producer.messageBuilder()
                        .properties().messageId("evento-" + System.nanoTime() + "-" + i).contentType("text/plain").messageBuilder()
                        .applicationProperties().entry("pedido", chave).messageBuilder()
                        .addData(corpos.get(i).getBytes(StandardCharsets.UTF_8))
                        .build();
                producer.send(mensagem, (ConfirmationStatus status) -> {
                    if (status.isConfirmed()) {
                        confirmadas.incrementAndGet();
                        String particao = superStream ? particaoPorChave(destino, status.getMessage()) : destino;
                        porParticao.merge(particao, 1, Integer::sum);
                    } else {
                        recusadas.incrementAndGet();
                    }
                    pendentes.countDown();
                });
            }
            boolean concluido = pendentes.await(10, TimeUnit.SECONDS);
            List<String> cabecalhos = new ArrayList<>(List.of("mensagens: " + corpos.size(), "confirmadas: " + confirmadas.get()));
            if (superStream) {
                cabecalhos.add("roteamento: hash(application_properties.pedido) % " + Lab.PARTICOES);
            }
            registrar("publish", destino, concluido && recusadas.get() == 0 ? OK : null, inicio, identidade(), cabecalhos,
                    corpos.isEmpty() ? null : corpos.getFirst() + (corpos.size() > 1 ? " … (+" + (corpos.size() - 1) + " mensagens)" : ""),
                    confirmadas.get() + " confirmada(s) pelo broker" + (superStream ? ": " + new TreeMap<>(porParticao) : ""),
                    concluido ? (recusadas.get() > 0 ? recusadas.get() + " recusada(s)" : null) : "Confirmações não chegaram em 10 s", cli);
            if (!concluido) {
                throw new TempoEsgotadoException("O broker não confirmou as publicações no stream em 10 s (" + confirmadas.get() + " de "
                        + corpos.size() + "). Um nó parado pode ter levado o líder junto: espere a eleição e tente de novo.");
            }
            return new TreeMap<>(porParticao);
        } catch (StreamException e) {
            registrar("publish", destino, (int) e.getCode(), inicio, identidade(), List.of(), null, null, e.getMessage(), cli);
            throw erro("publish", destino, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TempoEsgotadoException("Publicação interrompida");
        } finally {
            if (producer != null) {
                producer.close();
            }
        }
    }

    /**
     * No host (endereço fixo localhost:25552 = nó 1), o producer só funciona se o líder do stream estiver no nó 1: o
     * cliente exige conectar no líder e ficaria tentando para sempre. Confere antes pela API e explica.
     */
    private void exigirLiderAlcancavel(String destino, boolean superStream) {
        if (!enderecoFixo) {
            return;
        }
        List<String> streamsDestino = new ArrayList<>();
        if (superStream) {
            for (int i = 0; i < Lab.PARTICOES; i++) {
                streamsDestino.add(destino + "-" + i);
            }
        } else {
            streamsDestino.add(destino);
        }
        for (String stream : streamsDestino) {
            tools.jackson.databind.JsonNode fila = gerenciamento.getOuNulo(GerenciamentoClient.fila(stream) + "?columns=name,leader");
            String lider = fila == null ? null : br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils.texto(fila, "leader");
            if (lider != null && !Lab.NO1.equals(lider)) {
                throw new RabbitIndisponivelException("O líder do stream " + stream + " está em " + lider + ". Com o backend no host "
                        + "(./mvnw quarkus:dev) o protocolo stream só alcança o nó 1 (localhost:25552), e o producer precisa falar com o "
                        + "líder. Use o backend do compose (docker compose up -d backend), que alcança rabbitmq-1..3 pelo nome, ou "
                        + "tente mover o líder: docker exec -it " + Lab.CONTAINER_NO1 + " rabbitmq-streams transfer_leadership --vhost "
                        + Lab.VHOST + " " + stream + " " + Lab.NO1);
            }
        }
    }

    /** O producer de super stream não diz a partição na confirmação: recalculamos com o mesmo hash do cliente (murmur3). */
    private String particaoPorChave(String superStream, Message mensagem) {
        Object chave = mensagem.getApplicationProperties().get("pedido");
        int hash = com.rabbitmq.stream.impl.HashUtils.MURMUR3.applyAsInt(String.valueOf(chave));
        int indice = Integer.remainderUnsigned(hash, Lab.PARTICOES);
        return superStream + "-" + indice;
    }

    // ------------------------------------------------------------------ subscribe / offsets

    /**
     * Lê do stream (ou do super stream) até {@code maximo} mensagens ou até {@code ocioso} sem novas, e fecha o consumidor.
     * Com {@code nome}, faz query_offset antes (para offset "armazenado") e store_offset do último lido se {@code armazenar}.
     */
    public Leitura ler(String stream, OffsetSpecification offset, String descricaoOffset, int maximo, Duration ocioso, String nome,
                       boolean armazenar, boolean superStream) {
        Long armazenado = null;
        if (nome != null && !nome.isBlank() && !superStream) {
            armazenado = consultarOffset(stream, nome);
            if ("armazenado".equals(descricaoOffset)) {
                offset = armazenado == null ? OffsetSpecification.first() : OffsetSpecification.offset(armazenado + 1);
                descricaoOffset = armazenado == null ? "first (nenhum offset armazenado)" : "offset " + (armazenado + 1) + " (armazenado + 1)";
            }
        }
        long inicio = System.nanoTime();
        List<Lida> lidas = new CopyOnWriteArrayList<>();
        AtomicLong ultimaNova = new AtomicLong(System.nanoTime());
        CountDownLatch cheio = new CountDownLatch(1);
        String cli = CliUtils.semEquivalente("subscribe abre um consumidor no protocolo stream a partir de " + descricaoOffset
                + "; para ver os consumidores ativos: " + CliUtils.rabbitmqStreams("list_stream_consumers --vhost " + Lab.VHOST));
        MessageHandler manipulador = (contexto, mensagem) -> {
            if (lidas.size() < maximo) {
                lidas.add(new Lida(MensagensUtils.deStream(mensagem, contexto.offset(), contexto.timestamp()),
                        superStream ? contexto.stream() : null));
                ultimaNova.set(System.nanoTime());
            }
            if (lidas.size() >= maximo) {
                cheio.countDown();
            }
        };
        Consumer consumidor = null;
        try {
            ConsumerBuilder construtor = ambiente().consumerBuilder();
            construtor = superStream ? construtor.superStream(stream) : construtor.stream(stream);
            construtor.offset(offset).messageHandler(manipulador);
            if (nome != null && !nome.isBlank() && !superStream) {
                construtor.name(nome).manualTrackingStrategy().builder();
            } else {
                construtor.noTrackingStrategy();
            }
            consumidor = construtor.build();
            registrar("subscribe", stream, OK, inicio, identidade(), cabecalhosLeitura(descricaoOffset, nome), null, null, null, cli);
            long fimMaximo = System.nanoTime() + Duration.ofSeconds(8).toNanos();
            while (cheio.getCount() > 0 && System.nanoTime() < fimMaximo
                    && System.nanoTime() - ultimaNova.get() < ocioso.toNanos()) {
                cheio.await(100, TimeUnit.MILLISECONDS);
            }
            List<Lida> resultado = List.copyOf(lidas).subList(0, Math.min(lidas.size(), maximo));
            if (armazenar && nome != null && !nome.isBlank() && !superStream && !resultado.isEmpty()) {
                long ultimo = resultado.getLast().mensagem().offset();
                long inicioStore = System.nanoTime();
                consumidor.store(ultimo);
                armazenado = ultimo;
                registrar("store_offset", stream, OK, inicioStore, identidade(), List.of("reference: " + nome, "offset: " + ultimo), null,
                        "offset " + ultimo + " gravado no próprio stream para o consumidor " + nome, null,
                        CliUtils.aproximado(CliUtils.rabbitmqStreams("list_stream_tracking " + stream + " --vhost " + Lab.VHOST),
                                "store_offset não tem CLI; list_stream_tracking mostra o offset gravado"));
            }
            return new Leitura(resultado, armazenado);
        } catch (StreamException e) {
            registrar("subscribe", stream, (int) e.getCode(), inicio, identidade(), cabecalhosLeitura(descricaoOffset, nome), null, null,
                    e.getMessage(), cli);
            throw erro("subscribe", stream, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Leitura(List.copyOf(lidas), armazenado);
        } finally {
            if (consumidor != null) {
                consumidor.close();
            }
        }
    }

    /** query_offset: o último offset armazenado para o consumidor {@code nome} (null se nunca armazenou). */
    public Long consultarOffset(String stream, String nome) {
        long inicio = System.nanoTime();
        String cli = CliUtils.rabbitmqStreams("list_stream_tracking " + stream + " --vhost " + Lab.VHOST);
        Consumer consumidor = null;
        try {
            consumidor = ambiente().consumerBuilder().stream(stream).name(nome).offset(OffsetSpecification.next())
                    .manualTrackingStrategy().builder().messageHandler((c, m) -> {
                    }).build();
            long offset = consumidor.storedOffset();
            registrar("query_offset", stream, OK, inicio, identidade(), List.of("reference: " + nome), null, "offset armazenado: " + offset, null, cli);
            return offset;
        } catch (NoOffsetException e) {
            registrar("query_offset", stream, 19, inicio, identidade(), List.of("reference: " + nome), null,
                    "NO_OFFSET (esperado): o consumidor " + nome + " ainda não armazenou offset", null, cli);
            return null;
        } catch (StreamException e) {
            registrar("query_offset", stream, (int) e.getCode(), inicio, identidade(), List.of("reference: " + nome), null, null, e.getMessage(), cli);
            throw erro("query_offset", stream, e);
        } finally {
            if (consumidor != null) {
                consumidor.close();
            }
        }
    }

    /** Consumidor de longa duração (consumidores simulados no modo STREAM); quem chama fecha. */
    public Consumer consumidorContinuo(String stream, OffsetSpecification offset, MessageHandler manipulador) {
        try {
            return ambiente().consumerBuilder().stream(stream).offset(offset).noTrackingStrategy().messageHandler(manipulador).build();
        } catch (StreamException e) {
            throw erro("subscribe", stream, e);
        }
    }

    private static List<String> cabecalhosLeitura(String offset, String nome) {
        List<String> cabecalhos = new ArrayList<>(List.of("offset: " + offset));
        if (nome != null && !nome.isBlank()) {
            cabecalhos.add("reference: " + nome);
        }
        return cabecalhos;
    }

    private RuntimeException erro(String operacao, String stream, StreamException e) {
        String mensagem = "O protocolo stream recusou o " + operacao + " em " + stream + " (código " + e.getCode() + "): " + e.getMessage();
        return switch (e.getCode()) {
            case 2 -> new RecusadoException("protocolo stream", 404, "STREAM_DOES_NOT_EXIST", mensagem + ". Use Preparar dados.", operacao, stream);
            case 5 -> new RecusadoException("protocolo stream", 409, "STREAM_ALREADY_EXISTS", mensagem, operacao, stream);
            case 16 -> new RecusadoException("protocolo stream", 403, "ACCESS_REFUSED", mensagem, operacao, stream);
            case 6, 15 -> new RabbitIndisponivelException(mensagem + ". O stream está sem líder disponível (nó parado?): espere a eleição.", e);
            default -> new RabbitIndisponivelException(mensagem, e);
        };
    }

    private void registrar(String metodo, String stream, Integer status, long inicio, String quem, List<String> cabecalhos, String corpo,
                           String resposta, String erro, String cli) {
        if (!RegistroChamadas.ativo()) {
            return;
        }
        registro.registrar(new ChamadaDto(ChamadaDto.ALVO_STREAM, cli, metodo, Lab.VHOST + "/" + stream, status,
                RegistroChamadas.duracaoMs(inicio), quem, cabecalhos, MascaraUtils.truncar(corpo), MascaraUtils.truncar(resposta), erro));
    }

    @PreDestroy
    synchronized void fechar() {
        if (ambiente != null) {
            try {
                ambiente.close();
            } catch (Exception e) {
                // já fechado
            }
        }
    }
}
