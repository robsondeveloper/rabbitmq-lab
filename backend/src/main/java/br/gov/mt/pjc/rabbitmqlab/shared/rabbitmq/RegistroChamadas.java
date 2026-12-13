package br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import io.quarkus.arc.Arc;
import jakarta.enterprise.context.RequestScoped;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Guarda, durante uma requisição HTTP, as chamadas feitas ao RabbitMQ (AMQP, stream, API de gerenciamento, Prometheus).
 *
 * <p>É o coração didático do laboratório: os clientes instrumentados registram cada operação aqui e o envelope
 * {@link ResultadoDto} devolve a lista ao frontend. Fora de uma requisição (a preparação na subida, os consumidores
 * simulados) nada é registrado aqui.
 *
 * <p>Em laços (publicar 20 mensagens), só as {@value #LIMITE_REPETIDAS} primeiras chamadas iguais (mesmo alvo, método e
 * caminho) entram na lista; as demais viram uma linha-resumo logo depois da última mostrada. Chamadas com erro sempre entram.
 */
@RequestScoped
public class RegistroChamadas {

    public static final int LIMITE_REPETIDAS = 8;

    private final List<ChamadaDto> chamadas = new ArrayList<>();
    private final Map<String, Integer> contagem = new HashMap<>();
    private final Map<String, Omitidas> omitidas = new LinkedHashMap<>();
    private long inicioNanos = System.nanoTime();

    /** true quando há uma requisição HTTP em andamento (o registro existe). */
    public static boolean ativo() {
        return Arc.container() != null && Arc.container().requestContext().isActive();
    }

    /** Reinicia o cronômetro; chamado por um filtro no início de cada requisição. */
    public void iniciar() {
        inicioNanos = System.nanoTime();
    }

    public synchronized void registrar(ChamadaDto chamada) {
        String chave = chamada.getAlvo() + "|" + chamada.getMetodo() + "|" + chamada.getCaminho();
        int vezes = contagem.merge(chave, 1, Integer::sum);
        if (vezes > LIMITE_REPETIDAS && chamada.getErro() == null) {
            omitidas.computeIfAbsent(chave, c -> new Omitidas(chamada, chamadas.size())).somar(chamada);
            return;
        }
        chamadas.add(chamada);
    }

    /** As chamadas na ordem, mais uma linha-resumo para cada grupo de chamadas repetidas omitidas. */
    public synchronized List<ChamadaDto> chamadas() {
        List<ChamadaDto> lista = new ArrayList<>(chamadas);
        List<Omitidas> grupos = new ArrayList<>(omitidas.values());
        // de trás para a frente, para as posições guardadas continuarem válidas
        for (int i = grupos.size() - 1; i >= 0; i--) {
            lista.add(grupos.get(i).posicao, grupos.get(i).resumo());
        }
        return List.copyOf(lista);
    }

    public <T> ResultadoDto<T> resultado(T dados) {
        return new ResultadoDto<>(dados, chamadas(), duracaoMs(inicioNanos));
    }

    /** Milissegundos desde {@code inicio}, com uma casa decimal. */
    public static double duracaoMs(long inicioNanos) {
        return Math.round((System.nanoTime() - inicioNanos) / 100_000.0) / 10.0;
    }

    /** Chamadas iguais que não entraram na lista. */
    private static final class Omitidas {
        private final ChamadaDto exemplo;
        /** Posição na lista em que a primeira omitida teria entrado. */
        private final int posicao;
        private int quantidade;
        private double duracaoMs;

        Omitidas(ChamadaDto exemplo, int posicao) {
            this.exemplo = exemplo;
            this.posicao = posicao;
        }

        void somar(ChamadaDto chamada) {
            quantidade++;
            duracaoMs += chamada.getDuracaoMs();
        }

        ChamadaDto resumo() {
            return new ChamadaDto(exemplo.getAlvo(), null, exemplo.getMetodo(), exemplo.getCaminho(), exemplo.getStatus(),
                    Math.round(duracaoMs * 10) / 10.0, exemplo.getIdentidade(), List.of(), null,
                    "… mais " + quantidade + " chamadas " + exemplo.getMetodo() + " iguais (omitidas do terminal; duração somada)",
                    null);
        }
    }
}
