package br.gov.mt.pjc.rabbitmqlab.shared.util;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Prepara o que vai para o terminal: mascara credenciais e trunca textos longos.
 *
 * <ul>
 *   <li>{@code Authorization: Basic ...} da API de gerenciamento;</li>
 *   <li>senhas dos usuários nos corpos JSON ({@code password}, {@code password_hash}) e o cookie Erlang.</li>
 * </ul>
 *
 * <p>Regra do mascaramento: os 4 primeiros caracteres + {@code ••••}; valores com menos de 8 caracteres viram só
 * {@code ••••}. Corpo e resposta são truncados em {@value #LIMITE_TEXTO} caracteres.
 */
public final class MascaraUtils {

    public static final int LIMITE_TEXTO = 4000;
    private static final int VISIVEIS = 4;
    private static final String PONTOS = "••••";

    /** Nomes de campos JSON cujo valor é sempre escondido. */
    private static final Set<String> CAMPOS_SENSIVEIS = Set.of(
            "password", "password_hash", "senha", "secret", "segredo", "token", "authorization", "cookie", "erlang_cookie");

    /** Cabeçalhos cujo valor é sempre escondido. */
    private static final Set<String> CABECALHOS_SENSIVEIS = Set.of("cookie", "set-cookie");

    private MascaraUtils() {
    }

    /** "lab_admin_senha" → "lab_••••"; valores curtos (menos de 8 caracteres) → "••••". */
    public static String mascarar(String valor) {
        if (valor == null || valor.isEmpty()) {
            return valor;
        }
        if (valor.length() < VISIVEIS * 2) {
            return PONTOS;
        }
        return valor.substring(0, VISIVEIS) + PONTOS;
    }

    public static boolean sensivel(String chave) {
        return chave != null && CAMPOS_SENSIVEIS.contains(chave.toLowerCase(Locale.ROOT));
    }

    /** "Basic bGFiX2FkbWluOmxhYl9hZG1pbl9zZW5oYQ==" → "Basic bGFi••••". */
    public static String mascararAuthorization(String valor) {
        if (valor == null) {
            return null;
        }
        int espaco = valor.indexOf(' ');
        return espaco > 0 ? valor.substring(0, espaco + 1) + mascarar(valor.substring(espaco + 1)) : mascarar(valor);
    }

    /** Cabeçalho para exibição: Authorization e cookies mascarados. */
    public static String mascararCabecalho(String nome, String valor) {
        String minusculo = nome.toLowerCase(Locale.ROOT);
        if (minusculo.equals("authorization")) {
            return mascararAuthorization(valor);
        }
        if (CABECALHOS_SENSIVEIS.contains(minusculo)) {
            return mascarar(valor);
        }
        return valor;
    }

    /** Cópia do JSON com campos sensíveis mascarados (o original não é alterado). */
    public static JsonNode mascarar(JsonNode no) {
        if (no == null || no.isMissingNode()) {
            return no;
        }
        JsonNode copia = no.deepCopy();
        mascararNo(copia);
        return copia;
    }

    private static void mascararNo(JsonNode no) {
        if (no instanceof ObjectNode objeto) {
            List<String> nomes = new ArrayList<>(objeto.propertyNames());
            for (String nome : nomes) {
                JsonNode valor = objeto.get(nome);
                if (sensivel(nome) && valor.isString()) {
                    objeto.put(nome, mascarar(valor.asString()));
                } else if (sensivel(nome) && !valor.isNull() && !valor.isContainer()) {
                    objeto.put(nome, PONTOS);
                } else {
                    mascararNo(valor);
                }
            }
        } else if (no instanceof ArrayNode lista) {
            for (JsonNode item : lista.values()) {
                mascararNo(item);
            }
        }
    }

    /** true para conteúdo que vale mostrar como texto (texto, JSON, XML, CSV, métricas). */
    public static boolean textual(String tipoConteudo) {
        if (tipoConteudo == null) {
            return false;
        }
        String tipo = tipoConteudo.toLowerCase(Locale.ROOT);
        return tipo.startsWith("text/") || tipo.contains("json") || tipo.contains("xml") || tipo.contains("csv")
                || tipo.contains("x-www-form-urlencoded") || tipo.contains("javascript") || tipo.contains("openmetrics");
    }

    /** "(binário: 1234 bytes, application/octet-stream)". */
    public static String resumoBinario(long bytes, String tipoConteudo) {
        return "(binário: " + bytes + " bytes" + (tipoConteudo == null || tipoConteudo.isBlank() ? "" : ", " + tipoConteudo) + ")";
    }

    /** Trunca em {@value #LIMITE_TEXTO} caracteres, com o sufixo "… (+N caracteres)". */
    public static String truncar(String texto) {
        return truncar(texto, LIMITE_TEXTO);
    }

    public static String truncar(String texto, int limite) {
        if (texto == null || texto.length() <= limite) {
            return texto;
        }
        return texto.substring(0, limite) + "… (+" + (texto.length() - limite) + " caracteres)";
    }
}
