package br.gov.mt.pjc.rabbitmqlab.features.streams.resources;

import br.gov.mt.pjc.rabbitmqlab.features.streams.dtos.EstadoStreamsDto;
import br.gov.mt.pjc.rabbitmqlab.features.streams.dtos.LeituraStreamDto;
import br.gov.mt.pjc.rabbitmqlab.features.streams.dtos.LeituraStreamRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.streams.dtos.PublicacaoStreamDto;
import br.gov.mt.pjc.rabbitmqlab.features.streams.dtos.PublicacaoStreamRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.streams.services.StreamsService;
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

@Path("/streams")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Streams", description = "Módulo 7: log append-only, leitura por offset, offset armazenado e super stream")
public class StreamsResource {

    @Inject
    StreamsService service;

    @Inject
    RegistroChamadas registro;

    @GET
    @Path("/estado")
    @Operation(summary = "Stream lab.eventos e partições do super stream (rabbitmq-streams stream_status)")
    public ResultadoDto<EstadoStreamsDto> estado() {
        return registro.resultado(service.estado());
    }

    @POST
    @Path("/publicar")
    @Operation(summary = "Producer do protocolo stream (publish com confirmação), no stream ou no super stream")
    public ResultadoDto<PublicacaoStreamDto> publicar(@Valid @NotNull(message = "Envie a quantidade") PublicacaoStreamRequestDto pedido) {
        return registro.resultado(service.publicar(pedido.quantidade(), pedido.superStream()));
    }

    @POST
    @Path("/ler")
    @Operation(summary = "Ler a partir de um offset (subscribe; ou basic.consume com x-stream-offset) — ler não apaga")
    public ResultadoDto<LeituraStreamDto> ler(@Valid @NotNull(message = "Envie o offset") LeituraStreamRequestDto pedido) {
        return registro.resultado(service.ler(pedido));
    }
}
