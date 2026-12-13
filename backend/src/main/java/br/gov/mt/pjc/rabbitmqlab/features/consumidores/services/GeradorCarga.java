package br.gov.mt.pjc.rabbitmqlab.features.consumidores.services;

import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.CargaDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.enums.TipoEventoEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CanalInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.OperacoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Publica {@code porSegundo} mensagens por segundo numa fila (pela default exchange), numa thread virtual, até ser
 * desligado ou a sessão terminar. Um evento CARGA por segundo; as publicações não vão para o terminal uma a uma.
 */
public class GeradorCarga {

    private final String fila;
    private final int porSegundo;
    private final SessaoConsumidores sessao;
    private final AtomicLong publicadas = new AtomicLong();
    private volatile boolean ligado = true;
    private final Thread tarefa;

    public GeradorCarga(ConexoesAmqp conexoes, SessaoConsumidores sessao, String fila, int porSegundo) {
        this.fila = fila;
        this.porSegundo = porSegundo;
        this.sessao = sessao;
        CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.CONSUMIDORES, conexoes.identidadeApp() + " (gerador de carga)", null);
        this.tarefa = Thread.ofVirtual().name("carga-" + sessao.getId()).start(() -> executar(canal));
    }

    private void executar(CanalInstrumentado canal) {
        sessao.emitir(TipoEventoEnum.CARGA, "gerador", fila, null, "Gerador ligado: " + porSegundo + " msg/s em " + fila,
                null);
        long intervaloNanos = 1_000_000_000L / porSegundo;
        long proxima = System.nanoTime();
        long ultimoEvento = System.nanoTime();
        try (canal) {
            while (ligado && !Thread.currentThread().isInterrupted()) {
                canal.publicar("", fila, false, OperacoesAmqp.PERSISTENTE_TEXTO, "carga-" + (publicadas.get() + 1));
                publicadas.incrementAndGet();
                proxima += intervaloNanos;
                long espera = proxima - System.nanoTime();
                if (espera > 0) {
                    Thread.sleep(espera / 1_000_000, (int) (espera % 1_000_000));
                }
                if (System.nanoTime() - ultimoEvento >= 1_000_000_000L) {
                    ultimoEvento = System.nanoTime();
                    sessao.emitir(TipoEventoEnum.CARGA, "gerador", fila, null, publicadas.get() + " mensagens publicadas (" + porSegundo + " msg/s)",
                            null);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            sessao.emitir(TipoEventoEnum.ERRO, "gerador", fila, null, "Gerador de carga parou: " + e.getMessage(), null);
        }
        ligado = false;
        sessao.emitir(TipoEventoEnum.CARGA, "gerador", fila, null, "Gerador desligado após " + publicadas.get() + " mensagens", null);
    }

    public void desligar() {
        ligado = false;
        tarefa.interrupt();
    }

    public boolean ligado() {
        return ligado;
    }

    public CargaDto dto() {
        return new CargaDto(ligado, porSegundo, fila, publicadas.get());
    }

    /** CLI aproximada para o terminal ao ligar o gerador. */
    public static String cli(String fila, int porSegundo) {
        return CliUtils.aproximado("for i in $(seq 1 " + porSegundo + "); do " + CliUtils.publicar("", fila, "carga-$i", null) + "; done",
                "o gerador publica " + porSegundo + " mensagens por segundo, sem parar, pela default exchange");
    }
}
