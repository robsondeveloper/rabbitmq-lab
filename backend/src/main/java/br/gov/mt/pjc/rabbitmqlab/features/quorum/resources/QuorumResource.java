package br.gov.mt.pjc.rabbitmqlab.features.quorum.resources;

import br.gov.mt.pjc.rabbitmqlab.features.quorum.dtos.EstadoQuorumDto;
import br.gov.mt.pjc.rabbitmqlab.features.quorum.dtos.QuantidadeRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.quorum.services.QuorumService;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ConsumoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/quorum")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Quorum queues e cluster", description = "Módulo 6: réplicas Raft, líder, eleição e perda de quórum")
public class QuorumResource {

    @Inject
    QuorumService service;

    @Inject
    RegistroChamadas registro;

    @GET
    @Path("/estado")
    @Operation(summary = "Líder, membros online e nós (GET /api/queues/lab/lab.pedidos.quorum; rabbitmq-queues quorum_status)")
    public ResultadoDto<EstadoQuorumDto> estado() {
        return registro.resultado(service.estado());
    }

    @POST
    @Path("/publicar")
    @Operation(summary = "N × basic.publish persistente com confirmação (503 sem quórum)")
    public ResultadoDto<PublicacaoDto> publicar(@Valid @NotNull(message = "Envie a quantidade") QuantidadeRequestDto pedido) {
        return registro.resultado(service.publicar(pedido.quantidade()));
    }

    @POST
    @Path("/consumir")
    @Operation(summary = "basic.get + basic.ack até a quantidade")
    public ResultadoDto<ConsumoDto> consumir(@Valid @NotNull(message = "Envie a quantidade") QuantidadeRequestDto pedido) {
        return registro.resultado(service.consumir(pedido.quantidade()));
    }
}
