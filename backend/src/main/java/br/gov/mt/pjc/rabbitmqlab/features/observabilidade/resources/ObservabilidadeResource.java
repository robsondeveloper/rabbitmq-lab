package br.gov.mt.pjc.rabbitmqlab.features.observabilidade.resources;

import br.gov.mt.pjc.rabbitmqlab.features.consumidores.dtos.CargaDto;
import br.gov.mt.pjc.rabbitmqlab.features.consumidores.services.ConsumidoresService;
import br.gov.mt.pjc.rabbitmqlab.features.observabilidade.dtos.CargaRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.observabilidade.dtos.MetricasDto;
import br.gov.mt.pjc.rabbitmqlab.features.observabilidade.dtos.PainelDto;
import br.gov.mt.pjc.rabbitmqlab.features.observabilidade.services.ObservabilidadeService;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/observabilidade")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "Observabilidade", description = "Módulo 10: taxas e contagens da API de gerenciamento e o endpoint Prometheus")
public class ObservabilidadeResource {

    @Inject
    ObservabilidadeService service;

    @Inject
    ConsumidoresService consumidores;

    @Inject
    RegistroChamadas registro;

    @GET
    @Path("/painel")
    @Operation(summary = "Taxas do cluster e números por fila (GET /api/overview e /api/queues/lab)")
    public ResultadoDto<PainelDto> painel() {
        return registro.resultado(service.painel());
    }

    @GET
    @Path("/prometheus")
    @Operation(summary = "Leitura crua de http://rabbitmq-1:15692 (/metrics ou /metrics/per-object) com filtro e comparação com a API")
    public ResultadoDto<MetricasDto> prometheus(@QueryParam("caminho") @DefaultValue("/metrics/per-object")
                                                @Pattern(regexp = "^/metrics(/per-object|/detailed\\?family=[a-z_]+)?$",
                                                        message = "Caminho: /metrics, /metrics/per-object ou /metrics/detailed?family=...") String caminho,
                                                @QueryParam("filtro") @Size(max = 120, message = "Filtro até 120 caracteres") String filtro) {
        return registro.resultado(service.prometheus(caminho, filtro));
    }

    @POST
    @Path("/carga")
    @Operation(summary = "Ligar/desligar o gerador de carga da sessão (para junto com a sessão)")
    public ResultadoDto<CargaDto> carga(@Valid @NotNull(message = "Envie a configuração da carga") CargaRequestDto pedido) {
        return registro.resultado(consumidores.carga(pedido.sessao(), pedido.ligado(), pedido.porSegundo(), pedido.fila()));
    }
}
