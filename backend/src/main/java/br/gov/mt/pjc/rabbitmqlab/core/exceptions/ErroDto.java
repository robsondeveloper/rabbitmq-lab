package br.gov.mt.pjc.rabbitmqlab.core.exceptions;

import br.gov.mt.pjc.rabbitmqlab.shared.dtos.ChamadaDto;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/** Corpo de erro: a mensagem e as chamadas feitas até o erro (o terminal mostra onde falhou). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ErroDto {
    private int status;
    private String mensagem;
    private List<ChamadaDto> chamadas;
}
