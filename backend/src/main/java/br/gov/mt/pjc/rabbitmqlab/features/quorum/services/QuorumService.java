package br.gov.mt.pjc.rabbitmqlab.features.quorum.services;

import br.gov.mt.pjc.rabbitmqlab.features.quorum.dtos.EstadoQuorumDto;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ConsumoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.http.LabIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.OperacoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/** Módulo 6: quorum queue replicada nos 3 nós (Raft): líder, réplicas, eleição e perda de quórum. */
@ApplicationScoped
public class QuorumService {

    @Inject
    GerenciamentoClient gerenciamento;

    @Inject
    OperacoesAmqp operacoes;

    public EstadoQuorumDto estado() {
        JsonNode fila = gerenciamento.getOuNulo(GerenciamentoClient.fila(Lab.PEDIDOS_QUORUM));
        if (fila == null) {
            throw new LabIndisponivelException("A fila " + Lab.PEDIDOS_QUORUM + " não existe. Use Preparar dados na tela Início.");
        }
        JsonNode nos = gerenciamento.get("/api/nodes?columns=name,running");
        String lider = JsonUtils.texto(fila, "leader");
        List<String> online = JsonUtils.textos(fila.path("online"));
        List<EstadoQuorumDto.MembroDto> membros = new ArrayList<>();
        for (String membro : JsonUtils.textos(fila.path("members"))) {
            membros.add(new EstadoQuorumDto.MembroDto(membro, online.contains(membro), membro.equals(lider)));
        }
        List<EstadoQuorumDto.NoQuorumDto> listaNos = new ArrayList<>();
        nos.forEach(no -> listaNos.add(new EstadoQuorumDto.NoQuorumDto(JsonUtils.texto(no, "name"), JsonUtils.logico(no, "running"))));
        boolean temQuorum = online.size() * 2 > membros.size();
        return new EstadoQuorumDto(Lab.PEDIDOS_QUORUM, temQuorum ? lider : null, JsonUtils.numero(fila, "messages", 0), temQuorum,
                JsonUtils.texto(fila, "state"), membros, listaNos);
    }

    /** Publicação persistente com confirmação: sem maioria das réplicas, o broker não confirma (503 em 5 s). */
    public PublicacaoDto publicar(int quantidade) {
        String base = "pedido-" + (System.currentTimeMillis() / 1000 % 10000) + "-";
        return operacoes.publicar("", Lab.PEDIDOS_QUORUM, false, quantidade,
                i -> new OperacoesAmqp.Envio(base + String.format("%03d", i + 1), OperacoesAmqp.PERSISTENTE_TEXTO));
    }

    public ConsumoDto consumir(int quantidade) {
        return operacoes.obterLote(Lab.PEDIDOS_QUORUM, quantidade);
    }
}
