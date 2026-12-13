package br.gov.mt.pjc.rabbitmqlab.features.filas.services;

import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.DeclaracaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.DeclaracaoRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.ObtencaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.PurgaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.EstadoFilaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.RemocaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.enums.AcaoEntregaEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CanalInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.OperacoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MensagensUtils;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.GetResponse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Map;

/** Módulo 2: declarar, publicar pela default exchange, basic.get com ack/nack/reject, purgar e apagar. */
@ApplicationScoped
public class FilasService {

    @Inject
    ConexoesAmqp conexoes;

    @Inject
    OperacoesAmqp operacoes;

    @Inject
    GerenciamentoClient gerenciamento;

    public EstadoFilaDto estado(String fila) {
        return operacoes.estado(fila);
    }

    /**
     * queue.declare. A fila exclusiva é declarada numa conexão temporária, fechada no fim: depois o backend confere pela
     * API que ela sumiu junto com a conexão.
     */
    public DeclaracaoDto declarar(DeclaracaoRequestDto pedido) {
        if (!pedido.exclusiva()) {
            try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
                AMQP.Queue.DeclareOk ok = canal.declararFila(pedido.nome(), pedido.duravel(), false, pedido.autoDelete(), Map.of());
                return new DeclaracaoDto(ok.getQueue(), ok.getMessageCount(), ok.getConsumerCount(), true);
            }
        }
        Connection conexao = conexoes.conexaoTemporaria("rabbitmq-lab-backend (fila exclusiva " + pedido.nome() + ")", false);
        AMQP.Queue.DeclareOk ok;
        try {
            CanalInstrumentado canal = conexoes.canal(conexao, conexoes.identidadeApp());
            ok = canal.declararFila(pedido.nome(), pedido.duravel(), true, pedido.autoDelete(), Map.of());
        } finally {
            fechar(conexao);
        }
        // O broker apaga a fila exclusiva logo depois do connection.close, mas de forma assíncrona: confere por até 3 s
        boolean existe = true;
        for (int tentativa = 0; tentativa < 6 && existe; tentativa++) {
            if (tentativa > 0) {
                esperar(500);
            }
            existe = gerenciamento.getOuNulo(GerenciamentoClient.fila(pedido.nome())) != null;
        }
        return new DeclaracaoDto(ok.getQueue(), ok.getMessageCount(), ok.getConsumerCount(), existe);
    }

    public PublicacaoDto publicar(String fila, int quantidade, String prefixo) {
        return operacoes.publicarNaFila(fila, quantidade, prefixo == null || prefixo.isBlank() ? "mensagem" : prefixo);
    }

    /** basic.get (no_ack=false) seguido da ação escolhida. */
    public ObtencaoDto obter(String fila, AcaoEntregaEnum acao) {
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            GetResponse resposta = canal.obter(fila, false, acao.getModoCli());
            if (resposta == null) {
                return new ObtencaoDto(true, 0, acao.name(), null);
            }
            long tag = resposta.getEnvelope().getDeliveryTag();
            switch (acao) {
                case ACK -> canal.ack(tag, fila);
                case NACK_REQUEUE -> canal.nack(tag, true, fila);
                case REJECT -> canal.reject(tag, false, fila);
                case REJECT_REQUEUE -> canal.reject(tag, true, fila);
            }
            int restantes = resposta.getMessageCount() + (acao == AcaoEntregaEnum.NACK_REQUEUE || acao == AcaoEntregaEnum.REJECT_REQUEUE ? 1 : 0);
            return new ObtencaoDto(false, restantes, acao.name(), MensagensUtils.deGet(resposta));
        }
    }

    public PurgaDto purgar(String fila) {
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            return new PurgaDto(fila, canal.purgar(fila));
        }
    }

    public RemocaoDto apagar(String fila) {
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            if (canal.contarFila(fila) == null) {
                return new RemocaoDto(fila, false);
            }
            canal.apagarFila(fila);
            return new RemocaoDto(fila, true);
        }
    }

    private static void fechar(Connection conexao) {
        try {
            conexao.close(2000);
        } catch (Exception e) {
            // já fechada
        }
    }

    private static void esperar(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
