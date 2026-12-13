package br.gov.mt.pjc.rabbitmqlab.features.roteamento.services;

import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.BindingRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.ExchangeRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.RoteamentoDto;
import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.RoteamentoRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.TopologiaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.RemocaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.CanalInstrumentado;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.ConexoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.GerenciamentoClient;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.OperacoesAmqp;
import br.gov.mt.pjc.rabbitmqlab.shared.util.JsonUtils;
import com.rabbitmq.client.AMQP;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Módulo 3: tipos de exchange, bindings, mandatory + basic.return e alternate exchange. */
@ApplicationScoped
public class RoteamentoService {

    @Inject
    ConexoesAmqp conexoes;

    @Inject
    GerenciamentoClient gerenciamento;

    public TopologiaDto topologia() {
        JsonNode exchanges = gerenciamento.get("/api/exchanges/" + Lab.VHOST + "?columns=name,type,arguments");
        JsonNode bindings = gerenciamento.get("/api/bindings/" + Lab.VHOST);
        JsonNode filas = gerenciamento.get("/api/queues/" + Lab.VHOST + "?columns=name,messages,type");
        List<TopologiaDto.ExchangeTopologiaDto> lista = new ArrayList<>();
        for (JsonNode exchange : exchanges) {
            String nome = JsonUtils.texto(exchange, "name");
            if (!Lab.doLabOuTeste(nome)) {
                continue;
            }
            List<TopologiaDto.BindingDto> ligacoes = new ArrayList<>();
            for (JsonNode binding : bindings) {
                if (nome.equals(JsonUtils.texto(binding, "source"))) {
                    ligacoes.add(binding(binding));
                }
            }
            lista.add(new TopologiaDto.ExchangeTopologiaDto(nome, JsonUtils.texto(exchange, "type"),
                    JsonUtils.paraMapa(exchange.path("arguments")), ligacoes));
        }
        List<TopologiaDto.FilaTopologiaDto> listaFilas = new ArrayList<>();
        for (JsonNode fila : filas) {
            String nome = JsonUtils.texto(fila, "name");
            if (Lab.doLabOuTeste(nome) && !"stream".equals(JsonUtils.texto(fila, "type"))) {
                listaFilas.add(new TopologiaDto.FilaTopologiaDto(nome, JsonUtils.numero(fila, "messages", 0)));
            }
        }
        return new TopologiaDto(lista, listaFilas);
    }

