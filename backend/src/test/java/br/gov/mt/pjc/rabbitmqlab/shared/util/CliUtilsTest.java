package br.gov.mt.pjc.rabbitmqlab.shared.util;

import br.gov.mt.pjc.rabbitmqlab.shared.constants.Lab;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CliUtilsTest {

    @Test
    void deveMontarRabbitmqadminComAspasSoQuandoPrecisa() {
        assertEquals("docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin declare binding --source lab.pedidos --destination-type queue "
                        + "--destination lab.pedidos.rj --routing-key 'pedido.*.rj'",
                CliUtils.binding(true, "lab.pedidos", "lab.pedidos.rj", "pedido.*.rj", Map.of()));
        assertEquals("docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin get messages --queue lab.tarefas.emails --count 1 "
                + "--ack-mode reject_requeue_true", CliUtils.obter("lab.tarefas.emails", 1, "reject_requeue_true"));
    }

    @Test
    void deveOmitirOTipoDeFilaDosArgumentosEUsarType() {
        String cli = CliUtils.declararFila("lab.pagamentos", "quorum", true, false,
                Lab.mapa("x-queue-type", "quorum", "x-delivery-limit", 5));
        assertTrue(cli.endsWith("declare queue --name lab.pagamentos --type quorum --durable true --auto-delete false "
                + "--arguments '{\"x-delivery-limit\":5}'"), cli);
    }

    @Test
    void devePublicarComPropriedadesEEscaparAspasSimples() {
        String cli = CliUtils.publicar("", "lab.tarefas.emails", "it's ok", Lab.mapa("delivery_mode", 2));
        assertTrue(cli.contains("--routing-key lab.tarefas.emails --payload 'it'\\''s ok' --properties '{\"delivery_mode\":2}'"), cli);
        assertTrue(!cli.contains("--exchange"), "default exchange não leva --exchange: " + cli);
    }

    @Test
    void deveMontarCurlSemSenhaComUrlEntreAspas() {
        String cli = CliUtils.curlGerenciamento("PUT", "/api/queues/lab/lab.x", "{\"durable\":true}");
        assertEquals("curl -s -u lab_admin -X PUT 'http://localhost:21672/api/queues/lab/lab.x' -H 'Content-Type: application/json' "
                + "--data-binary '{\"durable\":true}'", cli);
        assertEquals("curl -s -u lab_admin 'http://localhost:21672/api/overview'", CliUtils.curlGerenciamento("GET", "/api/overview", null));
    }

    @Test
    void deveMarcarSemEquivalenteEAproximado() {
        assertTrue(CliUtils.semEquivalente("basic.qos").startsWith("# sem equivalente na CLI: "));
        assertEquals("cmd  # aproximado: motivo", CliUtils.aproximado("cmd", "motivo"));
        assertEquals("docker exec -it rabbitmq-lab-rabbitmq-1 wget -qO- 'http://localhost:15692/metrics'", CliUtils.wgetPrometheus("/metrics"));
    }
}
