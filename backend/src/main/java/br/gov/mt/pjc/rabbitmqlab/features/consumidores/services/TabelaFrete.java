package br.gov.mt.pjc.rabbitmqlab.features.consumidores.services;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cálculo de frete fictício do servidor RPC: base + peso + adicional pela região (primeiro dígito do CEP).
 * Determinístico, para os testes compararem o valor.
 */
public final class TabelaFrete {

    private TabelaFrete() {
    }

    public record Cotacao(double valor, int prazoDias) {
    }

    public static Cotacao cotar(String cep, double pesoKg) {
        String digitos = cep == null ? "" : cep.replaceAll("\\D", "");
        int regiao = digitos.isEmpty() ? 0 : digitos.charAt(0) - '0';
        double valor = 12.0 + Math.max(pesoKg, 0) * 3.6 + regiao * 1.5;
        int prazo = 2 + regiao % 5;
        return new Cotacao(BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue(), prazo);
    }
}
