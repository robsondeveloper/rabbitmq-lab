package br.gov.mt.pjc.rabbitmqlab.features.fluxo.services;

import br.gov.mt.pjc.rabbitmqlab.features.fluxo.dtos.AlarmesDto;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ConsumoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CanalInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.OperacoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RabbitIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import com.rabbitmq.client.AMQP;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Módulo 9: prioridade de mensagens (clássica × quorum) e controle de fluxo (alarme de memória, connection.blocked). */
@ApplicationScoped
public class FluxoService {

    private static final int PRIORIDADE_VIP = 9;
    private static final Duration ESPERA_TESTE = Duration.ofSeconds(3);

    @Inject
    ConexoesAmqp conexoes;

    @Inject
    OperacoesAmqp operacoes;

    @Inject
    GerenciamentoClient gerenciamento;

    @Inject
    RegistroChamadas registro;

    /** Primeiro os normais (sem priority), depois os VIP (priority 9): a ordem de consumo mostra quem fura a fila. */
    public PublicacaoDto publicarPrioridade(String fila, int normais, int vip) {
        AMQP.BasicProperties normal = OperacoesAmqp.PERSISTENTE_TEXTO;
        AMQP.BasicProperties especial = new AMQP.BasicProperties.Builder().deliveryMode(2).contentType("text/plain")
                .priority(PRIORIDADE_VIP).build();
        return operacoes.publicar("", fila, false, normais + vip, i -> i < normais
                ? new OperacoesAmqp.Envio(String.format("normal-%02d", i + 1), normal)
                : new OperacoesAmqp.Envio("vip-" + (i - normais + 1), especial));
    }

    public ConsumoDto consumirPrioridade(String fila) {
        return operacoes.obterLote(fila, 50);
    }

    public AlarmesDto alarmes() {
        JsonNode nos = gerenciamento.get("/api/nodes?columns=name,mem_used,mem_limit,mem_alarm,disk_free_alarm");
        List<AlarmesDto.NoAlarmeDto> lista = new ArrayList<>();
        for (JsonNode no : nos) {
            lista.add(new AlarmesDto.NoAlarmeDto(JsonUtils.texto(no, "name"), JsonUtils.numero(no, "mem_used", 0),
                    JsonUtils.numero(no, "mem_limit", 0), JsonUtils.logico(no, "mem_alarm"), JsonUtils.logico(no, "disk_free_alarm")));
        }
        ConexoesAmqp.EventoBloqueio bloqueio = conexoes.bloqueioAtivo();
        return new AlarmesDto(lista, bloqueio != null, bloqueio == null ? null : bloqueio.motivo(),
                bloqueio == null ? null : bloqueio.hora().toString());
    }

    /** Uma publicação com confirmação (3 s) na conexão própria do módulo: com o alarme ligado, 503 com o connection.blocked. */
    public PublicacaoDto publicarTeste() {
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.FLUXO, conexoes.identidadeApp() + " (teste de fluxo)",
                RegistroChamadas.ativo() ? registro::registrar : null)) {
            canal.ligarConfirmacoes();
            canal.publicar("", Lab.TAREFAS_EMAILS, false, OperacoesAmqp.PERSISTENTE_TEXTO, "teste-de-fluxo");
            CanalInstrumentado.Confirmacao confirmacao = canal.esperarConfirmacoes(ESPERA_TESTE, CanalInstrumentado.caminho("", Lab.TAREFAS_EMAILS));
            if (confirmacao.tempoEsgotado()) {
                ConexoesAmqp.EventoBloqueio bloqueio = conexoes.bloqueioAtivo();
                throw new RabbitIndisponivelException(bloqueio != null ? "Sem confirmação em 3 s. " + ConexoesAmqp.explicarBloqueio(bloqueio)
                        : "Sem confirmação em 3 s: o broker não respondeu. Há alarme de recurso? (GET /v1/fluxo/alarmes)");
            }
            return new PublicacaoDto(Lab.VHOST + "//" + Lab.TAREFAS_EMAILS, 1, confirmacao.acks(), confirmacao.nacks(), 0);
        }
    }
}
