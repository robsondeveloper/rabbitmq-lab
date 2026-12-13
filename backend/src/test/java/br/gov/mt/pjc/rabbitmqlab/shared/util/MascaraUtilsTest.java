package br.gov.mt.pjc.rabbitmqlab.shared.util;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MascaraUtilsTest {

    @Test
    void deveMascararAuthorizationBasic() {
        assertEquals("Basic bGFi••••", MascaraUtils.mascararCabecalho("Authorization", "Basic bGFiX2FkbWluOmxhYl9hZG1pbl9zZW5oYQ=="));
        assertEquals("text/plain", MascaraUtils.mascararCabecalho("Content-Type", "text/plain"));
    }

    @Test
    void deveMascararSenhasNoJsonSemAlterarOOriginal() {
        JsonNode original = JsonUtils.de("{\"password\":\"lab_app_senha\",\"tags\":\"\",\"aninhado\":{\"password_hash\":\"abc\"}}");
        JsonNode mascarado = MascaraUtils.mascarar(original);
        assertEquals("lab_••••", mascarado.path("password").asString());
        assertEquals("••••", mascarado.path("aninhado").path("password_hash").asString());
        assertEquals("lab_app_senha", original.path("password").asString());
    }

    @Test
    void deveTruncarTextosLongos() {
        String truncado = MascaraUtils.truncar("x".repeat(4010));
        assertTrue(truncado.endsWith("… (+10 caracteres)"), truncado);
    }
}
