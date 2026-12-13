package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.ShutdownSignalException;

import java.util.concurrent.TimeoutException;

/** Reply codes do AMQP 0-9-1 e a leitura do motivo de fechamento de um canal ou de uma conexão. */
public final class CodigosAmqp {

    public static final int OK = 200;
    public static final int NO_ROUTE = 312;
    public static final int ACCESS_REFUSED = 403;
    public static final int NOT_FOUND = 404;
    public static final int RESOURCE_LOCKED = 405;
    public static final int PRECONDITION_FAILED = 406;
    public static final int NOT_ALLOWED = 530;

    private CodigosAmqp() {
    }

    public static String nome(int codigo) {
        return switch (codigo) {
            case 200 -> "REPLY_SUCCESS";
            case 311 -> "CONTENT_TOO_LARGE";
            case 312 -> "NO_ROUTE";
            case 313 -> "NO_CONSUMERS";
            case 320 -> "CONNECTION_FORCED";
            case 402 -> "INVALID_PATH";
            case 403 -> "ACCESS_REFUSED";
            case 404 -> "NOT_FOUND";
            case 405 -> "RESOURCE_LOCKED";
            case 406 -> "PRECONDITION_FAILED";
            case 501 -> "FRAME_ERROR";
            case 502 -> "SYNTAX_ERROR";
            case 503 -> "COMMAND_INVALID";
            case 504 -> "CHANNEL_ERROR";
            case 505 -> "UNEXPECTED_FRAME";
            case 506 -> "RESOURCE_ERROR";
            case 530 -> "NOT_ALLOWED";
            case 540 -> "NOT_IMPLEMENTED";
            case 541 -> "INTERNAL_ERROR";
            default -> "CODIGO_" + codigo;
        };
    }

    /** Motivo do fechamento: código e texto do broker, ou null se a falha não foi um fechamento pelo broker. */
    public record Fechamento(int codigo, String texto, boolean daConexao) {
    }

    /** Procura, na cadeia de causas, um fechamento de canal/conexão enviado pelo broker. */
    public static Fechamento fechamento(Throwable erro) {
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof ShutdownSignalException sinal) {
                Object motivo = sinal.getReason();
                if (motivo instanceof AMQP.Channel.Close fechamento) {
                    return new Fechamento(fechamento.getReplyCode(), fechamento.getReplyText(), false);
                }
                if (motivo instanceof AMQP.Connection.Close fechamento) {
                    return new Fechamento(fechamento.getReplyCode(), fechamento.getReplyText(), true);
                }
                return new Fechamento(320, sinal.getMessage(), sinal.isHardError());
            }
        }
        return null;
    }

    /** true se a falha foi um timeout do cliente (o broker não respondeu ao método a tempo). */
    public static boolean timeout(Throwable erro) {
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }
}
