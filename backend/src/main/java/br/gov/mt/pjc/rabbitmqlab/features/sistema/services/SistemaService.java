package br.gov.mt.pjc.rabbitmqlab.features.sistema.services;

import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.CredenciaisDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.EnderecoDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.PassoPreparacaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.PreparacaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.SaudeDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.StatusDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.enums.EstadoServidorEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class SistemaService {

    @Inject
    GerenciamentoClient gerenciamento;

    @Inject
    PreparacaoService preparacao;

    @Inject
    RegistroChamadas registro;

    @ConfigProperty(name = "rabbitmq.senha")
    String senhaAdmin;

    @ConfigProperty(name = "lab.senha-app")
    String senhaApp;

    @ConfigProperty(name = "lab.senha-leitor")
    String senhaLeitor;

    /** Nunca falha: sem resposta, INDISPONIVEL. As chamadas são silenciosas (o badge consulta a cada 15 s). */
    public ResultadoDto<SaudeDto> saude() {
        long inicio = System.nanoTime();
        JsonNode overview = gerenciamento.silencioso("/api/overview?columns=rabbitmq_version,cluster_name");
        if (overview == null) {
            return registro.resultado(new SaudeDto(EstadoServidorEnum.INDISPONIVEL.name(), null, RegistroChamadas.duracaoMs(inicio),
                    "A API de gerenciamento não respondeu em nenhum nó. O cluster está no ar? (docker compose ps)"));
        }
        double latencia = RegistroChamadas.duracaoMs(inicio);
        String versao = JsonUtils.texto(overview, "rabbitmq_version");
        JsonNode nos = gerenciamento.silencioso("/api/nodes?columns=name,running,mem_alarm,disk_free_alarm");
        long total = nos == null ? 0 : nos.size();
        long rodando = nos == null ? 0 : nos.valueStream().filter(n -> JsonUtils.logico(n, "running")).count();
        boolean alarme = nos != null && nos.valueStream().anyMatch(n -> JsonUtils.logico(n, "mem_alarm") || JsonUtils.logico(n, "disk_free_alarm"));
        JsonNode filas = gerenciamento.silencioso("/api/queues/" + Lab.VHOST + "?columns=name");
        long filasLab = filas == null ? 0 : filas.valueStream().filter(f -> Lab.doLabOuTeste(JsonUtils.texto(f, "name"))).count();
        boolean preparado = filas != null && filasLab >= Lab.FILAS.size();

        EstadoServidorEnum estado = rodando == 3 && !alarme && preparado ? EstadoServidorEnum.ATIVO : EstadoServidorEnum.DEGRADADO;
        List<String> detalhes = new ArrayList<>();
        detalhes.add(rodando + " de " + Math.max(total, 3) + " nós em execução");
        if (alarme) {
            detalhes.add("alarme de recurso ativo: publicadores bloqueados");
        }
        detalhes.add(filas == null ? "vhost lab não existe (use Preparar dados)"
                : preparado ? "vhost lab com " + filasLab + " filas" : "lab incompleto: " + filasLab + " de " + Lab.FILAS.size() + " filas (use Preparar dados)");
        return registro.resultado(new SaudeDto(estado.name(), versao, latencia, String.join("; ", detalhes)));
    }

    public ResultadoDto<StatusDto> status() {
        JsonNode overview = gerenciamento.get("/api/overview");
        JsonNode nos = gerenciamento.get("/api/nodes");
        JsonNode flags = gerenciamento.get("/api/feature-flags");
        boolean khepri = flags.valueStream().anyMatch(f -> "khepri_db".equals(JsonUtils.texto(f, "name"))
                && "enabled".equals(JsonUtils.texto(f, "state")));
        JsonNode vhost = gerenciamento.getOuNulo("/api/vhosts/" + Lab.VHOST);
        JsonNode filas = vhost == null ? JsonUtils.lista() : gerenciamento.get("/api/queues/" + Lab.VHOST);
        JsonNode exchanges = vhost == null ? JsonUtils.lista() : gerenciamento.get("/api/exchanges/" + Lab.VHOST);
        JsonNode conexoes = gerenciamento.get("/api/connections");

        List<StatusDto.NoDto> listaNos = new ArrayList<>();
        List<String> alarmes = new ArrayList<>();
        String erlang = null;
        for (JsonNode no : nos) {
            String nome = JsonUtils.texto(no, "name");
            boolean memoria = JsonUtils.logico(no, "mem_alarm");
            boolean disco = JsonUtils.logico(no, "disk_free_alarm");
            if (memoria) {
                alarmes.add("Alarme de memória em " + nome + ": publicadores bloqueados em todo o cluster");
            }
            if (disco) {
                alarmes.add("Alarme de disco em " + nome + ": publicadores bloqueados em todo o cluster");
            }
            if (erlang == null && JsonUtils.texto(no, "erlang_version") != null) {
                erlang = JsonUtils.texto(no, "erlang_version");
            }
            listaNos.add(new StatusDto.NoDto(nome, JsonUtils.logico(no, "running"), JsonUtils.numero(no, "mem_used", 0),
                    JsonUtils.numero(no, "mem_limit", 0), memoria, JsonUtils.numero(no, "disk_free", 0),
                    JsonUtils.numero(no, "disk_free_limit", 0), disco, JsonUtils.numero(no, "uptime", 0) / 1000,
                    JsonUtils.numero(no, "proc_used", 0)));
        }
        if (erlang == null) {
            erlang = JsonUtils.texto(overview, "erlang_version");
        }

        List<StatusDto.FilaResumoDto> listaFilas = new ArrayList<>();
        long mensagens = 0, prontas = 0, naoConfirmadas = 0, consumidores = 0;
        for (JsonNode fila : filas) {
            long m = JsonUtils.numero(fila, "messages", 0);
            long p = JsonUtils.numero(fila, "messages_ready", 0);
            long n = JsonUtils.numero(fila, "messages_unacknowledged", 0);
            long c = JsonUtils.numero(fila, "consumers", 0);
            mensagens += m;
            prontas += p;
            naoConfirmadas += n;
            consumidores += c;
            String tipo = JsonUtils.texto(fila, "type");
            String no = JsonUtils.texto(fila, "leader") != null ? JsonUtils.texto(fila, "leader") : JsonUtils.texto(fila, "node");
            listaFilas.add(new StatusDto.FilaResumoDto(JsonUtils.texto(fila, "name"), tipo, JsonUtils.logico(fila, "durable"), m, p, n, c, no,
                    JsonUtils.textos(fila.path("members")), JsonUtils.texto(fila, "policy"), JsonUtils.paraMapa(fila.path("arguments"))));
        }

        List<StatusDto.ExchangeResumoDto> listaExchanges = new ArrayList<>();
        for (JsonNode exchange : exchanges) {
            String nome = JsonUtils.texto(exchange, "name");
            if (Lab.doLabOuTeste(nome)) {
                listaExchanges.add(new StatusDto.ExchangeResumoDto(nome, JsonUtils.texto(exchange, "type"), JsonUtils.logico(exchange, "durable"),
                        JsonUtils.paraMapa(exchange.path("arguments"))));
            }
        }

        List<StatusDto.ConexaoDto> listaConexoes = new ArrayList<>();
        long canais = 0;
        for (JsonNode conexao : conexoes) {
            long c = JsonUtils.numero(conexao, "channels", 0);
            canais += c;
            listaConexoes.add(new StatusDto.ConexaoDto(JsonUtils.texto(conexao, "name"), JsonUtils.texto(conexao, "user"),
                    JsonUtils.texto(conexao.path("client_properties"), "connection_name"), JsonUtils.texto(conexao, "node"), c));
        }

        StatusDto.TotaisDto totais = new StatusDto.TotaisDto(listaFilas.size(), listaExchanges.size(), listaConexoes.size(), canais,
                consumidores, mensagens, prontas, naoConfirmadas);
        return registro.resultado(new StatusDto(JsonUtils.texto(overview, "rabbitmq_version"), erlang, JsonUtils.texto(overview, "cluster_name"),
                khepri ? "Khepri (Raft)" : "Mnesia", listaNos, totais, listaFilas, listaExchanges, listaConexoes, alarmes));
    }

    public ResultadoDto<PreparacaoDto> preparar() {
        return registro.resultado(preparacao.preparar());
    }

    public ResultadoDto<PreparacaoDto> recriar() {
        List<PassoPreparacaoDto> passos = new ArrayList<>(preparacao.apagarTudo());
        passos.addAll(preparacao.preparar().passos());
        return registro.resultado(new PreparacaoDto(passos));
    }

    public ResultadoDto<CredenciaisDto> credenciais() {
        List<EnderecoDto> enderecos = List.of(
                new EnderecoDto("Interface de gerenciamento (lab_admin / " + senhaAdmin + ")", Lab.GERENCIAMENTO_HOST),
                new EnderecoDto("AMQP 0-9-1 (vhost lab)", Lab.AMQP_HOST),
                new EnderecoDto("Protocolo stream (vhost lab)", Lab.STREAM_HOST),
                new EnderecoDto("Swagger do backend", Lab.BACKEND_HOST + "/q/swagger-ui"),
                new EnderecoDto("Frontend", Lab.FRONTEND_HOST));
        List<CredenciaisDto.UsuarioDto> usuarios = List.of(
                new CredenciaisDto.UsuarioDto(Lab.ADMIN, senhaAdmin, "Administrador (tag administrator): prepara o lab pela API de gerenciamento",
                        ".*", ".*", ".*"),
                new CredenciaisDto.UsuarioDto(Lab.APP, senhaApp, "Aplicação: publica e consome por AMQP e stream",
                        Lab.PERM_APP_CONFIGURE, Lab.PERM_APP_WRITE, Lab.PERM_APP_READ),
                new CredenciaisDto.UsuarioDto(Lab.LEITOR, senhaLeitor, "Somente leitura: consome de lab.*, não publica nem declara",
                        "", "", Lab.PERM_LEITOR_READ));
        List<String> comandos = List.of(
                CliUtils.rabbitmqctl("cluster_status"),
                CliUtils.rabbitmqadmin("list queues"),
                CliUtils.rabbitmqadmin("list exchanges"),
                CliUtils.rabbitmqadmin("list bindings"),
                CliUtils.rabbitmqQueues("quorum_status " + Lab.PEDIDOS_QUORUM + " --vhost " + Lab.VHOST),
                CliUtils.rabbitmqStreams("stream_status " + Lab.EVENTOS + " --vhost " + Lab.VHOST),
                CliUtils.rabbitmqctl("list_permissions -p " + Lab.VHOST),
                "curl -s -u " + Lab.ADMIN + " '" + Lab.GERENCIAMENTO_HOST + "/api/overview'");
        return registro.resultado(new CredenciaisDto(enderecos, usuarios,
                "Senhas fixas de ESTUDO (rabbitmq/rabbitmq.conf e application.properties): nunca use em produção. "
                        + "O curl -u lab_admin pede a senha; o rabbitmqadmin do container rabbitmq-cli já está configurado.", comandos));
    }
}
