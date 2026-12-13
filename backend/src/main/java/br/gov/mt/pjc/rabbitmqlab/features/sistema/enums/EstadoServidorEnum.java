package br.gov.mt.pjc.rabbitmqlab.features.sistema.enums;

import lombok.Getter;

@Getter
public enum EstadoServidorEnum {
    ATIVO("3 nós em execução, sem alarmes, vhost lab preparado"),
    DEGRADADO("Cluster no ar, mas com nó parado, alarme de recurso ou o lab sem preparar"),
    INDISPONIVEL("A API de gerenciamento não respondeu em nenhum nó");

    private final String descricao;

    EstadoServidorEnum(String descricao) {
        this.descricao = descricao;
    }
}
