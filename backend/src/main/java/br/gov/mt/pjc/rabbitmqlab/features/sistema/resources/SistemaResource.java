package br.gov.mt.pjc.rabbitmqlab.features.sistema.resources;

import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.CredenciaisDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.PreparacaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.SaudeDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos.StatusDto;
import br.gov.mt.pjc.rabbitmqlab.features.sistema.services.SistemaService;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/sistema")
@Produces(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Sistema", description = "Módulo 1: estado do cluster, preparação do lab e endereços úteis")
public class SistemaResource {

    @Inject
    SistemaService service;

    @GET
    @Path("/saude")
    @Operation(summary = "Estado resumido; nunca falha (GET /api/overview e /api/nodes)")
    public ResultadoDto<SaudeDto> saude() {
        return service.saude();
    }

    @GET
    @Path("/status")
    @Operation(summary = "Nós, filas, exchanges e conexões (rabbitmqctl cluster_status; rabbitmqadmin list queues)")
    public ResultadoDto<StatusDto> status() {
        return service.status();
    }

    @POST
    @Path("/preparar")
    @Operation(summary = "Criar (de forma idempotente) vhost, usuários, exchanges, filas, bindings, policy e streams")
    public ResultadoDto<PreparacaoDto> preparar() {
        return service.preparar();
    }

    @POST
    @Path("/recriar")
    @Operation(summary = "Apagar filas, streams, exchanges e policy do lab e preparar de novo")
    public ResultadoDto<PreparacaoDto> recriar() {
        return service.recriar();
    }

    @GET
    @Path("/credenciais")
    @Operation(summary = "Endereços, usuários e comandos de CLI prontos para copiar")
    public ResultadoDto<CredenciaisDto> credenciais() {
        return service.credenciais();
    }
}
