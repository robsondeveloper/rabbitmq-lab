package br.gov.mt.pjc.rabbitmqlab.features.roteamento.resources;

import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.BindingRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.ExchangeRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.RoteamentoDto;
import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.RoteamentoRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.roteamento.dtos.TopologiaDto;
import br.gov.mt.pjc.rabbitmqlab.features.roteamento.services.RoteamentoService;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.RemocaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/roteamento")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Exchanges e roteamento", description = "Módulo 3: direct, fanout, topic, headers, mandatory, basic.return e alternate exchange")
public class RoteamentoResource {

    @Inject
    RoteamentoService service;

    @Inject
    RegistroChamadas registro;

    @GET
    @Path("/topologia")
    @Operation(summary = "Exchanges do lab com bindings e filas (GET /api/exchanges/lab e /api/bindings/lab)")
    public ResultadoDto<TopologiaDto> topologia() {
        return registro.resultado(service.topologia());
    }

    @POST
    @Path("/publicar")
    @Operation(summary = "basic.publish numa exchange (com mandatory) e as filas que receberam (queue.declare passivo antes e depois)")
    public ResultadoDto<RoteamentoDto> publicar(@Valid @NotNull(message = "Envie a publicação") RoteamentoRequestDto pedido) {
        return registro.resultado(service.publicar(pedido));
    }

    @POST
    @Path("/bindings")
    @Operation(summary = "queue.bind (rabbitmqadmin declare binding)")
    public ResultadoDto<TopologiaDto.BindingDto> ligar(@Valid @NotNull(message = "Envie o binding") BindingRequestDto pedido) {
        return registro.resultado(service.ligar(pedido));
    }

    @POST
    @Path("/bindings/remover")
    @Operation(summary = "queue.unbind (rabbitmqadmin delete binding)")
    public ResultadoDto<RemocaoDto> desligar(@Valid @NotNull(message = "Envie o binding") BindingRequestDto pedido) {
        return registro.resultado(service.desligar(pedido));
    }

    @POST
    @Path("/exchanges")
    @Operation(summary = "exchange.declare (rabbitmqadmin declare exchange)")
    public ResultadoDto<TopologiaDto.ExchangeTopologiaDto> criarExchange(@Valid @NotNull(message = "Envie a exchange") ExchangeRequestDto pedido) {
        return registro.resultado(service.criarExchange(pedido));
    }

    @DELETE
    @Path("/exchanges/{nome}")
    @Operation(summary = "exchange.delete de uma exchange lab.* ou teste.* (rabbitmqadmin delete exchange)")
    public ResultadoDto<RemocaoDto> apagarExchange(@PathParam("nome") @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String nome) {
        return registro.resultado(service.apagarExchange(nome));
    }
}
