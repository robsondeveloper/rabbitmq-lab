package br.gov.mt.pjc.rabbitmqlab.shared.http;

import lombok.AllArgsConstructor;
import lombok.Getter;
import tools.jackson.databind.JsonNode;

import java.util.Locale;
import java.util.Map;

/** Resposta crua: status, bytes, texto (UTF-8), JSON (MissingNode quando não é JSON) e os cabeçalhos. */
@Getter
@AllArgsConstructor
public class RespostaHttp {
    private final int status;
    private final byte[] bytes;
    private final String texto;
    private final JsonNode json;
    private final Map<String, String> cabecalhos;
    private final double duracaoMs;

    public boolean sucesso() {
        return status >= 200 && status < 300;
    }

    public String cabecalho(String nome) {
        return cabecalhos.get(nome.toLowerCase(Locale.ROOT));
    }
}
