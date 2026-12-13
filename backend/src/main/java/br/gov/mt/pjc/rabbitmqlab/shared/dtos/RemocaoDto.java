package br.gov.mt.pjc.rabbitmqlab.shared.dtos;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RemocaoDto {
    private String nome;
    private boolean removido;
}
