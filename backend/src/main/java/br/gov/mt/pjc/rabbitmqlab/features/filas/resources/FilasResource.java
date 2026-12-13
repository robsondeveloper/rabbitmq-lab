package br.gov.mt.pjc.rabbitmqlab.features.filas.resources;

import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.DeclaracaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.DeclaracaoRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.FilaRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.ObtencaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.ObtencaoRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.PublicacaoFilaRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.dtos.PurgaDto;
import br.gov.mt.pjc.rabbitmqlab.features.filas.services.FilasService;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.EstadoFilaDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.RemocaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/filas")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Filas e consumo", description = "Módulo 2: queue.declare, basic.publish pela default exchange, basic.get com ack/nack/reject")
public class FilasResource {

    @Inject
    FilasService service;

    @Inject
    RegistroChamadas registro;

    @GET
    @Path("/estado")
    @Operation(summary = "Estado da fila e dos consumidores (GET /api/queues/lab/<fila>)")
    public ResultadoDto<EstadoFilaDto> estado(@QueryParam("fila") @NotBlank(message = "Informe a fila (parâmetro fila)")
                                              @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String fila) {
        return registro.resultado(service.estado(fila));
    }

    @POST
    @Path("/declarar")
    @Operation(summary = "queue.declare com durable/exclusive/auto_delete (rabbitmqadmin declare queue)")
    public ResultadoDto<DeclaracaoDto> declarar(@Valid @NotNull(message = "Envie a fila a declarar") DeclaracaoRequestDto pedido) {
        return registro.resultado(service.declarar(pedido));
    }

    @POST
    @Path("/publicar")
    @Operation(summary = "N × basic.publish pela default exchange, com publisher confirms (rabbitmqadmin publish message)")
    public ResultadoDto<PublicacaoDto> publicar(@Valid @NotNull(message = "Envie a publicação") PublicacaoFilaRequestDto pedido) {
        return registro.resultado(service.publicar(pedido.fila(), pedido.quantidade(), pedido.prefixo()));
    }

    @POST
    @Path("/obter")
    @Operation(summary = "basic.get + basic.ack / basic.nack / basic.reject (rabbitmqadmin get messages)")
    public ResultadoDto<ObtencaoDto> obter(@Valid @NotNull(message = "Envie a fila e a ação") ObtencaoRequestDto pedido) {
        return registro.resultado(service.obter(pedido.fila(), pedido.acao()));
    }

    @POST
    @Path("/purgar")
    @Operation(summary = "queue.purge (rabbitmqadmin purge queue)")
    public ResultadoDto<PurgaDto> purgar(@Valid @NotNull(message = "Envie a fila") FilaRequestDto pedido) {
        return registro.resultado(service.purgar(pedido.fila()));
    }

    @DELETE
    @Path("/{nome}")
    @Operation(summary = "queue.delete de uma fila lab.* ou teste.* (rabbitmqadmin delete queue)")
    public ResultadoDto<RemocaoDto> apagar(@PathParam("nome") @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String nome) {
        return registro.resultado(service.apagar(nome));
    }
}
