package br.gov.mt.pjc.rabbitmqlab.shared.util;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MorteDto;
import com.rabbitmq.client.impl.LongStringHelper;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class XDeathUtilsTest {

    @Test
    void deveInterpretarOXDeathDoAmqp() {
        Map<String, Object> cabecalhos = Map.of("x-death", List.of(
                Map.of("queue", LongStringHelper.asLongString("lab.pagamentos"), "reason", LongStringHelper.asLongString("rejected"),
                        "count", 3L, "exchange", LongStringHelper.asLongString(""),
                        "routing-keys", List.of(LongStringHelper.asLongString("lab.pagamentos")), "time", new Date(0)),
                Map.of("queue", LongStringHelper.asLongString("lab.pagamentos.espera"), "reason", LongStringHelper.asLongString("expired"),
                        "count", 3L)));
        List<MorteDto> mortes = XDeathUtils.mortes(cabecalhos);
        assertEquals(2, mortes.size());
        assertEquals("lab.pagamentos", mortes.getFirst().fila());
        assertEquals(List.of("lab.pagamentos"), mortes.getFirst().routingKeys());
        assertEquals("1970-01-01T00:00:00Z", mortes.getFirst().hora());
        assertEquals("rejected ×3 em lab.pagamentos; expired ×3 em lab.pagamentos.espera", XDeathUtils.resumo(mortes));
        assertEquals(3, XDeathUtils.contagem(mortes, "lab.pagamentos.espera", "expired"));
    }

    @Test
    void deveInterpretarOXDeathDaApiDeGerenciamento() {
        Map<String, Object> cabecalhos = JsonUtils.paraMapa(JsonUtils.de(
                "{\"x-death\":[{\"count\":1,\"reason\":\"maxlen\",\"queue\":\"lab.tarefas.relatorios\",\"time\":1765657000,"
                        + "\"exchange\":\"\",\"routing-keys\":[\"lab.tarefas.relatorios\"]}]}"));
        List<MorteDto> mortes = XDeathUtils.mortes(cabecalhos);
        assertEquals("maxlen ×1 em lab.tarefas.relatorios", XDeathUtils.resumo(mortes));
        assertEquals("2025-12-13T20:16:40Z", mortes.getFirst().hora());
    }

    @Test
    void semXDeathNaoHaMortes() {
        assertEquals(List.of(), XDeathUtils.mortes(Map.of("outro", "x")));
        assertNull(XDeathUtils.resumo(List.of()));
    }
}
