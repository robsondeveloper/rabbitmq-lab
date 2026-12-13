package br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.resources;

import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos.InterrupcaoDto;
import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos.InterrupcaoRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos.MatrizDto;
import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos.PublicacaoMatrizDto;
import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos.PublicacaoMatrizRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.services.ConfiabilidadeService;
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

@Path("/confiabilidade")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Confirmações e durabilidade", description = "Módulo 4: fila durável × mensagem persistente, publisher confirms, ack manual × auto-ack")
public class ConfiabilidadeResource {

    @Inject
    ConfiabilidadeService service;

    @Inject
    RegistroChamadas registro;

    @GET
    @Path("/matriz")
    @Operation(summary = "As 4 filas lab.demo.* contadas com queue.declare passivo e o uptime do nó 1")
    public ResultadoDto<MatrizDto> matriz() {
        return registro.resultado(service.matriz());
    }

    @POST
    @Path("/publicar")
    @Operation(summary = "Recriar as filas que sumiram e publicar com delivery_mode 1 ou 2 em cada célula (confirm.select)")
    public ResultadoDto<PublicacaoMatrizDto> publicar(@Valid @NotNull(message = "Envie a quantidade") PublicacaoMatrizRequestDto pedido) {
        return registro.resultado(service.publicar(pedido.quantidade(), pedido.confirmacoes()));
    }

    @POST
    @Path("/interromper")
    @Operation(summary = "Consumir com auto-ack ou ack manual, processar N e fechar o canal de repente")
    public ResultadoDto<InterrupcaoDto> interromper(@Valid @NotNull(message = "Envie o modo") InterrupcaoRequestDto pedido) {
        return registro.resultado(service.interromper(pedido.modo(), pedido.processar()));
    }
}
