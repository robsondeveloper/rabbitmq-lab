package br.gov.mt.pjc.rabbitmqlab.shared.http;

import lombok.Builder;
import lombok.Getter;
import lombok.Singular;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

/**
 * Uma requisição HTTP já montada (URL completa, cabeçalhos e corpo) mais o que o terminal precisa
 * mostrar: alvo, caminho exibido, identidade e a CLI equivalente.
 */
@Getter
@Builder
public class PedidoHttp {
    /** MASTER, FILER ou VOLUME. */
    private final String alvo;
    private final String metodo;
    /** URL completa usada pelo backend (rede interna). */
    private final String url;
    /** Caminho + query mostrado no terminal. */
    private final String caminho;
    /** Cabeçalhos enviados (o valor real). */
    @Singular("cabecalho")
    private final Map<String, String> cabecalhos;
    /** Corpo enviado. */
    private final byte[] corpo;
    private final String identidade;
    private final String cli;
    /** Status de erro esperados no fluxo normal (não aparecem como erro no terminal). */
    @Singular("aceitar")
    private final Set<Integer> statusAceitos;
    /** true = nenhum status vira erro no terminal (console livre). */
    private final boolean aceitarTodos;
    /** false = não registra no terminal (ex.: espera em laço, health check). */
    @Builder.Default
    private final boolean registrada = true;
    private final Duration timeout;
    /** Nome amigável do serviço, para a mensagem de indisponibilidade. */
    private final String servico;
}
