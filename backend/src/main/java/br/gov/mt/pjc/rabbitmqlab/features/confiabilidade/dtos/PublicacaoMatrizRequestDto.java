package br.gov.mt.pjc.rabbitmqlab.features.confiabilidade.dtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Quantas mensagens publicar em cada célula da matriz, com ou sem publisher confirms. */
public record PublicacaoMatrizRequestDto(@Min(value = 1, message = "Publique ao menos 1 mensagem por fila")
                                         @Max(value = 100, message = "Até 100 mensagens por fila") int quantidade,
                                         boolean confirmacoes) {
}
