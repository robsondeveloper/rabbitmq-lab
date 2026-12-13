package br.gov.mt.pjc.rabbitmqlab.features.rpc.resources;

import br.gov.mt.pjc.rabbitmqlab.features.rpc.dtos.ConsultaFreteRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.rpc.dtos.ConsultasFreteDto;
import br.gov.mt.pjc.rabbitmqlab.features.rpc.services.RpcService;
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

@Path("/rpc")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Request/Reply", description = "Módulo 8: reply_to, correlation_id, fila de resposta própria e Direct Reply-To")
public class RpcResource {

    @Inject
    RpcService service;

    @Inject
    RegistroChamadas registro;

    @POST
    @Path("/consultar")
    @Operation(summary = "Consultas de frete: publish com reply_to/correlation_id e espera da resposta (timeout no cliente)")
    public ResultadoDto<ConsultasFreteDto> consultar(@Valid @NotNull(message = "Envie a consulta") ConsultaFreteRequestDto pedido) {
        return registro.resultado(service.consultar(pedido));
    }
}
