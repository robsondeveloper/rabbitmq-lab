package br.gov.mt.pjc.rabbitmqlab.core.exceptions;

import br.gov.mt.pjc.rabbitmqlab.features.console.services.ConsoleBloqueadoException;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.http.DependenciaIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.http.LabIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CodigosAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RabbitIndisponivelException;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RecusadoException;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.TempoEsgotadoException;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import java.util.List;

/**
 * Converte exceções num corpo JSON simples: {@code {"status", "mensagem", "chamadas"}}. As chamadas feitas até o
 * erro vão junto, para o terminal mostrar exatamente qual método o RabbitMQ recusou.
 *
 * <p>Tradução dos códigos AMQP: 403 ACCESS_REFUSED → 403; 404 NOT_FOUND → 404; 405 RESOURCE_LOCKED e
 * 406 PRECONDITION_FAILED (redeclarar com argumentos diferentes) → 409; sem resposta → 503/504.
 *
 * <p>Erros de Bean Validation continuam com o formato padrão do Quarkus (status 400 + violations).
 */
public class ManipuladorExcecoes {

    private static final Logger LOG = Logger.getLogger(ManipuladorExcecoes.class);

    @Inject
    RegistroChamadas registro;

    @ServerExceptionMapper
    public Response mapear(WebApplicationException excecao) {
        int status = excecao.getResponse().getStatus();
        String mensagem = excecao.getMessage();
        for (Throwable causa = excecao.getCause(); causa != null; causa = causa.getCause()) {
            if (causa instanceof tools.jackson.core.JacksonException jackson) {
                return responder(400, "JSON inválido no corpo da requisição: " + jackson.getOriginalMessage());
            }
        }
        if (mensagem == null || mensagem.startsWith("HTTP " + status)) {
            mensagem = switch (status) {
                case 404 -> "Endpoint não encontrado: confira o caminho em docs/API.md ou no Swagger (/q/swagger-ui).";
                case 405 -> "Método HTTP não permitido neste endpoint: confira docs/API.md.";
                case 406 -> "Formato de resposta não suportado: este endpoint responde JSON.";
                case 415 -> "Envie o corpo como JSON (Content-Type: application/json).";
                default -> "Requisição inválida (HTTP " + status + ").";
            };
        }
        return responder(status, mensagem);
    }

    /** O RabbitMQ recusou um método AMQP/stream ou a API de gerenciamento respondeu com erro. */
    @ServerExceptionMapper
    public Response mapear(RecusadoException excecao) {
        int codigo = excecao.getCodigo();
        String mensagem = excecao.getMessage() + dica(excecao);
        return switch (codigo) {
            case 400, 422 -> responder(400, mensagem);
            case 401 -> responder(401, mensagem);
            case CodigosAmqp.ACCESS_REFUSED -> responder(403, mensagem);
            case CodigosAmqp.NOT_FOUND -> responder(404, mensagem);
            case CodigosAmqp.RESOURCE_LOCKED, CodigosAmqp.PRECONDITION_FAILED, 409 -> responder(409, mensagem);
            case 503 -> responder(503, mensagem);
            default -> {
                LOG.errorf("%s respondeu %d em %s %s: %s", excecao.getOrigem(), codigo, excecao.getMetodo(), excecao.getCaminho(), excecao.getMessage());
                yield responder(502, mensagem);
            }
        };
    }

    @ServerExceptionMapper
    public Response mapear(RabbitIndisponivelException excecao) {
        LOG.warn(excecao.getMessage());
        return responder(503, excecao.getMessage());
    }

    @ServerExceptionMapper
    public Response mapear(TempoEsgotadoException excecao) {
        return responder(504, excecao.getMessage());
    }

    @ServerExceptionMapper
    public Response mapear(DependenciaIndisponivelException excecao) {
        LOG.warn(excecao.getMessage());
        return responder(excecao.isTimeout() ? 504 : 503, excecao.getMessage());
    }

    @ServerExceptionMapper
    public Response mapear(LabIndisponivelException excecao) {
        return responder(503, excecao.getMessage());
    }

    @ServerExceptionMapper
    public Response mapear(ConsoleBloqueadoException excecao) {
        return responder(403, excecao.getMessage());
    }

    @ServerExceptionMapper
    public Response mapear(tools.jackson.core.JacksonException excecao) {
        return responder(400, "JSON inválido no corpo da requisição: " + excecao.getOriginalMessage());
    }

    @ServerExceptionMapper
    public Response mapear(IllegalArgumentException excecao) {
        return responder(400, excecao.getMessage());
    }

    private static String dica(RecusadoException excecao) {
        if (!"AMQP".equals(excecao.getOrigem())) {
            return "";
        }
        return switch (excecao.getCodigo()) {
            case CodigosAmqp.PRECONDITION_FAILED -> " Dica: a fila/exchange já existe com outros argumentos ou tipo; um declare só é idempotente "
                    + "com exatamente os mesmos parâmetros (apague e recrie, ou use os mesmos argumentos).";
            case CodigosAmqp.NOT_FOUND -> " Dica: a fila ou exchange não existe no vhost lab; use Preparar dados na tela Início.";
            case CodigosAmqp.ACCESS_REFUSED -> " Dica: as permissões do usuário no vhost lab não incluem este recurso/operação (configure/write/read).";
            case CodigosAmqp.RESOURCE_LOCKED -> " Dica: a fila é exclusiva de outra conexão.";
            default -> "";
        };
    }

    private Response responder(int status, String mensagem) {
        return Response.status(status)
                .type(MediaType.APPLICATION_JSON)
                .entity(new ErroDto(status, mensagem, chamadas()))
                .build();
    }

    private List<ChamadaDto> chamadas() {
        return RegistroChamadas.ativo() ? registro.chamadas() : List.of();
    }
}