    /**
     * Conta as filas candidatas (ligadas à exchange e à alternate exchange dela) com queue.declare passivo, publica com
     * confirmação (e mandatory, se pedido) e conta de novo: o que aumentou recebeu a mensagem.
     */
    public RoteamentoDto publicar(RoteamentoRequestDto pedido) {
        String exchange = pedido.exchange();
        String routingKey = pedido.routingKey() == null ? "" : pedido.routingKey();
        Set<String> candidatas = new LinkedHashSet<>();
        Set<String> viaAlternate = new LinkedHashSet<>();
        if (exchange.isEmpty()) {
            candidatas.add(routingKey);
        } else {
            JsonNode dados = gerenciamento.getOuNulo(GerenciamentoClient.exchange(exchange));
            if (dados == null) {
                throw new br.gov.mt.pjc.rabbitmqlab.shared.http.LabIndisponivelException("A exchange " + exchange
                        + " não existe no vhost lab. Use Preparar dados ou crie a exchange.");
            }
            candidatas.addAll(destinos(exchange));
            String alternate = JsonUtils.texto(dados.path("arguments"), "alternate-exchange");
            if (alternate != null) {
                viaAlternate.addAll(destinos(alternate));
                candidatas.addAll(viaAlternate);
            }
        }
        Map<String, Long> antes = new LinkedHashMap<>();
        Map<String, Long> depois = new LinkedHashMap<>();
        RoteamentoDto.DevolucaoDto devolucao = null;
        boolean confirmada;
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            for (String fila : candidatas) {
                antes.put(fila, contar(canal, fila));
            }
            Map<String, Object> cabecalhos = new HashMap<>();
            if (pedido.cabecalhos() != null) {
                cabecalhos.putAll(pedido.cabecalhos());
            }
            AMQP.BasicProperties props = new AMQP.BasicProperties.Builder().deliveryMode(2)
                    .contentType(pedido.corpo() != null && pedido.corpo().trim().startsWith("{") ? "application/json" : "text/plain")
                    .headers(cabecalhos.isEmpty() ? null : cabecalhos).build();
            canal.ligarConfirmacoes();
            canal.publicar(exchange, routingKey, pedido.mandatory(), props, pedido.corpo() == null ? "" : pedido.corpo());
            CanalInstrumentado.Confirmacao confirmacao = canal.esperarConfirmacoes(OperacoesAmqp.ESPERA_CONFIRMACAO,
                    CanalInstrumentado.caminho(exchange, routingKey));
            confirmada = confirmacao.acks() > 0;
            if (!confirmacao.retornos().isEmpty()) {
                CanalInstrumentado.Retorno retorno = confirmacao.retornos().getFirst();
                devolucao = new RoteamentoDto.DevolucaoDto(retorno.codigo(), retorno.texto());
            }
            for (String fila : candidatas) {
                depois.put(fila, contar(canal, fila));
            }
        }
        List<RoteamentoDto.EntregaDto> entregas = new ArrayList<>();
        boolean porAlternate = false;
        for (String fila : candidatas) {
            long a = antes.get(fila);
            long d = depois.get(fila);
            boolean recebeu = d > a;
            entregas.add(new RoteamentoDto.EntregaDto(fila, a, d, recebeu));
            if (recebeu && viaAlternate.contains(fila)) {
                porAlternate = true;
            }
        }
        return new RoteamentoDto(exchange, routingKey, confirmada, devolucao, entregas, porAlternate);
    }

    public TopologiaDto.BindingDto ligar(BindingRequestDto pedido) {
        Map<String, Object> argumentos = pedido.argumentos() == null ? Map.of() : pedido.argumentos();
        String routingKey = pedido.routingKey() == null ? "" : pedido.routingKey();
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            canal.ligar(pedido.fila(), pedido.exchange(), routingKey, argumentos);
        }
        return new TopologiaDto.BindingDto(pedido.fila(), "queue", routingKey, argumentos, null);
    }

    public RemocaoDto desligar(BindingRequestDto pedido) {
        Map<String, Object> argumentos = pedido.argumentos() == null ? Map.of() : pedido.argumentos();
        String routingKey = pedido.routingKey() == null ? "" : pedido.routingKey();
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            canal.desligar(pedido.fila(), pedido.exchange(), routingKey, argumentos);
        }
        return new RemocaoDto(pedido.exchange() + " → " + pedido.fila() + " (" + routingKey + ")", true);
    }

    public TopologiaDto.ExchangeTopologiaDto criarExchange(ExchangeRequestDto pedido) {
        Map<String, Object> argumentos = pedido.alternateExchange() == null || pedido.alternateExchange().isBlank()
                ? Map.of() : Map.of("alternate-exchange", pedido.alternateExchange());
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            canal.declararExchange(pedido.nome(), pedido.tipo(), true, argumentos);
        }
        return new TopologiaDto.ExchangeTopologiaDto(pedido.nome(), pedido.tipo(), argumentos, List.of());
    }

    public RemocaoDto apagarExchange(String nome) {
        if (gerenciamento.getOuNulo(GerenciamentoClient.exchange(nome)) == null) {
            return new RemocaoDto(nome, false);
        }
        try (CanalInstrumentado canal = conexoes.canal(ConexoesAmqp.Uso.REQUISICOES)) {
            canal.apagarExchange(nome);
        }
        return new RemocaoDto(nome, true);
    }

    /** Filas ligadas (direta ou indiretamente, por exchange → exchange) a uma exchange. */
    private Set<String> destinos(String exchange) {
        Set<String> filas = new LinkedHashSet<>();
        for (JsonNode binding : gerenciamento.get(GerenciamentoClient.exchange(exchange) + "/bindings/source")) {
            String destino = JsonUtils.texto(binding, "destination");
            if ("queue".equals(JsonUtils.texto(binding, "destination_type"))) {
                filas.add(destino);
            }
        }
        return filas;
    }

    private static long contar(CanalInstrumentado canal, String fila) {
        AMQP.Queue.DeclareOk ok = canal.contarFila(fila);
        return ok == null ? 0 : ok.getMessageCount();
    }

    private static TopologiaDto.BindingDto binding(JsonNode binding) {
        return new TopologiaDto.BindingDto(JsonUtils.texto(binding, "destination"), JsonUtils.texto(binding, "destination_type"),
                JsonUtils.texto(binding, "routing_key"), JsonUtils.paraMapa(binding.path("arguments")), JsonUtils.texto(binding, "properties_key"));
    }
}
