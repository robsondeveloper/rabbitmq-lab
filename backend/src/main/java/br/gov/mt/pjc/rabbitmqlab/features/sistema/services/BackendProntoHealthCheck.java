package br.gov.mt.pjc.rabbitmqlab.features.sistema.services;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;

/**
 * Pronto quando a aplicação subiu. Não depende do RabbitMQ: se ele cair, o backend continua respondendo e o
 * badge mostra INDISPONIVEL (é o que o aluno precisa ver). GET /q/health/ready
 */
@Readiness
@ApplicationScoped
public class BackendProntoHealthCheck implements HealthCheck {

    @Override
    public HealthCheckResponse call() {
        return HealthCheckResponse.named("backend").up().withData("dependencias", "veja GET /v1/sistema/saude").build();
    }
}
