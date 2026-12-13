package br.gov.mt.pjc.rabbitmqlab.features.consumidores.services;

import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.EventoConsumidorDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.enums.TipoEventoEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MensagemDto;
import io.smallrye.mutiny.operators.multi.processors.BroadcastProcessor;
import lombok.Getter;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Os consumidores simulados de uma tela (sessão = id gerado no navegador) e o fluxo de eventos para o SSE.
 * Os eventos chegam de várias threads (um canal por consumidor): a emissão é serializada.
 */
public class SessaoConsumidores {

    @Getter
    private final String id;
    private final BroadcastProcessor<EventoConsumidorDto> processador = BroadcastProcessor.create();
    @Getter
    private final Map<String, ConsumidorSimulado> consumidores = new ConcurrentHashMap<>();
    private final AtomicInteger assinantes = new AtomicInteger();
    @Getter
    private volatile Instant ultimaAtividade = Instant.now();
    @Getter
    private volatile GeradorCarga carga;

    public SessaoConsumidores(String id) {
        this.id = id;
    }

    public BroadcastProcessor<EventoConsumidorDto> processador() {
        return processador;
    }

    public synchronized void emitir(TipoEventoEnum tipo, String consumidor, String fila, MensagemDto mensagem, String detalhe, ChamadaDto chamada) {
        processador.onNext(new EventoConsumidorDto(tipo.name(), consumidor, fila, Instant.now().toString(), mensagem, detalhe, chamada));
    }

    public int assinou() {
        tocar();
        return assinantes.incrementAndGet();
    }

    public int saiu() {
        tocar();
        return assinantes.decrementAndGet();
    }

    public int assinantes() {
        return assinantes.get();
    }

    public void tocar() {
        ultimaAtividade = Instant.now();
    }

    public void carga(GeradorCarga gerador) {
        this.carga = gerador;
    }
}
