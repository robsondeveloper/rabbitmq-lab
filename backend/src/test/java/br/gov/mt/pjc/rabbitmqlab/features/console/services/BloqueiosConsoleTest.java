package br.gov.mt.pjc.rabbitmqlab.features.console.services;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BloqueiosConsoleTest {

    @Test
    void deveBloquearOQueDerrubariaOLab() {
        String[][] bloqueadas = {
                {"DELETE", "/api/vhosts/%2F"}, {"DELETE", "/api/vhosts/%2f"},
                {"DELETE", "/api/users/lab_admin"}, {"DELETE", "/api/users/lab_app"}, {"DELETE", "/api/users/lab_leitor"},
                {"POST", "/api/users/bulk-delete"}, {"PUT", "/api/users/lab_admin"},
                {"PUT", "/api/permissions/lab/lab_admin"}, {"DELETE", "/api/permissions/%2F/lab_admin"},
                {"PUT", "/api/topic-permissions/lab/lab_admin"},
                {"PUT", "/api/policies/%2F/tudo"}, {"DELETE", "/api/operator-policies/%2F/x"},
                {"DELETE", "/api/nodes/rabbit@rabbitmq-2"}, {"POST", "/api/definitions"}, {"POST", "/api/definitions/lab"},
                {"GET", "/q/health"}, {"GET", "/api/../q/health"}, {"GET", "/api/%2e%2e/x"}};
        for (String[] chamada : bloqueadas) {
            ConsoleBloqueadoException erro = assertThrows(ConsoleBloqueadoException.class,
                    () -> BloqueiosConsole.verificarHttp(chamada[0], chamada[1]), chamada[0] + " " + chamada[1]);
            assertTrue(erro.getMessage().length() > 20);
        }
    }

    @Test
    void deveLiberarOResto() {
        String[][] liberadas = {
                {"GET", "/api/overview"}, {"GET", "/api/queues/lab"}, {"GET", "/api/users/lab_admin"}, {"DELETE", "/api/vhosts/teste"},
                {"PUT", "/api/users/teste_aluno"}, {"DELETE", "/api/users/teste_aluno"}, {"PUT", "/api/permissions/lab/lab_leitor"},
                {"PUT", "/api/policies/lab/minha"}, {"GET", "/api/definitions/lab"}, {"GET", "/api/nodes"}};
        for (String[] chamada : liberadas) {
            assertDoesNotThrow(() -> BloqueiosConsole.verificarHttp(chamada[0], chamada[1]), chamada[0] + " " + chamada[1]);
        }
    }

    @Test
    void noAmqpSoExchangesEFilasDoLab() {
        assertDoesNotThrow(() -> BloqueiosConsole.verificarAmqp("", "lab.auditoria"));
        assertDoesNotThrow(() -> BloqueiosConsole.verificarAmqp("lab.pedidos", null));
        assertThrows(ConsoleBloqueadoException.class, () -> BloqueiosConsole.verificarAmqp("amq.topic", null));
        assertThrows(ConsoleBloqueadoException.class, () -> BloqueiosConsole.verificarAmqp("", "outra.fila"));
    }
}
