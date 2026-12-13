package br.gov.mt.pjc.rabbitmqlab.features.sistema.enums;

import lombok.Getter;

@Getter
public enum SituacaoPassoEnum {
    CRIADO("Criado agora"),
    JA_EXISTIA("Já existia, nada a fazer"),
    ATUALIZADO("Existia e foi atualizado");

    private final String descricao;

    SituacaoPassoEnum(String descricao) {
        this.descricao = descricao;
    }
}
