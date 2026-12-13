package br.gov.mt.pjc.rabbitmqlab.features.rpc.services;

import br.gov.mt.pjc.rabbitmqlab.features.rpc.dtos.ConsultaFreteRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.rpc.dtos.ConsultasFreteDto;
import br.gov.mt.pjc.rabbitmqlab.features.rpc.enums.ModoRespostaEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CanalInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import br.gov.mt.pjc.rabbitmqlab.shared.util.CliUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import br.gov.mt.pjc.rabbitmqlab.shared.util.MascaraUtils;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.DefaultConsumer;
import com.rabbitmq.client.Envelope;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Módulo 8: request/reply. O servidor de frete é um consumidor simulado no modo FRETE em lab.frete.consultas; aqui fica
 * o cliente: publica com reply_to e correlation_id e espera cada resposta até o timeout.
 */
@ApplicationScoped
public class RpcService {

    @Inject
    ConexoesAmqp conexoes;

    @Inject
    RegistroChamadas registro;

    /** Uma resposta recebida (no thread do consumidor) para registrar depois no terminal. */
    private record Resposta(String corpo, String correlationId, String replyTo, double recebidaEmMs) {
    }

    public ConsultasFreteDto consultar(ConsultaFreteRequestDto pedido) {
        // Fila própria: conexão temporária, porque a fila exclusiva vive enquanto a conexão viver
        Connection temporaria = pedido.modo() == ModoRespostaEnum.FILA_PROPRIA
                ? conexoes.conexaoTemporaria("rabbitmq-lab-backend (cliente RPC)", false) : null;
        CanalInstrumentado canal = temporaria != null ? conexoes.canal(temporaria, conexoes.identidadeApp())
                : conexoes.canal(ConexoesAmqp.Uso.REQUISICOES);
        Map<String, CompletableFuture<Resposta>> pendentes = new ConcurrentHashMap<>();
        long inicioGeral = System.nanoTime();
        try {
            String replyTo;
            boolean autoAck;
            if (pedido.modo() == ModoRespostaEnum.FILA_PROPRIA) {
                replyTo = canal.declararFilaTemporaria().getQueue();
                autoAck = true;
            } else {
                replyTo = Lab.DIRECT_REPLY_TO;
                autoAck = true; // Direct Reply-To exige no-ack
            }
            String tag = "cliente-rpc-" + System.nanoTime() % 100000;
            canal.consumir(replyTo, autoAck, tag, Map.of(), new DefaultConsumer(canal.canal()) {
                @Override
                public void handleDelivery(String consumerTag, Envelope envelope, AMQP.BasicProperties props, byte[] corpo) {
                    CompletableFuture<Resposta> futuro = pendentes.get(props.getCorrelationId());
                    if (futuro != null) {
                        futuro.complete(new Resposta(new String(corpo, StandardCharsets.UTF_8), props.getCorrelationId(),
                                envelope.getRoutingKey(), (System.nanoTime() - inicioGeral) / 1e6));
                    }
                }
            });
            String consulta = JsonUtils.MAPPER.writeValueAsString(Lab.mapa("cep", pedido.cep(), "pesoKg", pedido.pesoKg()));
            List<Long> envios = new ArrayList<>();
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < pedido.quantidade(); i++) {
                String id = "frete-" + UUID.randomUUID().toString().substring(0, 8);
                ids.add(id);
                pendentes.put(id, new CompletableFuture<>());
                AMQP.BasicProperties props = new AMQP.BasicProperties.Builder().correlationId(id).replyTo(replyTo)
                        .contentType("application/json").expiration(String.valueOf(pedido.timeoutMs())).build();
                envios.add(System.nanoTime());
                canal.publicar("", Lab.FRETE_CONSULTAS, false, props, consulta);
            }
            List<ConsultasFreteDto.ConsultaFreteDto> consultas = new ArrayList<>();
            long limite = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(pedido.timeoutMs());
            for (int i = 0; i < ids.size(); i++) {
                String id = ids.get(i);
                Resposta resposta = esperar(pendentes.get(id), limite);
                double duracao = Math.round((System.nanoTime() - envios.get(i)) / 100_000.0) / 10.0;
                if (resposta == null) {
                    consultas.add(new ConsultasFreteDto.ConsultaFreteDto(id, replyTo, pedido.cep(), null, null, duracao, true));
                    continue;
                }
                registrarEntrega(resposta, replyTo, tag);
                JsonNode cotacao = JsonUtils.de(resposta.corpo());
                double ida = Math.round((resposta.recebidaEmMs() - (envios.get(i) - inicioGeral) / 1e6) * 10) / 10.0;
                consultas.add(new ConsultasFreteDto.ConsultaFreteDto(id, resposta.replyTo(), JsonUtils.texto(cotacao, "cep"),
                        JsonUtils.decimal(cotacao, "valor", 0), (int) JsonUtils.numero(cotacao, "prazoDias", 0), ida, false));
            }
            canal.cancelar(tag, replyTo);
            return new ConsultasFreteDto(pedido.modo().name(), consultas);
        } finally {
            canal.close();
            if (temporaria != null) {
                try {
                    temporaria.close(2000);
                } catch (Exception e) {
                    // já fechada
                }
            }
        }
    }

    private static Resposta esperar(CompletableFuture<Resposta> futuro, long limiteNanos) {
        long restante = limiteNanos - System.nanoTime();
        try {
            return restante <= 0 ? futuro.getNow(null) : futuro.get(restante, TimeUnit.NANOSECONDS);
        } catch (TimeoutException | ExecutionException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** A resposta chegou no thread do consumidor; o registro da requisição só pode ser usado aqui. */
    private void registrarEntrega(Resposta resposta, String replyTo, String tag) {
        if (!RegistroChamadas.ativo()) {
            return;
        }
        registro.registrar(new ChamadaDto(ChamadaDto.ALVO_AMQP, CliUtils.semEquivalente("basic.deliver da resposta: o servidor publicou na "
                + "default exchange com routing key = reply_to"), ChamadaDto.METODO_EVENTO, CanalInstrumentado.caminho(replyTo), null,
                0, "consumer " + tag, List.of("correlation_id: " + resposta.correlationId(), "routing_key: " + resposta.replyTo()),
                null, MascaraUtils.truncar(resposta.corpo(), 500), null));
    }
}
