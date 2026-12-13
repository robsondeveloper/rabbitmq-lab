package br.gov.mt.pjc.rabbitmqlab.features.rpc.dtos;

import br.gov.mt.pjc.rabbitmqlab.features.rpc.enums.ModoRespostaEnum;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Consultas de frete pelo padrão request/reply. */
public record ConsultaFreteRequestDto(@NotBlank(message = "Informe o CEP")
                                      @Pattern(regexp = "^\\d{5}-?\\d{3}$", message = "CEP no formato 00000-000") String cep,
                                      @DecimalMin(value = "0.1", message = "Peso de 0,1 a 1000 kg")
                                      @DecimalMax(value = "1000", message = "Peso de 0,1 a 1000 kg") double pesoKg,
                                      @NotNull(message = "Informe o modo: FILA_PROPRIA ou DIRECT_REPLY_TO") ModoRespostaEnum modo,
                                      @Min(value = 1, message = "De 1 a 20 consultas")
                                      @Max(value = 20, message = "De 1 a 20 consultas") int quantidade,
                                      @Min(value = 100, message = "Timeout de 100 a 30000 ms")
                                      @Max(value = 30_000, message = "Timeout de 100 a 30000 ms") int timeoutMs) {
}
