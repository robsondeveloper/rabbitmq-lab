package br.gov.mt.pjc.rabbitmqlab.features.console.resources;

import br.gov.mt.pjc.rabbitmqlab.features.console.dtos.ConsoleAmqpRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.console.dtos.ConsoleHttpRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.console.dtos.ConsoleRespostaDto;
import br.gov.mt.pjc.rabbitmqlab.features.console.services.ConsoleService;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/console")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Console", description = "Módulo 11: chamadas livres à API de gerenciamento e publicar/obter por AMQP")
public class ConsoleResource {

    @Inject
    ConsoleService service;

    @Inject
    RegistroChamadas registro;

    @POST
    @Path("/http")
    @Operation(summary = "Qualquer chamada sob /api/ (com a lista de bloqueio); erros do RabbitMQ voltam como resposta")
    public ResultadoDto<ConsoleRespostaDto> http(@Valid @NotNull(message = "Envie a chamada") ConsoleHttpRequestDto pedido) {
        return registro.resultado(service.http(pedido));
    }

    @POST
    @Path("/amqp")
    @Operation(summary = "Publicar ou obter com lab_app ou lab_leitor; o status é o reply code do AMQP")
    public ResultadoDto<ConsoleRespostaDto> amqp(@Valid @NotNull(message = "Envie a operação") ConsoleAmqpRequestDto pedido) {
        return registro.resultado(service.amqp(pedido));
    }
}
