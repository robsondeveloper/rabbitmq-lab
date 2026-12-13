package br.gov.mt.pjc.rabbitmqlab.core.config;

import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;
import org.eclipse.microprofile.openapi.annotations.OpenAPIDefinition;
import org.eclipse.microprofile.openapi.annotations.info.Info;

/**
 * Define o prefixo {@code /v1} para todos os recursos REST e os metadados do Swagger.
 * As chamadas mostradas no terminal usam os endereços do RabbitMQ: {@code lab/lab.pedidos/pedido.criado.sp}
 * (vhost/exchange/routing key no AMQP), {@code lab/lab.eventos} (stream) e {@code /api/queues/lab} (API de
 * gerenciamento, porta 21672 no host).
 */
@ApplicationPath("/v1")
@OpenAPIDefinition(info = @Info(
        title = "RabbitMQ Lab API",
        version = "1.0",
        description = "API didática para aprender o RabbitMQ: cada resposta mostra os métodos AMQP 0-9-1, as operações do "
                + "protocolo stream e as chamadas à API de gerenciamento feitas pelo backend, com a CLI equivalente "
                + "(rabbitmqadmin v2, rabbitmqctl, rabbitmq-streams, curl)."))
public class OpenApiConfig extends Application {
}
