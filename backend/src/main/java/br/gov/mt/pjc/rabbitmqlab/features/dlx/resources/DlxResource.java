package br.gov.mt.pjc.rabbitmqlab.features.dlx.resources;

import br.gov.mt.pjc.rabbitmqlab.features.dlx.dtos.EstadoDlxDto;
import br.gov.mt.pjc.rabbitmqlab.features.dlx.dtos.PublicacaoDlxRequestDto;
import br.gov.mt.pjc.rabbitmqlab.features.dlx.services.DlxService;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.MensagemDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.PublicacaoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ResultadoDto;
import br.gov.mt.pjc.rabbitmqlab.shared.rabbitmq.RegistroChamadas;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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

import java.util.List;

@Path("/dlx")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@ApplicationScoped
@Tag(name = "TTL, DLX e retentativas", description = "Módulo 5: TTL, dead letter exchange, x-death, x-max-length, delivery-limit e fila de espera")
public class DlxResource {

    @Inject
    DlxService service;

    @Inject
    RegistroChamadas registro;

    @GET
    @Path("/estado")
    @Operation(summary = "Filas do módulo com argumentos, policy, contagens e delivery-limit")
    public ResultadoDto<EstadoDlxDto> estado() {
        return registro.resultado(service.estado());
    }

    @POST
    @Path("/publicar")
    @Operation(summary = "basic.publish pela default exchange com expiration (TTL por mensagem) opcional")
    public ResultadoDto<PublicacaoDto> publicar(@Valid @NotNull(message = "Envie a publicação") PublicacaoDlxRequestDto pedido) {
        return registro.resultado(service.publicar(pedido.fila(), pedido.quantidade(), pedido.expiracaoMs(), pedido.corpo()));
    }

    @GET
    @Path("/mensagens")
    @Operation(summary = "Espiar sem consumir, com o x-death interpretado (rabbitmqadmin get messages --ack-mode ack_requeue_true)")
    public ResultadoDto<List<MensagemDto>> mensagens(@QueryParam("fila") @NotBlank(message = "Informe a fila (parâmetro fila)")
                                                     @Pattern(regexp = Padroes.RECURSO_LAB, message = Padroes.MENSAGEM_RECURSO_LAB) String fila,
                                                     @QueryParam("quantidade") @DefaultValue("10")
                                                     @Min(value = 1, message = "quantidade de 1 a 50")
                                                     @Max(value = 50, message = "quantidade de 1 a 50") int quantidade) {
        return registro.resultado(service.mensagens(fila, quantidade));
    }
}
