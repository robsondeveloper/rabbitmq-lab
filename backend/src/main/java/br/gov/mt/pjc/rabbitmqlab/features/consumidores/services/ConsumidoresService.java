package br.gov.mt.pjc.rabbitmqlab.features.consumidores.services;

import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.CargaDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.ConsumidorDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.ConsumidorRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.EventoConsumidorDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.enums.ModoConsumidorEnum;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.enums.TipoEventoEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.RemocaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.StreamInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.mutiny.Multi;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Consumidores simulados por sessão de tela. A sessão termina (e seus consumidores e gerador de carga param) quando o
 * último fluxo SSE fecha, ou depois de 60 s sem nenhum assinante (tela que criou consumidores sem abrir o SSE).
 */
@ApplicationScoped
public class ConsumidoresService {

    private static final Logger LOG = Logger.getLogger(ConsumidoresService.class);
    public static final int MAX_POR_SESSAO = 12;
    public static final int MAX_SESSOES = 50;
    private static final Duration SEM_ASSINANTE = Duration.ofSeconds(60);
    private static final Duration PING = Duration.ofSeconds(10);

    @Inject
    ConexoesAmqp conexoes;

    @Inject
    StreamInstrumentado streams;

    @Inject
    RegistroChamadas registro;

    private final Map<String, SessaoConsumidores> sessoes = new ConcurrentHashMap<>();
    private ScheduledExecutorService vigia;

