package br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.services;

import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos.InterrupcaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos.MatrizDto;
import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos.PublicacaoMatrizDto;
import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.enums.ModoInterrupcaoEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CanalInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.OperacoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.DefaultConsumer;
import com.rabbitmq.client.Envelope;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Módulo 4: matriz de durabilidade, publisher confirms e o que se perde quando o consumidor cai. */
@ApplicationScoped
public class ConfiabilidadeService {

    private static final int PREFETCH = 10;

    @Inject
    ConexoesAmqp conexoes;

    @Inject
    GerenciamentoClient gerenciamento;

    @Inject
    OperacoesAmqp operacoes;

    public MatrizDto matriz() {
        Map<String, String> nos = new HashMap<>();
        JsonNode filas = gerenciamento.getOuNulo("/api/queues/" + Lab.VHOST + "?columns=name,node");
        if (filas != null) {
            filas.forEach(fila -> nos.put(JsonUtils.texto(fila, "name"), JsonUtils.texto(fila, "node")));
        }
        List<MatrizDto.CelulaDto> celulas = new ArrayList<>();
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            for (Lab.CelulaMatriz celula : Lab.MATRIZ) {
                AMQP.Queue.DeclareOk ok = canal.contarFila(celula.fila());
                celulas.add(new MatrizDto.CelulaDto(celula.fila(), celula.filaDuravel(), celula.mensagemPersistente(), ok != null,
                        ok == null ? 0 : ok.getMessageCount(), nos.get(celula.fila())));
            }
        }
        JsonNode no1 = gerenciamento.getOuNulo("/api/nodes/" + Lab.NO1 + "?columns=name,running,uptime");
        Long uptime = no1 == null || !JsonUtils.logico(no1, "running") ? null : JsonUtils.numero(no1, "uptime", 0) / 1000;
        return new MatrizDto(celulas, uptime);
    }

    /**
     * Recria as filas que sumiram (as transientes, num reinício do nó) pela API de gerenciamento — a fila clássica nasce
     * no nó que atendeu a requisição — e publica em cada célula com delivery_mode 1 ou 2.
     */
    public PublicacaoMatrizDto publicar(int quantidade, boolean confirmacoes) {
        List<String> recriadas = new ArrayList<>();
        for (Lab.CelulaMatriz celula : Lab.MATRIZ) {
            if (gerenciamento.getOuNulo(GerenciamentoClient.fila(celula.fila())) == null) {
                gerenciamento.enviar("PUT", GerenciamentoClient.fila(celula.fila()), Lab.mapa("durable", celula.filaDuravel(),
                        "auto_delete", false, "arguments", Map.of(), "node", Lab.NO1));
                recriadas.add(celula.fila());
            }
        }
        List<PublicacaoDto> publicacoes = new ArrayList<>();
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            for (Lab.CelulaMatriz celula : Lab.MATRIZ) {
                AMQP.BasicProperties props = new AMQP.BasicProperties.Builder().contentType("text/plain")
                        .deliveryMode(celula.mensagemPersistente() ? 2 : 1).build();
                String prefixo = (celula.mensagemPersistente() ? "persistente" : "transiente") + "-";
                if (confirmacoes) {
                    publicacoes.add(operacoes.publicar(canal, "", celula.fila(), false, quantidade,
                            i -> new OperacoesAmqp.Envio(prefixo + (i + 1), props)));
                } else {
                    for (int i = 0; i < quantidade; i++) {
                        canal.publicar("", celula.fila(), false, props, prefixo + (i + 1));
                    }
                    publicacoes.add(new PublicacaoDto(Lab.VHOST + "//" + celula.fila(), quantidade, 0, 0, 0));
                }
            }
        }
        return new PublicacaoMatrizDto(recriadas, publicacoes);
    }

    /**
     * Consome de lab.demo.duravel-persistente, processa {@code processar} mensagens e fecha o canal de repente. Com
     * auto-ack o broker já removeu tudo o que enviou; com ack manual, o que não teve ack volta para a fila.
     */
    public InterrupcaoDto interromper(ModoInterrupcaoEnum modo, int processar) {
        String fila = Lab.DEMO_DURAVEL_PERSISTENTE;
        boolean autoAck = modo == ModoInterrupcaoEnum.AUTO_ACK;
        long antes;
        int entregues;
        int processadas = 0;
        try (CanalInstrumentado contador = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            antes = operacoes.contar(contador, fila);
            if (antes < 0) {
                throw new br.gov.mt.pjc.rabbitmqlab.shared.http.LabIndisponivelException("A fila " + fila + " não existe. Use Preparar dados.");
            }
            CanalInstrumentado consumidor = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES);
            LinkedBlockingQueue<Long> recebidas = new LinkedBlockingQueue<>();
            if (!autoAck) {
                consumidor.qos(PREFETCH, fila);
            }
            consumidor.consumir(fila, autoAck, "interrupcao-" + System.nanoTime() % 100000, Map.of(), new DefaultConsumer(consumidor.canal()) {
                @Override
                public void handleDelivery(String tag, Envelope envelope, AMQP.BasicProperties props, byte[] corpo) {
                    recebidas.add(envelope.getDeliveryTag());
                }
            });
            long esperadas = autoAck ? antes : Math.min(antes, PREFETCH);
            esperar(recebidas, esperadas);
            List<Long> tags = new ArrayList<>(recebidas);
            entregues = tags.size();
            for (Long tag : tags) {
                if (processadas >= processar) {
                    break;
                }
                if (!autoAck) {
                    consumidor.ack(tag, fila);
                }
                processadas++;
            }
            if (!autoAck && processadas > 0) {
                // basic.ack não tem resposta: um queue.declare passivo (síncrono) no MESMO canal garante que o broker
                // já aplicou os acks anteriores (os frames de um canal são processados em ordem) antes da queda
                consumidor.contarFila(fila);
            }
            consumidor.abortar();
            // O broker devolve as mensagens sem ack logo depois do fechamento, de forma assíncrona: espera estabilizar
            long esperadoDepois = autoAck ? antes - entregues : antes - processadas;
            long depois = operacoes.contar(contador, fila);
            for (int tentativa = 0; tentativa < 10 && depois != esperadoDepois; tentativa++) {
                dormir(200);
                depois = operacoes.contar(contador, fila);
            }
            int perdidas = autoAck ? entregues - processadas : 0;
            int devolvidas = autoAck ? 0 : entregues - processadas;
            return new InterrupcaoDto(modo.name(), antes, entregues, processadas, perdidas, devolvidas, depois);
        }
    }

    private static void esperar(LinkedBlockingQueue<Long> recebidas, long esperadas) {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (recebidas.size() < esperadas && System.nanoTime() < limite) {
            dormir(20);
        }
        dormir(100);
    }

    private static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
