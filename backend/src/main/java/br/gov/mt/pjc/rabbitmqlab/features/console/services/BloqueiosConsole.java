package br.gov.mt.pjc.rabbitmqlab.features.console.services;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Regras puras da lista de bloqueio do console (docs/API.md): o que derrubaria o laboratório ou tiraria o acesso do
 * backend. Cada bloqueio explica o motivo e a alternativa.
 */
public final class BloqueiosConsole {

    private static final Set<String> USUARIOS_DO_LAB = Set.of(Lab.ADMIN, Lab.APP, Lab.LEITOR);
    private static final String CLI = "docker exec -it " + Lab.CONTAINER_NO1 + " rabbitmqctl";

    private BloqueiosConsole() {
    }

    /** Lança {@link ConsoleBloqueadoException} se a chamada HTTP à API de gerenciamento estiver bloqueada. */
    public static void verificarHttp(String metodo, String caminho) {
        String rota = caminho.split("\\?", 2)[0];
        String decodificada = decodificar(rota).toLowerCase(Locale.ROOT);
        if (!rota.startsWith("/api/")) {
            throw new ConsoleBloqueadoException("O console só chama a API de gerenciamento: o caminho precisa começar com /api/ "
                    + "(ex.: /api/overview, /api/queues/lab).");
        }
        if (decodificada.contains("..")) {
            throw new ConsoleBloqueadoException("Caminhos com \"..\" estão bloqueados.");
        }
        String[] partes = rota.substring(1).split("/");
        String recurso = partes.length > 1 ? partes[1] : "";
        String segundo = partes.length > 2 ? decodificar(partes[2]) : null;
        String terceiro = partes.length > 3 ? decodificar(partes[3]) : null;

        switch (recurso) {
            case "vhosts" -> {
                if ("DELETE".equals(metodo) && "/".equals(segundo)) {
                    throw new ConsoleBloqueadoException("Apagar o vhost padrão \"/\" está bloqueado: é onde o lab_admin e a interface web "
                            + "começam. Alternativa: experimente em um vhost seu (PUT /api/vhosts/teste e DELETE /api/vhosts/teste).");
                }
            }
            case "users" -> {
                if ("POST".equals(metodo) && "bulk-delete".equals(segundo)) {
                    throw new ConsoleBloqueadoException("A exclusão em lote de usuários está bloqueada: poderia apagar os usuários do lab. "
                            + "Alternativa: crie um usuário de teste (PUT /api/users/teste_aluno) e apague só ele.");
                }
                if (segundo != null && terceiro == null && "DELETE".equals(metodo) && USUARIOS_DO_LAB.contains(segundo)) {
                    throw new ConsoleBloqueadoException("Excluir " + segundo + " está bloqueado: o backend e as telas dependem dele. "
                            + "Alternativa: crie um usuário de teste (PUT /api/users/teste_aluno) e apague só ele.");
                }
                if (Lab.ADMIN.equals(segundo) && terceiro == null && "PUT".equals(metodo)) {
                    throw new ConsoleBloqueadoException("Alterar o lab_admin (senha ou tags) está bloqueado: o backend perderia o acesso "
                            + "à API de gerenciamento. Alternativa: altere um usuário de teste; para ver as tags: GET /api/users/lab_admin.");
                }
            }
            case "permissions", "topic-permissions" -> {
                boolean escrita = "PUT".equals(metodo) || "DELETE".equals(metodo);
                if (escrita && Lab.ADMIN.equals(terceiro)) {
                    throw new ConsoleBloqueadoException("Mudar as permissões do lab_admin está bloqueado: o backend prepara o lab com ele. "
                            + "Alternativa: experimente com o lab_leitor (PUT /api/permissions/lab/lab_leitor) e rode Preparar dados depois.");
                }
            }
            case "policies", "operator-policies" -> {
                boolean escrita = "PUT".equals(metodo) || "DELETE".equals(metodo);
                if (escrita && segundo != null && !Lab.VHOST.equals(segundo)) {
                    throw new ConsoleBloqueadoException(metodo + " em /api/" + recurso + " fora do vhost lab está bloqueado: uma policy "
                            + "vale para todas as filas que casam com o padrão. Alternativa: crie a policy no vhost lab "
                            + "(PUT /api/" + recurso + "/lab/minha-policy).");
                }
            }
            case "nodes" -> {
                if ("DELETE".equals(metodo)) {
                    throw new ConsoleBloqueadoException("Remover um nó do cluster está bloqueado. Para ver a quorum queue perder réplicas, "
                            + "pare o container: docker compose stop rabbitmq-3 (e docker compose start rabbitmq-3 depois).");
                }
            }
            case "definitions" -> {
                if ("POST".equals(metodo)) {
                    throw new ConsoleBloqueadoException("Importar definições está bloqueado: substituiria usuários, permissões e filas do lab "
                            + "de uma vez. Alternativa: exporte para ver o formato (GET /api/definitions/lab).");
                }
            }
            default -> {
                // demais recursos liberados
            }
        }
    }

    /** Operação AMQP do console: só exchanges "", lab.* e teste.*; só filas lab.* e teste.*. */
    public static void verificarAmqp(String exchange, String fila) {
        if (exchange != null && !exchange.isEmpty() && !Lab.doLabOuTeste(exchange)) {
            throw new ConsoleBloqueadoException("O console só publica na default exchange (\"\") e em exchanges lab.* ou teste.*. "
                    + "Alternativa: " + CLI.replace("rabbitmqctl", "rabbitmqadmin") + " (rabbitmqadmin publish message ...).");
        }
        if (fila != null && !fila.isEmpty() && !Lab.doLabOuTeste(fila)) {
            throw new ConsoleBloqueadoException("O console só lê de filas lab.* ou teste.*.");
        }
    }

    private static String decodificar(String texto) {
        try {
            return URLDecoder.decode(texto.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return texto;
        }
    }
}