    void aoIniciar(@Observes StartupEvent evento) {
        vigia = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("vigia-sessoes").factory());
        vigia.scheduleAtFixedRate(this::encerrarAbandonadas, 15, 15, TimeUnit.SECONDS);
        conexoes.aoMudarBloqueio(bloqueio -> sessoes.values().forEach(sessao -> sessao.emitir(
                bloqueio.bloqueada() ? TipoEventoEnum.BLOQUEADO : TipoEventoEnum.DESBLOQUEADO, "conexão " + bloqueio.uso().getRotulo(), null, null,
                bloqueio.bloqueada() ? "connection.blocked: " + bloqueio.motivo() + ". O broker parou de ler o que esta conexão publica."
                        : "connection.unblocked: o alarme passou e a conexão volta a publicar", null)));
    }

    void aoParar(@Observes ShutdownEvent evento) {
        if (vigia != null) {
            vigia.shutdownNow();
        }
        new ArrayList<>(sessoes.keySet()).forEach(this::encerrar);
    }

    /** Fluxo SSE da sessão: eventos dos consumidores + PING a cada 10 s. Ao fechar o último, a sessão termina. */
    public Multi<EventoConsumidorDto> eventos(String id) {
        SessaoConsumidores sessao = sessao(id);
        Multi<EventoConsumidorDto> pings = Multi.createFrom().ticks().every(PING)
                .map(t -> new EventoConsumidorDto(TipoEventoEnum.PING.name(), null, null, Instant.now().toString(), null, null, null));
        return Multi.createBy().merging().streams(sessao.processador(), pings)
                .onSubscription().invoke(assinatura -> sessao.assinou())
                .onTermination().invoke(() -> {
                    if (sessao.saiu() <= 0) {
                        encerrar(id);
                    }
                });
    }

    public ConsumidorDto iniciar(ConsumidorRequestDto pedido) {
        SessaoConsumidores sessao = sessao(pedido.sessao());
        if (sessao.getConsumidores().containsKey(pedido.nome())) {
            throw new IllegalArgumentException("Já existe um consumidor " + pedido.nome() + " nesta tela: pare-o antes ou use outro nome");
        }
        if (sessao.getConsumidores().size() >= MAX_POR_SESSAO) {
            throw new IllegalArgumentException("Limite de " + MAX_POR_SESSAO + " consumidores por tela");
        }
        if (pedido.modo() == ModoConsumidorEnum.STREAM && !Lab.EVENTOS.equals(pedido.fila()) && !pedido.fila().startsWith(Lab.EVENTOS_PARTICIONADOS)) {
            throw new IllegalArgumentException("O modo STREAM consome de um stream: " + Lab.EVENTOS + " ou uma partição de " + Lab.EVENTOS_PARTICIONADOS);
        }
        ConsumidorSimulado consumidor = new ConsumidorSimulado(pedido, sessao);
        Consumer<ChamadaDto> destino = destinoRequisicao();
        if (pedido.modo() == ModoConsumidorEnum.STREAM) {
            consumidor.iniciarStream(streams, destino);
        } else {
            consumidor.iniciarAmqp(conexoes, destino);
        }
        sessao.getConsumidores().put(pedido.nome(), consumidor);
        sessao.tocar();
        return consumidor.dto();
    }

    public List<ConsumidorDto> listar(String id) {
        SessaoConsumidores sessao = sessoes.get(id);
        if (sessao == null) {
            return List.of();
        }
        sessao.tocar();
        return sessao.getConsumidores().values().stream().map(ConsumidorSimulado::dto).toList();
    }

    public RemocaoDto parar(String id, String nome, boolean abrupto) {
        SessaoConsumidores sessao = sessoes.get(id);
        ConsumidorSimulado consumidor = sessao == null ? null : sessao.getConsumidores().remove(nome);
        if (consumidor == null) {
            return new RemocaoDto(nome, false);
        }
        consumidor.parar(abrupto, destinoRequisicao());
        return new RemocaoDto(nome, true);
    }

    public List<RemocaoDto> pararTodos(String id) {
        SessaoConsumidores sessao = sessoes.get(id);
        if (sessao == null) {
            return List.of();
        }
        List<RemocaoDto> remocoes = new ArrayList<>();
        for (String nome : new ArrayList<>(sessao.getConsumidores().keySet())) {
            remocoes.add(parar(id, nome, false));
        }
        if (sessao.getCarga() != null && sessao.getCarga().ligado()) {
            sessao.getCarga().desligar();
            remocoes.add(new RemocaoDto("gerador de carga", true));
        }
        return remocoes;
    }

    /** Liga ou desliga o gerador de carga da sessão. */
    public CargaDto carga(String id, boolean ligado, int porSegundo, String fila) {
        SessaoConsumidores sessao = sessao(id);
        GeradorCarga atual = sessao.getCarga();
        if (atual != null && atual.ligado()) {
            atual.desligar();
        }
        if (!ligado) {
            return atual == null ? new CargaDto(false, porSegundo, fila, 0) : desligado(atual.dto());
        }
        GeradorCarga gerador = new GeradorCarga(conexoes, sessao, fila, porSegundo);
        sessao.carga(gerador);
        if (RegistroChamadas.ativo()) {
            registro.registrar(new ChamadaDto(ChamadaDto.ALVO_AMQP, GeradorCarga.cli(fila, porSegundo), "basic.publish",
                    Lab.VHOST + "//" + fila, null, 0, conexoes.identidadeApp() + " (gerador de carga)",
                    List.of("taxa: " + porSegundo + " msg/s", "delivery_mode: 2 (persistente)"), "carga-1, carga-2, ...",
                    "gerador ligado: as publicações aparecem no painel, não uma a uma no terminal", null));
        }
        return gerador.dto();
    }

    /** Há algum consumidor simulado (de qualquer sessão) nesta fila e neste modo? */
    public boolean existeConsumidor(String fila, ModoConsumidorEnum modo) {
        return sessoes.values().stream().flatMap(s -> s.getConsumidores().values().stream())
                .anyMatch(c -> c.getFila().equals(fila) && c.getModo() == modo);
    }

    private static CargaDto desligado(CargaDto carga) {
        return new CargaDto(false, carga.porSegundo(), carga.fila(), carga.publicadas());
    }

    private SessaoConsumidores sessao(String id) {
        SessaoConsumidores existente = sessoes.get(id);
        if (existente != null) {
            return existente;
        }
        if (sessoes.size() >= MAX_SESSOES) {
            encerrarAbandonadas();
            if (sessoes.size() >= MAX_SESSOES) {
                throw new IllegalArgumentException("Limite de " + MAX_SESSOES + " telas com consumidores simultâneas: feche abas antigas");
            }
        }
        return sessoes.computeIfAbsent(id, SessaoConsumidores::new);
    }

    private void encerrar(String id) {
        SessaoConsumidores sessao = sessoes.remove(id);
        if (sessao == null) {
            return;
        }
        sessao.getConsumidores().values().forEach(consumidor -> {
            try {
                consumidor.parar(false, null);
            } catch (RuntimeException e) {
                LOG.debugf("Consumidor %s já parado: %s", consumidor.getNome(), e.getMessage());
            }
        });
        sessao.getConsumidores().clear();
        if (sessao.getCarga() != null) {
            sessao.getCarga().desligar();
        }
        sessao.processador().onComplete();
        LOG.debugf("Sessão %s encerrada", id);
    }

    private void encerrarAbandonadas() {
        Instant limite = Instant.now().minus(SEM_ASSINANTE);
        sessoes.values().stream()
                .filter(sessao -> sessao.assinantes() <= 0 && sessao.getUltimaAtividade().isBefore(limite))
                .map(SessaoConsumidores::getId)
                .toList()
                .forEach(this::encerrar);
    }

    private Consumer<ChamadaDto> destinoRequisicao() {
        return RegistroChamadas.ativo() ? registro::registrar : chamada -> {
        };
    }

    /** CLI para listar os consumidores (aparece nas telas). */
    public static String cliConsumidores() {
        return CliUtils.rabbitmqadmin("list consumers");
    }
}
