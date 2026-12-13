package br.gov.mt.pjc.rabbitmqlab.features.console.services;

import br.gov.mt.pjc.rabbitmqlab.features.console.dtos.ConsoleAmqpRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.console.dtos.ConsoleHttpRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.console.dtos.ConsoleRespostaDto;
import br.gov.mt.pjc.rabbitmqlab.features.console.enums.OperacaoAmqpEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.http.Requisicao;
import br.gov.mt.pjc.rabbitmqlab.shared.http.RespostaHttp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CanalInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.OperacoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RecusadoException;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MascaraUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MensagensUtils;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.GetResponse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** Módulo 11: chamadas livres à API de gerenciamento e publicar/obter por AMQP, com a lista de bloqueio. */
@ApplicationScoped
public class ConsoleService {

    private static final int LIMITE_RESPOSTA = 200_000;

    @Inject
    GerenciamentoClient gerenciamento;

    @Inject
    ConexoesAmqp conexoes;

    /** Erros do RabbitMQ (4xx/5xx) voltam como resposta, não como erro: o console mostra o que a API respondeu. */
    public ConsoleRespostaDto http(ConsoleHttpRequestDto pedido) {
        String caminho = pedido.caminho().trim();
        BloqueiosConsole.verificarHttp(pedido.metodo(), caminho);
        Requisicao requisicao = Requisicao.de(pedido.metodo(), caminho).aceitarTodos();
        if (pedido.corpo() != null && !pedido.corpo().isBlank()) {
            requisicao.texto(pedido.corpo(), GerenciamentoClient.JSON);
        }
        RespostaHttp resposta = gerenciamento.executar(requisicao);
        String texto = resposta.getJson() != null && !resposta.getJson().isMissingNode() && !resposta.getJson().isNull()
                ? JsonUtils.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(MascaraUtils.mascarar(resposta.getJson()))
                : resposta.getTexto();
        return new ConsoleRespostaDto(resposta.getStatus(), MascaraUtils.truncar(texto, LIMITE_RESPOSTA), resposta.cabecalho("content-type"));
    }

    /** Numa conexão temporária com o usuário escolhido: o reply code do AMQP é o status (403 para lab_leitor publicando). */
    public ConsoleRespostaDto amqp(ConsoleAmqpRequestDto pedido) {
        boolean leitor = Lab.LEITOR.equals(pedido.usuario());
        String exchange = pedido.exchange() == null ? "" : pedido.exchange().trim();
        String fila = pedido.fila() == null ? "" : pedido.fila().trim();
        BloqueiosConsole.verificarAmqp(exchange, fila);
        if (pedido.operacao() == OperacaoAmqpEnum.OBTER && fila.isEmpty()) {
            throw new IllegalArgumentException("Informe a fila para OBTER");
        }
        Connection conexao = conexoes.conexaoTemporaria("rabbitmq-lab-backend (console, " + pedido.usuario() + ")", leitor);
        try {
            CanalInstrumentado canal = conexoes.canal(conexao, "usuário " + pedido.usuario());
            if (pedido.operacao() == OperacaoAmqpEnum.PUBLICAR) {
                String routingKey = pedido.routingKey() == null ? "" : pedido.routingKey();
                canal.ligarConfirmacoes();
                canal.publicar(exchange, routingKey, true, OperacoesAmqp.PERSISTENTE_TEXTO, pedido.corpo() == null ? "" : pedido.corpo());
                CanalInstrumentado.Confirmacao confirmacao = canal.esperarConfirmacoes(OperacoesAmqp.ESPERA_CONFIRMACAO,
                        CanalInstrumentado.caminho(exchange, routingKey));
                String resultado = confirmacao.retornos().isEmpty()
                        ? (confirmacao.acks() > 0 ? "Publicada e confirmada pelo broker (basic.ack)" : "Sem confirmação do broker")
                        : "Devolvida: " + confirmacao.retornos().getFirst().codigo() + " " + confirmacao.retornos().getFirst().texto()
                        + " (nenhuma fila ligada a essa routing key)";
                return new ConsoleRespostaDto(confirmacao.retornos().isEmpty() ? 200 : confirmacao.retornos().getFirst().codigo(), resultado, "amqp");
            }
            GetResponse resposta = canal.obter(fila, false, "ack_requeue_false");
            if (resposta == null) {
                return new ConsoleRespostaDto(200, "basic.get-empty: a fila " + fila + " está vazia", "amqp");
            }
            canal.ack(resposta.getEnvelope().getDeliveryTag(), fila);
            return new ConsoleRespostaDto(200, JsonUtils.MAPPER.writerWithDefaultPrettyPrinter()
                    .writeValueAsString(MensagensUtils.deGet(resposta)), "application/json");
        } catch (RecusadoException e) {
            return new ConsoleRespostaDto(e.getCodigo(), e.getMessage(), "amqp");
        } finally {
            try {
                conexao.close(2000);
            } catch (Exception e) {
                // já fechada
            }
        }
    }
}
