package br.gov.mt.pjc.rabbitmqlab.shared.util;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Leitura tolerante das respostas da API de gerenciamento do RabbitMQ (campos ausentes ou nulos viram
 * {@code null}/padrão, sem exceções) e montagem de corpos JSON.
 */
public final class JsonUtils {

    public static final JsonMapper MAPPER = JsonMapper.builder().build();

    private JsonUtils() {
    }

    /** JSON a partir de texto (um text block com a consulta). */
    public static JsonNode de(String json) {
        return MAPPER.readTree(json);
    }

    public static ObjectNode objeto() {
        return MAPPER.createObjectNode();
    }

    public static ArrayNode lista() {
        return MAPPER.createArrayNode();
    }

    /** Converte um JsonNode num objeto Java simples (Map, List, String, Number, Boolean). */
    public static Object paraJava(JsonNode no) {
        if (no == null || no.isMissingNode() || no.isNull()) {
            return null;
        }
        return MAPPER.convertValue(no, Object.class);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> paraMapa(JsonNode no) {
        Object valor = paraJava(no);
        return valor instanceof Map<?, ?> mapa ? (Map<String, Object>) mapa : Map.of();
    }

    public static String texto(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        if (valor.isMissingNode() || valor.isNull() || valor.isContainer()) {
            return null;
        }
        return valor.asString();
    }

    public static long numero(JsonNode no, String campo, long padrao) {
        JsonNode valor = no.path(campo);
        if (valor.isNumber()) {
            return valor.asLong();
        }
        if (valor.isString()) {
            try {
                return Long.parseLong(valor.asString().trim());
            } catch (NumberFormatException e) {
                return padrao;
            }
        }
        return padrao;
    }

    public static Long numeroOuNulo(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        if (valor.isNumber()) {
            return valor.asLong();
        }
        if (valor.isString()) {
            try {
                return Long.parseLong(valor.asString().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    public static double decimal(JsonNode no, String campo, double padrao) {
        JsonNode valor = no.path(campo);
        if (valor.isNumber()) {
            return valor.asDouble();
        }
        if (valor.isString()) {
            try {
                return Double.parseDouble(valor.asString().trim());
            } catch (NumberFormatException e) {
                return padrao;
            }
        }
        return padrao;
    }

    public static boolean logico(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        return (valor.isBoolean() && valor.asBoolean()) || (valor.isString() && "true".equalsIgnoreCase(valor.asString()));
    }

    /** Lista de textos a partir de um array JSON. */
    public static List<String> textos(JsonNode no) {
        List<String> lista = new ArrayList<>();
        if (no != null && no.isArray()) {
            for (JsonNode item : no.values()) {
                if (!item.isNull() && !item.isContainer()) {
                    lista.add(item.asString());
                }
            }
        }
        return lista;
    }

    /** Arredonda para {@code casas} casas decimais. */
    public static double arredondar(double valor, int casas) {
        double fator = Math.pow(10, casas);
        return Math.round(valor * fator) / fator;
    }
}
