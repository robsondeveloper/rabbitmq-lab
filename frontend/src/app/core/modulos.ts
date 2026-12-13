/** Tipo visual de um módulo: corresponde à área do RabbitMQ que ele explora. */
export type TipoModulo =
  | 'sistema'
  | 'fila'
  | 'exchange'
  | 'rpc'
  | 'confiabilidade'
  | 'dlx'
  | 'quorum'
  | 'stream'
  | 'fluxo'
  | 'metricas'
  | 'api';

export type GrupoModulo =
  'Fundamentos' | 'Roteamento' | 'Confiabilidade' | 'Escala' | 'Ferramentas';

export interface ModuloLab {
  /** Rota do Angular ('' = início). */
  rota: string;
  titulo: string;
  tipo: TipoModulo;
  /** Endereço no RabbitMQ que o módulo mais usa (fila, exchange ou rota da API): aparece na navegação. */
  caminho: string;
  /** O que o aluno aprende ali, em uma frase. */
  aprende: string;
  grupo: GrupoModulo;
}

export const ROTULO_TIPO: Record<TipoModulo, string> = {
  sistema: 'SISTEMA',
  fila: 'FILA',
  exchange: 'EXCHANGE',
  rpc: 'RPC',
  confiabilidade: 'CONFIRMS',
  dlx: 'DLX',
  quorum: 'QUORUM',
  stream: 'STREAM',
  fluxo: 'FLUXO',
  metricas: 'MÉTRICAS',
  api: 'API',
};

export const GRUPOS: readonly GrupoModulo[] = [
  'Fundamentos',
  'Roteamento',
  'Confiabilidade',
  'Escala',
  'Ferramentas',
];

export const MODULOS: readonly ModuloLab[] = [
  {
    rota: '',
    titulo: 'Início e visão geral',
    tipo: 'sistema',
    caminho: '/api/overview · vhost lab',
    aprende:
      'Os três nós do cluster, o Khepri guardando os metadados e o que o lab declara no vhost lab.',
    grupo: 'Fundamentos',
  },
  {
    rota: 'filas',
    titulo: 'Filas e consumo',
    tipo: 'fila',
    caminho: 'lab.tarefas.emails',
    aprende: 'basic.get × basic.consume, ack/nack/reject e como o prefetch distribui o trabalho.',
    grupo: 'Fundamentos',
  },
  {
    rota: 'roteamento',
    titulo: 'Exchanges e roteamento',
    tipo: 'exchange',
    caminho: 'lab.pedidos · topic',
    aprende: 'Direct, fanout, topic e headers; mandatory, basic.return e a alternate exchange.',
    grupo: 'Roteamento',
  },
  {
    rota: 'rpc',
    titulo: 'Request/Reply',
    tipo: 'rpc',
    caminho: 'lab.frete.consultas',
    aprende:
      'reply_to + correlation_id, fila de resposta própria × Direct Reply-To e o timeout do cliente.',
    grupo: 'Roteamento',
  },
  {
    rota: 'confiabilidade',
    titulo: 'Confirmações e durabilidade',
    tipo: 'confiabilidade',
    caminho: 'lab.demo.* · confirm.select',
    aprende:
      'Fila durável + mensagem persistente + confirms + ack manual: o que some num reinício.',
    grupo: 'Confiabilidade',
  },
  {
    rota: 'dlx',
    titulo: 'TTL, DLX e retentativas',
    tipo: 'dlx',
    caminho: 'lab.pagamentos · lab.dlx',
    aprende: 'TTL, max-length, dead letter, fila de espera para retentar e o cabeçalho x-death.',
    grupo: 'Confiabilidade',
  },
  {
    rota: 'quorum',
    titulo: 'Quorum queues e cluster',
    tipo: 'quorum',
    caminho: 'lab.pedidos.quorum',
    aprende: 'Replicação por Raft nos três nós, eleição de líder e o que acontece sem maioria.',
    grupo: 'Escala',
  },
  {
    rota: 'streams',
    titulo: 'Streams',
    tipo: 'stream',
    caminho: 'lab.eventos · super stream',
    aprende: 'Um log dentro do RabbitMQ: ler não apaga, offsets, replay e partições.',
    grupo: 'Escala',
  },
  {
    rota: 'fluxo',
    titulo: 'Prioridades e controle de fluxo',
    tipo: 'fluxo',
    caminho: 'x-max-priority · connection.blocked',
    aprende: 'VIP furando a fila, consumer priority, single active consumer e o alarme de memória.',
    grupo: 'Escala',
  },
  {
    rota: 'observabilidade',
    titulo: 'Observabilidade',
    tipo: 'metricas',
    caminho: '/api/queues/lab · :15692/metrics',
    aprende: 'Ready × unacked durante uma carga e o mesmo número na API e no formato Prometheus.',
    grupo: 'Ferramentas',
  },
  {
    rota: 'console',
    titulo: 'Console',
    tipo: 'api',
    caminho: '/api/* · publicar/obter',
    aprende: 'Qualquer chamada à API de gerenciamento e publicar/obter como lab_app ou lab_leitor.',
    grupo: 'Ferramentas',
  },
];
