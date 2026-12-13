package br.gov.mt.pjc.rabbitmqlab.features.fluxo.resources;

import br.gov.mt.pjc.rabbitmqlab.features.fluxo.dtos.AlarmesDto;
import br.gov.mt.pjc.rabbitmqlab.features.fluxo.dtos.ConsumoPrioridadeRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.fluxo.dtos.PrioridadeRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.fluxo.services.FluxoService;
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

@Path("/fluxo")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Prioridades e controle de fluxo", description = "Módulo 9: prioridade de mensagens, consumer priority, single active consumer e alarmes")
public class FluxoResource {

    @Inject
    FluxoService service;

    @Inject
    RegistroChamadas registro;

    @POST
    @Path("/prioridade/publicar")
    @Operation(summary = "Pedidos normais e VIP (priority 9) numa fila com prioridade")
    public ResultadoDto<PublicacaoDto> publicarPrioridade(@Valid @NotNull(message = "Envie a publicação") PrioridadeRequestDto pedido) {
        return registro.resultado(service.publicarPrioridade(pedido.fila(), pedido.normais(), pedido.vip()));
    }

    @POST
    @Path("/prioridade/consumir")
    @Operation(summary = "basic.get + basic.ack até esvaziar (máximo 50): a ordem mostra a prioridade")
    public ResultadoDto<ConsumoDto> consumirPrioridade(@Valid @NotNull(message = "Envie a fila") ConsumoPrioridadeRequestDto pedido) {
        return registro.resultado(service.consumirPrioridade(pedido.fila()));
    }

    @GET
    @Path("/alarmes")
    @Operation(summary = "Memória e alarmes por nó e o estado de connection.blocked das conexões do backend")
    public ResultadoDto<AlarmesDto> alarmes() {
        return registro.resultado(service.alarmes());
    }

    @POST
    @Path("/publicar-teste")
    @Operation(summary = "Uma publicação com confirmação (3 s) numa conexão própria; 503 com o alarme ligado")
    public ResultadoDto<PublicacaoDto> publicarTeste() {
        return registro.resultado(service.publicarTeste());
    }
}
