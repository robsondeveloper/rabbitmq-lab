package br.gov.mt.pjc.rabbitmqlab.features.consumidores.services;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TabelaFreteTest {

    @Test
    void deveCotarPeloPesoEPelaRegiaoDoCep() {
        TabelaFrete.Cotacao cuiaba = TabelaFrete.cotar("78000-000", 2.5);
        assertEquals(31.5, cuiaba.valor());
        assertEquals(4, cuiaba.prazoDias());
        assertEquals(new TabelaFrete.Cotacao(15.6, 2), TabelaFrete.cotar("01000-000", 1));
    }

    @Test
    void deveInterpretarOffsetsDoConsumidorStream() {
        ConsumidorSimulado.offset("first");
        ConsumidorSimulado.offset("offset:10");
        ConsumidorSimulado.offset("timestamp:2026-12-13T15:00:00Z");
        assertThrows(IllegalArgumentException.class, () -> ConsumidorSimulado.offset("offset:abc"));
        assertThrows(IllegalArgumentException.class, () -> ConsumidorSimulado.offset("ontem"));
    }
}
