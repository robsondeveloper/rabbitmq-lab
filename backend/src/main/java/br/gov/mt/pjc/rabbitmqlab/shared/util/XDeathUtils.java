package br.gov.mt.pjc.rabbitmqlab.shared.util;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MorteDto;
import com.rabbitmq.client.LongString;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Interpreta o cabeçalho {@code x-death}, que o broker acrescenta a cada vez que uma mensagem "morre" (é rejeitada sem
 * requeue, expira por TTL, é descartada por x-max-length ou passa do delivery-limit) e vai para uma dead letter exchange.
 *
 * <p>O cabeçalho é uma lista (a entrada mais recente primeiro) de tabelas com {@code queue}, {@code reason},
 * {@code count}, {@code exchange}, {@code routing-keys} e {@code time}. Pelo AMQP chega com {@link LongString} e
 * {@link Date}; pela API de gerenciamento chega como JSON (time em segundos desde 1970). Os dois formatos viram
 * {@link MorteDto}.
 */
public final class XDeathUtils {

    private XDeathUtils() {
    }

    /** Lê o x-death de um mapa de cabeçalhos (AMQP ou JSON já convertido); sem x-death, lista vazia. */
    public static List<MorteDto> mortes(Map<String, Object> cabecalhos) {
        if (cabecalhos == null) {
            return List.of();
        }
        Object xDeath = cabecalhos.get("x-death");
        if (!(xDeath instanceof List<?> lista)) {
            return List.of();
        }
        List<MorteDto> mortes = new ArrayList<>();
        for (Object item : lista) {
            if (item instanceof Map<?, ?> tabela) {
                mortes.add(new MorteDto(
                        texto(tabela.get("queue")),
                        texto(tabela.get("reason")),
                        numero(tabela.get("count")),
                        texto(tabela.get("exchange")),
                        textos(tabela.get("routing-keys")),
                        hora(tabela.get("time"))));
            }
        }
        return mortes;
    }

    /** "rejected ×3 em lab.pagamentos; expired ×3 em lab.pagamentos.espera" (na ordem do cabeçalho) ou null. */
    public static String resumo(List<MorteDto> mortes) {
        if (mortes == null || mortes.isEmpty()) {
            return null;
        }
        List<String> partes = new ArrayList<>();
        for (MorteDto morte : mortes) {
            partes.add(morte.motivo() + " ×" + morte.contagem() + " em " + morte.fila());
        }
        return String.join("; ", partes);
    }

    /** Quantas vezes a mensagem morreu na fila {@code fila} pelo motivo {@code motivo} (0 se nunca). */
    public static long contagem(List<MorteDto> mortes, String fila, String motivo) {
        return mortes.stream()
                .filter(m -> fila.equals(m.fila()) && motivo.equals(m.motivo()))
                .mapToLong(MorteDto::contagem)
                .sum();
    }

    /**
     * Converte valores de cabeçalho AMQP em tipos simples para JSON: LongString → String, Date → ISO-8601, listas e
     * tabelas recursivamente.
     */
    public static Object normalizar(Object valor) {
        if (valor instanceof LongString longo) {
            return longo.toString();
        }
        if (valor instanceof Date data) {
            return data.toInstant().toString();
        }
        if (valor instanceof byte[] bytes) {
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        }
        if (valor instanceof List<?> lista) {
            List<Object> saida = new ArrayList<>();
            lista.forEach(item -> saida.add(normalizar(item)));
            return saida;
        }
        if (valor instanceof Map<?, ?> mapa) {
            Map<String, Object> saida = new LinkedHashMap<>();
            mapa.forEach((chave, item) -> saida.put(String.valueOf(chave), normalizar(item)));
            return saida;
        }
        return valor;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> normalizarCabecalhos(Map<String, Object> cabecalhos) {
        if (cabecalhos == null) {
            return Map.of();
        }
        return (Map<String, Object>) normalizar(cabecalhos);
    }

    private static String texto(Object valor) {
        Object normal = normalizar(valor);
        return normal == null ? null : String.valueOf(normal);
    }

    private static long numero(Object valor) {
        if (valor instanceof Number numero) {
            return numero.longValue();
        }
        if (valor != null) {
            try {
                return Long.parseLong(texto(valor).trim());
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    private static List<String> textos(Object valor) {
        List<String> saida = new ArrayList<>();
        if (valor instanceof List<?> lista) {
            lista.forEach(item -> saida.add(texto(item)));
        }
        return saida;
    }

    private static String hora(Object valor) {
        if (valor instanceof Date data) {
            return data.toInstant().toString();
        }
        if (valor instanceof Number segundos) {
            return Instant.ofEpochSecond(segundos.longValue()).toString();
        }
        return valor == null ? null : texto(valor);
    }
}
