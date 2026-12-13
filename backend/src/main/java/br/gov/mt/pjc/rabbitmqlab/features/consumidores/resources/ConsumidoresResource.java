package br.gov.mt.pjc.rabbitmqlab.features.consumidores.resources;

import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.ConsumidorDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.ConsumidorRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.EventoConsumidorDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.services.ConsumidoresService;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.RemocaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import io.smallrye.mutiny.Multi;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestStreamElementType;

import java.util.List;

@Path("/consumidores")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Consumidores simulados", description = "Consumidores que rodam no backend (basic.consume/subscribe), com eventos por SSE")
public class ConsumidoresResource {

    private static final String SESSAO_OBRIGATORIA = "Informe a sessão (parâmetro sessao)";

    @Inject
    ConsumidoresService service;

    @Inject
    RegistroChamadas registro;

    @GET
    @Path("/eventos")
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @RestStreamElementType(MediaType.APPLICATION_JSON)
    @Operation(summary = "Fluxo SSE dos eventos dos consumidores da sessão (entregas, acks, paradas); fechar o fluxo para os consumidores")
    public Multi<EventoConsumidorDto> eventos(@QueryParam("sessao") @NotBlank(message = SESSAO_OBRIGATORIA)
                                              @Pattern(regexp = Padroes.SESSAO, message = Padroes.MENSAGEM_SESSAO) String sessao) {
        return service.eventos(sessao);
    }

    @POST
    @Operation(summary = "Iniciar um consumidor simulado (basic.qos + basic.consume, ou subscribe no modo STREAM)")
    public ResultadoDto<ConsumidorDto> iniciar(@Valid @NotNull(message = "Envie o consumidor") ConsumidorRequestDto pedido) {
        return registro.resultado(service.iniciar(pedido));
    }

    @GET
    @Operation(summary = "Consumidores da sessão com os contadores")
    public ResultadoDto<List<ConsumidorDto>> listar(@QueryParam("sessao") @NotBlank(message = SESSAO_OBRIGATORIA)
                                                    @Pattern(regexp = Padroes.SESSAO, message = Padroes.MENSAGEM_SESSAO) String sessao) {
        return registro.resultado(service.listar(sessao));
    }

    @DELETE
    @Path("/{nome}")
    @Operation(summary = "Parar um consumidor: basic.cancel, ou fechar o canal de repente com abrupto=true")
    public ResultadoDto<RemocaoDto> parar(@PathParam("nome") @Pattern(regexp = Padroes.CONSUMIDOR, message = Padroes.MENSAGEM_CONSUMIDOR) String nome,
                                          @QueryParam("sessao") @NotBlank(message = SESSAO_OBRIGATORIA)
                                          @Pattern(regexp = Padroes.SESSAO, message = Padroes.MENSAGEM_SESSAO) String sessao,
                                          @QueryParam("abrupto") @DefaultValue("false") boolean abrupto) {
        return registro.resultado(service.parar(sessao, nome, abrupto));
    }

    @DELETE
    @Operation(summary = "Parar todos os consumidores e o gerador de carga da sessão")
    public ResultadoDto<List<RemocaoDto>> pararTodos(@QueryParam("sessao") @NotBlank(message = SESSAO_OBRIGATORIA)
                                                     @Pattern(regexp = Padroes.SESSAO, message = Padroes.MENSAGEM_SESSAO) String sessao) {
        return registro.resultado(service.pararTodos(sessao));
    }
}
