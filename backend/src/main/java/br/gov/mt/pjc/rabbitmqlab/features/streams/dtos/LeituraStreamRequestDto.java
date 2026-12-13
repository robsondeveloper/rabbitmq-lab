package br.gov.mt.pjc.rabbitmqlab.features.streams.dtos;

import br.gov.mt.pjc.rabbitmqlab.features.streams.enums.ProtocoloLeituraEnum;
import br.gov.mt.pjc.rabbitmqlab.features.streams.enums.TipoOffsetEnum;
import br.gov.mt.pjc.rabbitmqlab.shared.constants.Padroes;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Ler até {@code maximo} mensagens a partir de um offset. {@code valor}: número (OFFSET) ou ISO-8601 (TIMESTAMP).
 * {@code consumidor}: nome para query_offset/store_offset (protocolo stream).
 */
public record LeituraStreamRequestDto(@NotNull(message = "Informe o offset: FIRST, LAST, NEXT, OFFSET, TIMESTAMP ou ARMAZENADO") TipoOffsetEnum offset,
                                      @Size(max = 40, message = "Valor até 40 caracteres") String valor,
                                      @Min(value = 1, message = "Máximo de 1 a 500")
                                      @Max(value = 500, message = "Máximo de 1 a 500") int maximo,
                                      ProtocoloLeituraEnum protocolo,
                                      @Pattern(regexp = Padroes.CONSUMIDOR, message = Padroes.MENSAGEM_CONSUMIDOR) String consumidor,
                                      boolean armazenar,
                                      boolean superStream) {
}
