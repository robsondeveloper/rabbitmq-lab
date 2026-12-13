package br.gov.mt.pjc.rabbitmqlab.shared.http;

import lombok.Getter;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Uma requisição HTTP ao RabbitMQ (API de gerenciamento ou Prometheus), montada pelos services de forma fluente:
 * {@code Requisicao.get("/api/overview")}. O cliente completa a URL, a identidade e a CLI equivalente.
 */
@Getter
public class Requisicao {

    private final String metodo;
    private final String caminho;
    private byte[] corpo;
    private String tipoConteudo;
    private final Set<Integer> aceitos = new LinkedHashSet<>();
    private final Map<String, String> cabecalhos = new LinkedHashMap<>();
    private boolean silenciosa;
    private boolean aceitarTodos;
    private String cli;
    private Duration timeout;

    private Requisicao(String metodo, String caminho) {
        this.metodo = metodo;
        this.caminho = caminho;
    }

    public static Requisicao de(String metodo, String caminho) {
        return new Requisicao(metodo, caminho);
    }

    public static Requisicao get(String caminho) {
        return new Requisicao("GET", caminho);
    }

    public static Requisicao post(String caminho) {
        return new Requisicao("POST", caminho);
    }

    public static Requisicao delete(String caminho) {
        return new Requisicao("DELETE", caminho);
    }

    /** Corpo de texto (UTF-8). */
    public Requisicao texto(String texto, String tipo) {
        this.corpo = texto == null ? null : texto.getBytes(StandardCharsets.UTF_8);
        this.tipoConteudo = tipo;
        return this;
    }

    /** Corpo binário. */
    public Requisicao bytes(byte[] bytes, String tipo) {
        this.corpo = bytes;
        this.tipoConteudo = tipo;
        return this;
    }

    /** Nenhum status vira erro (console livre). */
    public Requisicao aceitarTodos() {
        this.aceitarTodos = true;
        return this;
    }

    /** Status de erro esperados no fluxo normal: não viram exceção nem aparecem como erro no terminal. */
    public Requisicao aceitar(int... status) {
        for (int s : status) {
            aceitos.add(s);
        }
        return this;
    }

    public Requisicao cabecalho(String nome, String valor) {
        cabecalhos.put(nome, valor);
        return this;
    }

    /** Não registra no terminal (badge de saúde, espera em laço). */
    public Requisicao silenciosa() {
        this.silenciosa = true;
        return this;
    }

    public Requisicao silenciosa(boolean silenciosa) {
        this.silenciosa = silenciosa;
        return this;
    }

    public Requisicao cli(String cli) {
        this.cli = cli;
        return this;
    }

    public Requisicao timeout(Duration timeout) {
        this.timeout = timeout;
        return this;
    }
}
