package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import com.rabbitmq.client.Address;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lombok.Getter;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * Conexões AMQP 0-9-1 do backend, todas com o usuário lab_app no vhost lab. Cada uso tem sua conexão (aparece com nome
 * próprio na interface de gerenciamento e em /api/connections):
 *
 * <ul>
 *   <li>{@link Uso#REQUISICOES}: os métodos feitos durante as requisições das telas (um canal curto por requisição);</li>
 *   <li>{@link Uso#CONSUMIDORES}: os consumidores simulados e o gerador de carga (um canal por consumidor);</li>
 *   <li>{@link Uso#FLUXO}: a publicação de teste do módulo Fluxo. Separada para que, com o alarme de memória ligado,
 *       só ela fique bloqueada (o broker bloqueia a conexão que tenta publicar).</li>
 * </ul>
 *
 * <p>Recuperação automática ligada: se o nó cair, o cliente reconecta em outro nó da lista ({@code rabbitmq.host}).
 */
@ApplicationScoped
public class ConexoesAmqp {

    private static final Logger LOG = Logger.getLogger(ConexoesAmqp.class);
    /** Timeout dos métodos síncronos (queue.declare, basic.get...): sem resposta do broker, o backend não trava. */
    public static final int TIMEOUT_RPC_MS = 5000;

    public enum Uso {
        REQUISICOES("requisições"), CONSUMIDORES("consumidores simulados"), FLUXO("teste de fluxo");

        @Getter
        private final String rotulo;

        Uso(String rotulo) {
            this.rotulo = rotulo;
        }
    }

    /** connection.blocked / connection.unblocked recebido numa conexão. */
    public record EventoBloqueio(Uso uso, boolean bloqueada, String motivo, Instant hora) {
    }

    @ConfigProperty(name = "rabbitmq.host")
    String hosts;

    @ConfigProperty(name = "rabbitmq.porta-amqp")
    int porta;

    @ConfigProperty(name = "lab.usuario-app")
    String usuarioApp;

    @ConfigProperty(name = "lab.senha-app")
    String senhaApp;

    @ConfigProperty(name = "lab.usuario-leitor")
    String usuarioLeitor;

    @ConfigProperty(name = "lab.senha-leitor")
    String senhaLeitor;

    @Inject
    RegistroChamadas registro;

    private final Map<Uso, Connection> conexoes = new EnumMap<>(Uso.class);
    private final Map<Uso, EventoBloqueio> bloqueios = new EnumMap<>(Uso.class);
    private final List<Consumer<EventoBloqueio>> ouvintes = new CopyOnWriteArrayList<>();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public String usuarioApp() {
        return usuarioApp;
    }

    public String identidadeApp() {
        return "usuário " + usuarioApp;
    }

    /** Recebe connection.blocked/unblocked de todas as conexões (os consumidores simulados repassam por SSE). */
    public void aoMudarBloqueio(Consumer<EventoBloqueio> ouvinte) {
        ouvintes.add(ouvinte);
    }

    /** Estado de bloqueio mais recente de cada conexão (só as que já receberam connection.blocked). */
    public synchronized Map<Uso, EventoBloqueio> bloqueios() {
        return Map.copyOf(bloqueios);
    }

    /** A conexão do uso, criada na primeira vez (e recriada se foi fechada de vez). */
    public synchronized Connection conexao(Uso uso) {
        Connection atual = conexoes.get(uso);
        if (atual != null && atual.isOpen()) {
            return atual;
        }
        Connection nova = abrir(usuarioApp, senhaApp, "rabbitmq-lab-backend (" + uso.getRotulo() + ")", true);
        nova.addBlockedListener(motivo -> mudarBloqueio(new EventoBloqueio(uso, true, motivo, Instant.now())),
                () -> mudarBloqueio(new EventoBloqueio(uso, false, null, Instant.now())));
        conexoes.put(uso, nova);
        return nova;
    }

    /** Uma conexão que o chamador fecha (fila exclusiva, console com outro usuário). */
    public Connection conexaoTemporaria(String nome, boolean leitor) {
        return leitor ? abrir(usuarioLeitor, senhaLeitor, nome, false) : abrir(usuarioApp, senhaApp, nome, false);
    }

    public String usuario(boolean leitor) {
        return leitor ? usuarioLeitor : usuarioApp;
    }

    /** Canal da requisição atual: cada método vai para o terminal. */
    public CanalInstrumentado canal(Uso uso) {
        Consumer<ChamadaDto> destino = RegistroChamadas.ativo() ? registro::registrar : null;
        return canal(uso, identidadeApp(), destino);
    }

    public CanalInstrumentado canal(Uso uso, String identidade, Consumer<ChamadaDto> destino) {
        return new CanalInstrumentado(() -> abrirCanal(conexao(uso)), identidade, destino).bloqueio(() -> bloqueada(uso));
    }

    /** A conexão do uso recebeu connection.blocked e ainda não recebeu connection.unblocked? */
    public synchronized boolean bloqueada(Uso uso) {
        EventoBloqueio evento = bloqueios.get(uso);
        return evento != null && evento.bloqueada();
    }

    /** O bloqueio ativo mais antigo, de qualquer conexão (null se nenhuma está bloqueada). */
    public synchronized EventoBloqueio bloqueioAtivo() {
        return bloqueios.values().stream().filter(EventoBloqueio::bloqueada).findFirst().orElse(null);
    }

    /** Mensagem para o aluno quando uma operação esbarra numa conexão bloqueada pelo alarme de recurso. */
    public static String explicarBloqueio(EventoBloqueio bloqueio) {
        return "O broker bloqueou a conexão (connection.blocked: " + bloqueio.motivo() + ", desde " + bloqueio.hora() + "). Com um alarme "
                + "de memória ou disco ligado, o RabbitMQ para de ler tudo o que as conexões publicadoras enviam, em todo o cluster. Restaure "
                + "o limite: docker exec -it " + Lab.CONTAINER_NO1 + " rabbitmqctl set_vm_memory_high_watermark 0.6";
    }

    /** Canal numa conexão já aberta (temporária). */
    public CanalInstrumentado canal(Connection conexao, String identidade) {
        Consumer<ChamadaDto> destino = RegistroChamadas.ativo() ? registro::registrar : null;
        return new CanalInstrumentado(() -> abrirCanal(conexao), identidade, destino);
    }

    /** Nó em que a conexão do uso está (muda depois de uma reconexão). */
    public String no(Uso uso) {
        Connection conexao = conexoes.get(uso);
        return conexao == null || !conexao.isOpen() ? null : conexao.getAddress().getHostName();
    }

    public static Channel abrirCanal(Connection conexao) {
        try {
            Channel canal = conexao.createChannel();
            if (canal == null) {
                throw new RabbitIndisponivelException("O broker não liberou um novo canal nesta conexão (limite de canais).");
            }
            return canal;
        } catch (IOException e) {
            throw new RabbitIndisponivelException("Não foi possível abrir um canal AMQP: " + e.getMessage(), e);
        }
    }

    private Connection abrir(String usuario, String senha, String nome, boolean recuperar) {
        ConnectionFactory fabrica = new ConnectionFactory();
        fabrica.setUsername(usuario);
        fabrica.setPassword(senha);
        fabrica.setVirtualHost(Lab.VHOST);
        fabrica.setConnectionTimeout(3000);
        fabrica.setChannelRpcTimeout(TIMEOUT_RPC_MS);
        fabrica.setRequestedHeartbeat(10);
        fabrica.setShutdownTimeout(2000);
        fabrica.setAutomaticRecoveryEnabled(recuperar);
        fabrica.setTopologyRecoveryEnabled(recuperar);
        fabrica.setNetworkRecoveryInterval(2000);
        fabrica.setSharedExecutor(executor);
        List<Address> enderecos = Arrays.stream(hosts.split(","))
                .map(String::trim).filter(h -> !h.isEmpty())
                .map(h -> new Address(h, porta)).toList();
        try {
            return fabrica.newConnection(enderecos, nome);
        } catch (IOException | TimeoutException e) {
            CodigosAmqp.Fechamento fechamento = CodigosAmqp.fechamento(e);
            if (fechamento != null && fechamento.codigo() == CodigosAmqp.NOT_ALLOWED) {
                throw new RabbitIndisponivelException("O vhost lab ainda não existe (" + fechamento.texto() + "). Use Preparar dados na "
                        + "tela Início, ou espere o backend terminar a preparação automática.", e);
            }
            if (fechamento != null && fechamento.codigo() == CodigosAmqp.ACCESS_REFUSED) {
                throw new RabbitIndisponivelException("O RabbitMQ recusou o login de " + usuario + " (" + fechamento.texto()
                        + "). Os usuários do lab são criados pelo Preparar dados.", e);
            }
            throw new RabbitIndisponivelException("Não foi possível conectar por AMQP em " + enderecos + " (" + e.getMessage()
                    + "). O cluster está em execução? (docker compose ps)", e);
        }
    }

    private void mudarBloqueio(EventoBloqueio evento) {
        synchronized (this) {
            EventoBloqueio anterior = bloqueios.get(evento.uso());
            if (anterior != null && anterior.bloqueada() == evento.bloqueada()) {
                return;
            }
            if (anterior == null && !evento.bloqueada()) {
                return;
            }
            bloqueios.put(evento.uso(), evento);
        }
        LOG.infof("Conexão %s %s%s", evento.uso().getRotulo(), evento.bloqueada() ? "BLOQUEADA pelo broker: " : "desbloqueada",
                evento.motivo() == null ? "" : evento.motivo());
        ouvintes.forEach(ouvinte -> ouvinte.accept(evento));
    }

    @PreDestroy
    synchronized void fechar() {
        conexoes.values().forEach(conexao -> {
            try {
                conexao.close(1000);
            } catch (Exception e) {
                // já fechada
            }
        });
        executor.shutdownNow();
    }
}
