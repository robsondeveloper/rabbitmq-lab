package br.gov.mt.pjc.rabbitmqlab.features.streams.enums;

/** De onde começar a ler; ARMAZENADO = o offset gravado pelo consumidor nomeado + 1 (só no protocolo stream). */
public enum TipoOffsetEnum {
    FIRST, LAST, NEXT, OFFSET, TIMESTAMP, ARMAZENADO
}
