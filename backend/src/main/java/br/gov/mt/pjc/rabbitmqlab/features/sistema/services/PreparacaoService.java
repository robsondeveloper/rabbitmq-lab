package br.gov.mt.pjc.rabbitmqlab.features.sistema.services;

import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.PassoPreparacaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.PreparacaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.enums.SituacaoPassoEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.http.LabIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.StreamInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Cria os objetos do lab de forma idempotente, pela API de gerenciamento com lab_admin: cada passo consulta antes de
 * criar e responde CRIADO, JA_EXISTIA ou ATUALIZADO. O super stream é criado pelo protocolo stream (lab_app).
 */
@ApplicationScoped
public class PreparacaoService {

    @Inject
    GerenciamentoClient gerenciamento;

    @Inject
    StreamInstrumentado streams;

    @ConfigProperty(name = "lab.senha-app")
    String senhaApp;

    @ConfigProperty(name = "lab.senha-leitor")
    String senhaLeitor;

    public synchronized PreparacaoDto preparar() {
        List<PassoPreparacaoDto> passos = new ArrayList<>();

        // 1. Cluster: os 3 nós precisam estar em execução para criar filas quorum com 3 membros
        JsonNode nos = gerenciamento.get("/api/nodes?columns=name,running");
        long emExecucao = nos.valueStream().filter(no -> JsonUtils.logico(no, "running")).count();
        if (emExecucao < 2) {
            throw new LabIndisponivelException("Só " + emExecucao + " de 3 nós em execução: filas quorum precisam de maioria (2 de 3). "
                    + "Suba os nós: docker compose start rabbitmq-1 rabbitmq-2 rabbitmq-3");
        }
        passos.add(passo("Cluster com " + emExecucao + " de 3 nós em execução", SituacaoPassoEnum.JA_EXISTIA));

        // 2. Vhost
        String caminhoVhost = "/api/vhosts/" + Lab.VHOST;
        if (gerenciamento.getOuNulo(caminhoVhost) != null) {
            passos.add(passo("Vhost " + Lab.VHOST, SituacaoPassoEnum.JA_EXISTIA));
        } else {
            gerenciamento.enviar("PUT", caminhoVhost, Map.of("description", "Laboratório de estudo do RabbitMQ", "default_queue_type", "classic"));
            passos.add(passo("Vhost " + Lab.VHOST, SituacaoPassoEnum.CRIADO));
        }

        // 3. Usuários e permissões
        passos.add(usuario(Lab.APP, senhaApp, "Aplicação do lab: publica e consome"));
        passos.add(usuario(Lab.LEITOR, senhaLeitor, "Somente leitura"));
        passos.add(permissoes(Lab.ADMIN, ".*", ".*", ".*"));
        passos.add(permissoes(Lab.APP, Lab.PERM_APP_CONFIGURE, Lab.PERM_APP_WRITE, Lab.PERM_APP_READ));
        passos.add(permissoes(Lab.LEITOR, "", "", Lab.PERM_LEITOR_READ));

        // 4. Policy de DLX das filas lab.tarefas.* (antes das filas, para já nascerem com ela)
        passos.add(policyDlx());

        // 5. Exchanges
        for (Lab.ExchangeLab exchange : Lab.EXCHANGES) {
            passos.add(exchange(exchange));
        }

        // 6. Filas (classic, quorum e o stream lab.eventos)
        for (Lab.FilaLab fila : Lab.FILAS) {
            passos.add(fila(fila));
        }

        // 7. Bindings
        for (Lab.BindingLab binding : Lab.BINDINGS) {
            passos.add(binding(binding));
        }

        // 8. Super stream (exchange + 3 streams), pelo protocolo stream
        if (gerenciamento.getOuNulo(GerenciamentoClient.exchange(Lab.EVENTOS_PARTICIONADOS)) != null) {
            passos.add(passo("Super stream " + Lab.EVENTOS_PARTICIONADOS + " (" + Lab.PARTICOES + " partições)", SituacaoPassoEnum.JA_EXISTIA));
        } else {
            streams.criarSuperStream(Lab.EVENTOS_PARTICIONADOS, Lab.PARTICOES);
            passos.add(passo("Super stream " + Lab.EVENTOS_PARTICIONADOS + " (" + Lab.PARTICOES + " partições)", SituacaoPassoEnum.CRIADO));
        }
        return new PreparacaoDto(passos);
    }

    /** Apaga filas, streams, exchanges e a policy do lab (prefixos lab. e teste.) no vhost lab. */
    public synchronized List<PassoPreparacaoDto> apagarTudo() {
        List<PassoPreparacaoDto> passos = new ArrayList<>();
        if (gerenciamento.getOuNulo("/api/vhosts/" + Lab.VHOST) == null) {
            return passos;
        }
        int filas = 0;
        for (JsonNode fila : gerenciamento.get("/api/queues/" + Lab.VHOST + "?columns=name")) {
            String nome = JsonUtils.texto(fila, "name");
            if (Lab.doLabOuTeste(nome)) {
                gerenciamento.apagar(GerenciamentoClient.fila(nome));
                filas++;
            }
        }
        int exchanges = 0;
        for (JsonNode exchange : gerenciamento.get("/api/exchanges/" + Lab.VHOST + "?columns=name")) {
            String nome = JsonUtils.texto(exchange, "name");
            if (Lab.doLabOuTeste(nome)) {
                gerenciamento.apagar(GerenciamentoClient.exchange(nome));
                exchanges++;
            }
        }
        gerenciamento.apagar("/api/policies/" + Lab.VHOST + "/" + Lab.POLICY_DLX);
        passos.add(passo("Apagadas " + filas + " filas/streams e " + exchanges + " exchanges do lab, e a policy " + Lab.POLICY_DLX,
                SituacaoPassoEnum.ATUALIZADO));
        return passos;
    }

