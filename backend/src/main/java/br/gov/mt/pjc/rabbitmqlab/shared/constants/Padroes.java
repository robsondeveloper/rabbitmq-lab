package br.gov.mt.pjc.rabbitmqlab.shared.constants;

/** Expressões regulares usadas na validação das entradas. */
public final class Padroes {

    private Padroes() {
    }

    /** Fila ou exchange do lab: lab.* ou teste.* (letras minúsculas, números, ponto, hífen e sublinhado). */
    public static final String RECURSO_LAB = "^(lab|teste)\\.[a-z0-9._-]{1,120}$";
    public static final String MENSAGEM_RECURSO_LAB = "Use um nome que comece com lab. ou teste. (minúsculas, números, ponto, hífen e sublinhado)";
    /** Exchange de destino de uma publicação: a default exchange ("") ou uma do lab. */
    public static final String EXCHANGE_PUBLICACAO = "^$|^(lab|teste)\\.[a-z0-9._-]{1,120}$";
    public static final String MENSAGEM_EXCHANGE_PUBLICACAO = "Exchange inválida: use \"\" (default exchange) ou um nome lab.* / teste.*";
    /** Routing key: até 255 bytes; sem caracteres de controle. */
    public static final String ROUTING_KEY = "^[^\\p{Cntrl}]{0,255}$";
    public static final String MENSAGEM_ROUTING_KEY = "Routing key inválida: até 255 caracteres, sem caracteres de controle";
    /** Binding key de topic: palavras separadas por ponto, com * e #. */
    public static final String BINDING_KEY = "^[^\\p{Cntrl}]{0,255}$";
    /** Tipo de exchange. */
    public static final String TIPO_EXCHANGE = "^(direct|fanout|topic|headers)$";
    public static final String MENSAGEM_TIPO_EXCHANGE = "Tipo inválido: direct, fanout, topic ou headers";
    /** Id de sessão de tela gerado pelo navegador. */
    public static final String SESSAO = "^[A-Za-z0-9-]{8,64}$";
    public static final String MENSAGEM_SESSAO = "Sessão inválida: 8 a 64 letras, números ou hífen";
    /** Nome de consumidor simulado. */
    public static final String CONSUMIDOR = "^[A-Za-z0-9._-]{1,40}$";
    public static final String MENSAGEM_CONSUMIDOR = "Nome inválido: até 40 letras, números, ponto, hífen ou sublinhado";
    /** Método HTTP do console. */
    public static final String METODO = "^(GET|POST|PUT|DELETE|HEAD)$";
    public static final String MENSAGEM_METODO = "Método inválido: GET, POST, PUT, DELETE ou HEAD";
}