    private PassoPreparacaoDto usuario(String nome, String senha, String papel) {
        String caminho = "/api/users/" + nome;
        if (gerenciamento.getOuNulo(caminho) != null) {
            return passo("Usuário " + nome + " (" + papel + ")", SituacaoPassoEnum.JA_EXISTIA);
        }
        gerenciamento.enviar("PUT", caminho, Map.of("password", senha, "tags", ""));
        return passo("Usuário " + nome + " (" + papel + ")", SituacaoPassoEnum.CRIADO);
    }

    private PassoPreparacaoDto permissoes(String usuario, String configure, String write, String read) {
        String caminho = "/api/permissions/" + Lab.VHOST + "/" + usuario;
        String descricao = "Permissões de " + usuario + " no vhost " + Lab.VHOST;
        JsonNode atual = gerenciamento.getOuNulo(caminho);
        if (atual != null && configure.equals(JsonUtils.texto(atual, "configure")) && write.equals(JsonUtils.texto(atual, "write"))
                && read.equals(JsonUtils.texto(atual, "read"))) {
            return passo(descricao, SituacaoPassoEnum.JA_EXISTIA);
        }
        gerenciamento.enviar("PUT", caminho, Map.of("configure", configure, "write", write, "read", read));
        return passo(descricao, atual == null ? SituacaoPassoEnum.CRIADO : SituacaoPassoEnum.ATUALIZADO);
    }

    private PassoPreparacaoDto policyDlx() {
        String caminho = "/api/policies/" + Lab.VHOST + "/" + Lab.POLICY_DLX;
        String descricao = "Policy " + Lab.POLICY_DLX + " (DLX para " + Lab.POLICY_DLX_PADRAO + ")";
        JsonNode atual = gerenciamento.getOuNulo(caminho);
        Map<String, Object> definicao = Lab.definicaoPolicyDlx();
        if (atual != null && Lab.POLICY_DLX_PADRAO.equals(JsonUtils.texto(atual, "pattern"))
                && definicao.equals(JsonUtils.paraMapa(atual.path("definition")))) {
            return passo(descricao, SituacaoPassoEnum.JA_EXISTIA);
        }
        gerenciamento.enviar("PUT", caminho, Lab.mapa("pattern", Lab.POLICY_DLX_PADRAO, "definition", definicao, "priority", 0,
                "apply-to", "queues"));
        return passo(descricao, atual == null ? SituacaoPassoEnum.CRIADO : SituacaoPassoEnum.ATUALIZADO);
    }

    private PassoPreparacaoDto exchange(Lab.ExchangeLab exchange) {
        String caminho = GerenciamentoClient.exchange(exchange.nome());
        String descricao = "Exchange " + exchange.nome() + " (" + exchange.tipo() + ")";
        if (gerenciamento.getOuNulo(caminho) != null) {
            return passo(descricao, SituacaoPassoEnum.JA_EXISTIA);
        }
        gerenciamento.enviar("PUT", caminho, Lab.mapa("type", exchange.tipo(), "durable", true, "auto_delete", false,
                "arguments", exchange.argumentos()));
        return passo(descricao, SituacaoPassoEnum.CRIADO);
    }

    private PassoPreparacaoDto fila(Lab.FilaLab fila) {
        String caminho = GerenciamentoClient.fila(fila.nome());
        String descricao = (fila.tipo().equals("stream") ? "Stream " : "Fila ") + fila.nome() + " (" + fila.tipo()
                + (fila.duravel() ? "" : ", transiente") + ")";
        if (gerenciamento.getOuNulo(caminho) != null) {
            return passo(descricao, SituacaoPassoEnum.JA_EXISTIA);
        }
        gerenciamento.enviar("PUT", caminho, Lab.mapa("durable", fila.duravel(), "auto_delete", false, "arguments", fila.argumentos()));
        return passo(descricao, SituacaoPassoEnum.CRIADO);
    }

    private PassoPreparacaoDto binding(Lab.BindingLab binding) {
        String caminho = "/api/bindings/" + Lab.VHOST + "/e/" + binding.exchange() + "/q/" + binding.fila();
        String descricao = "Binding " + binding.exchange() + " → " + binding.fila()
                + (binding.argumentos().isEmpty() ? (binding.routingKey().isEmpty() ? "" : " (" + binding.routingKey() + ")")
                : " (" + JsonUtils.MAPPER.writeValueAsString(binding.argumentos()) + ")");
        for (JsonNode existente : gerenciamento.get(caminho)) {
            if (Objects.equals(binding.routingKey(), JsonUtils.texto(existente, "routing_key"))
                    && binding.argumentos().equals(JsonUtils.paraMapa(existente.path("arguments")))) {
                return passo(descricao, SituacaoPassoEnum.JA_EXISTIA);
            }
        }
        gerenciamento.enviar("POST", caminho, Map.of("routing_key", binding.routingKey(), "arguments", binding.argumentos()));
        return passo(descricao, SituacaoPassoEnum.CRIADO);
    }

    private static PassoPreparacaoDto passo(String descricao, SituacaoPassoEnum situacao) {
        return new PassoPreparacaoDto(descricao, situacao.name());
    }
}
