// Tipos do contrato da API do lab: espelho do docs/API.md (e dos DTOs do backend).
// O teste de acessibilidade usa respostas gravadas do backend real tipadas com estes tipos,
// o que também segura o contrato.

// ---------------------------------------------------------------------------------------------
// Envelope didático
// ---------------------------------------------------------------------------------------------

/**
 * AMQP = AMQP 0-9-1 (porta 5672, cliente amqp-client); STREAM = protocolo stream (5552);
 * GERENCIAMENTO = API HTTP de gerenciamento (15672); PROMETHEUS = métricas (15692, só na rede interna).
 */
export type AlvoChamada = 'AMQP' | 'STREAM' | 'GERENCIAMENTO' | 'PROMETHEUS';

export const ALVOS: readonly AlvoChamada[] = ['AMQP', 'STREAM', 'GERENCIAMENTO', 'PROMETHEUS'];

export interface Chamada {
  alvo: AlvoChamada;
  /** rabbitmqadmin (v2) / rabbitmqctl / rabbitmq-queues / curl / wget equivalente, ou "# sem equivalente na CLI: ...". */
  cli: string | null;
  /** Método AMQP (basic.publish), comando stream (publish), verbo HTTP ou "EVENTO" (algo que o broker enviou sozinho). */
  metodo: string;
  /** vhost/exchange/routing key, vhost//fila, nome do stream ou caminho HTTP. */
  caminho: string;
  /** HTTP: status; AMQP: 200 (ok) ou o reply-code do broker (312, 403, 404, 406...); STREAM: código do protocolo. */
  status: number | null;
  duracaoMs: number;
  /** "usuário lab_app", "usuário lab_admin", "broker (publisher confirms)"... */
  identidade: string | null;
  /** Propriedades e argumentos relevantes; os da resposta começam com "← ". Authorization vem mascarado. */
  cabecalhos: string[];
  corpo: string | null;
  resposta: string | null;
  erro: string | null;
}

export interface Resultado<T> {
  dados: T;
  chamadas: Chamada[];
  duracaoMs: number;
}

export interface Erro {
  status: number;
  mensagem: string;
  chamadas: Chamada[];
}

// ---------------------------------------------------------------------------------------------
// Tipos comuns
// ---------------------------------------------------------------------------------------------

export interface Remocao {
  nome: string;
  removido: boolean;
}

export interface Morte {
  fila: string;
  /** expired, rejected, maxlen ou delivery_limit. */
  motivo: string;
  contagem: number;
  exchange: string | null;
  routingKeys: string[];
  hora: string | null;
}

export interface Propriedades {
  contentType: string | null;
  deliveryMode: number | null;
  priority: number | null;
  expiration: string | null;
  messageId: string | null;
  correlationId: string | null;
  replyTo: string | null;
  timestamp: string | null;
  headers: Record<string, unknown>;
}

export interface Mensagem {
  corpo: string;
  exchange: string | null;
  routingKey: string | null;
  redelivered: boolean;
  deliveryTag: number | null;
  /** Só em streams. */
  offset: number | null;
  propriedades: Propriedades | null;
  mortes: Morte[];
  /** "rejected ×1 em lab.pagamentos; expired ×1 em lab.pagamentos.espera". */
  resumoMortes: string | null;
}

export interface Publicacao {
  destino: string;
  publicadas: number;
  confirmadas: number;
  nacks: number;
  /** basic.return (mandatory sem rota). */
  devolvidas: number;
}

export interface Consumo {
  fila: string;
  obtidas: number;
  restantes: number | null;
  corpos: string[];
  prioridades: (number | null)[];
}

export interface ConsumidorFila {
  tag: string;
  prefetch: number;
  ackManual: boolean;
  ativo: boolean;
  prioridade: number | null;
}

export interface EstadoFila {
  nome: string;
  /** classic, quorum ou stream. */
  tipo: string;
  duravel: boolean;
  exclusiva: boolean;
  autoDelete: boolean;
  argumentos: Record<string, unknown>;
  politica: string | null;
  mensagens: number;
  prontas: number;
  naoConfirmadas: number;
  lider: string | null;
  membros: string[];
  online: string[];
  /** single active consumer: a tag do consumidor ativo. */
  consumidorAtivo: string | null;
  consumidores: ConsumidorFila[];
}

// ---------------------------------------------------------------------------------------------
// Sistema
// ---------------------------------------------------------------------------------------------

export type EstadoSaude = 'ATIVO' | 'DEGRADADO' | 'INDISPONIVEL';

export interface Saude {
  estado: EstadoSaude;
  versao: string | null;
  latenciaMs: number;
  detalhe: string | null;
}

export interface No {
  nome: string;
  emExecucao: boolean;
  memoriaUsadaBytes: number;
  memoriaLimiteBytes: number;
  alarmeMemoria: boolean;
  discoLivreBytes: number;
  discoLimiteBytes: number;
  alarmeDisco: boolean;
  uptimeSegundos: number;
  processosErlang: number;
}

export interface Totais {
  filas: number;
  exchanges: number;
  conexoes: number;
  canais: number;
  consumidores: number;
  mensagens: number;
  prontas: number;
  naoConfirmadas: number;
}

export interface FilaResumo {
  nome: string;
  tipo: string;
  duravel: boolean;
  mensagens: number;
  prontas: number;
  naoConfirmadas: number;
  consumidores: number;
  no: string | null;
  membros: string[];
  politica: string | null;
  argumentos: Record<string, unknown>;
}

export interface ExchangeResumo {
  nome: string;
  tipo: string;
  duravel: boolean;
  argumentos: Record<string, unknown>;
}

export interface Conexao {
  nome: string;
  usuario: string;
  cliente: string | null;
  no: string;
  canais: number;
}

export interface Status {
  versao: string;
  erlang: string;
  cluster: string;
  armazenamentoMetadados: string;
  nos: No[];
  totais: Totais;
  filas: FilaResumo[];
  exchanges: ExchangeResumo[];
  conexoes: Conexao[];
  alarmes: string[];
}

export type SituacaoPasso = 'CRIADO' | 'JA_EXISTIA' | 'ATUALIZADO';

export interface PassoPreparacao {
  descricao: string;
  situacao: SituacaoPasso;
}

export interface Preparacao {
  passos: PassoPreparacao[];
}

export interface Endereco {
  nome: string;
  url: string;
}

export interface Usuario {
  nome: string;
  senha: string;
  papel: string;
  configure: string;
  write: string;
  read: string;
}

export interface Credenciais {
  enderecos: Endereco[];
  usuarios: Usuario[];
  observacao: string;
  comandos: string[];
}

// ---------------------------------------------------------------------------------------------
// Filas e consumo
// ---------------------------------------------------------------------------------------------

export type AcaoEntrega = 'ACK' | 'NACK_REQUEUE' | 'REJECT' | 'REJECT_REQUEUE';

export interface DeclaracaoRequest {
  nome: string;
  duravel: boolean;
  exclusiva: boolean;
  autoDelete: boolean;
}

export interface Declaracao {
  nome: string;
  mensagens: number;
  consumidores: number;
  existeAposFecharConexao: boolean;
}

export interface Obtencao {
  vazia: boolean;
  restantes: number | null;
  acao: string;
  mensagem: Mensagem | null;
}

export interface Purga {
  fila: string;
  removidas: number;
}

// ---------------------------------------------------------------------------------------------
// Consumidores simulados (SSE)
// ---------------------------------------------------------------------------------------------

export type ModoConsumidor =
  | 'ACK'
  | 'NACK_REQUEUE'
  | 'REJECT'
  | 'REJECT_REQUEUE'
  | 'AUTO_ACK'
  | 'RETENTAR'
  | 'FRETE'
  | 'STREAM';

export interface ConsumidorRequest {
  sessao: string;
  nome: string;
  fila: string;
  prefetch: number;
  atrasoMs: number;
  modo: ModoConsumidor;
  prioridade?: number | null;
  /** Só STREAM: first, last, next, offset:N ou timestamp:ISO. */
  offset?: string | null;
  /** Só RETENTAR. */
  maxTentativas?: number | null;
}

export interface Consumidor {
  nome: string;
  fila: string;
  modo: ModoConsumidor;
  prefetch: number;
  atrasoMs: number;
  prioridade: number | null;
  tag: string;
  recebidas: number;
  confirmadas: number;
  rejeitadas: number;
  pendentes: number;
}

export type TipoEvento =
  | 'INICIADO'
  | 'ENTREGA'
  | 'ACK'
  | 'NACK'
  | 'REJEICAO'
  | 'RESPOSTA'
  | 'REPUBLICADA'
  | 'PARADO'
  | 'CANCELADO_PELO_BROKER'
  | 'BLOQUEADO'
  | 'DESBLOQUEADO'
  | 'CARGA'
  | 'ERRO'
  | 'PING';

export interface EventoConsumidor {
  tipo: TipoEvento;
  consumidor: string | null;
  fila: string | null;
  hora: string;
  mensagem: Mensagem | null;
  detalhe: string | null;
  /** O que aconteceu no protocolo: vai para o terminal. */
  chamada: Chamada | null;
}

export interface Carga {
  ligado: boolean;
  porSegundo: number;
  fila: string;
  publicadas: number;
}

// ---------------------------------------------------------------------------------------------
// Roteamento
// ---------------------------------------------------------------------------------------------

export interface BindingTopologia {
  destino: string;
  tipoDestino: string;
  routingKey: string;
  argumentos: Record<string, unknown>;
  propertiesKey: string | null;
}

export interface ExchangeTopologia {
  nome: string;
  tipo: string;
  argumentos: Record<string, unknown>;
  bindings: BindingTopologia[];
}

export interface FilaTopologia {
  nome: string;
  mensagens: number;
}

export interface Topologia {
  exchanges: ExchangeTopologia[];
  filas: FilaTopologia[];
}

export interface RoteamentoRequest {
  exchange: string;
  routingKey: string;
  corpo: string;
  mandatory: boolean;
  cabecalhos?: Record<string, string>;
}

export interface Devolucao {
  codigo: number;
  texto: string;
}

export interface Entrega {
  fila: string;
  antes: number;
  depois: number;
  recebeu: boolean;
}

export interface Roteamento {
  exchange: string;
  routingKey: string;
  confirmada: boolean;
  devolvida: Devolucao | null;
  entregas: Entrega[];
  viaAlternateExchange: boolean;
}

export interface BindingRequest {
  exchange: string;
  fila: string;
  routingKey: string;
  argumentos?: Record<string, unknown>;
}

export interface ExchangeRequest {
  nome: string;
  tipo: string;
  alternateExchange?: string | null;
}

// ---------------------------------------------------------------------------------------------
// Confiabilidade
// ---------------------------------------------------------------------------------------------

export interface Celula {
  fila: string;
  filaDuravel: boolean;
  mensagemPersistente: boolean;
  existe: boolean;
  mensagens: number;
  no: string | null;
}

export interface Matriz {
  celulas: Celula[];
  uptimeNo1Segundos: number | null;
}

export interface PublicacaoMatriz {
  recriadas: string[];
  publicacoes: Publicacao[];
}

export type ModoInterrupcao = 'AUTO_ACK' | 'ACK_MANUAL';

export interface Interrupcao {
  modo: ModoInterrupcao;
  antes: number;
  entregues: number;
  processadas: number;
  perdidas: number;
  devolvidas: number;
  depois: number;
}

// ---------------------------------------------------------------------------------------------
// DLX
// ---------------------------------------------------------------------------------------------

export interface FilaDlx {
  nome: string;
  papel: string;
  tipo: string;
  argumentos: Record<string, unknown>;
  politica: string | null;
  prontas: number;
  naoConfirmadas: number;
  deliveryLimit: number | null;
}

export interface EstadoDlx {
  filas: FilaDlx[];
}

export interface PublicacaoDlxRequest {
  fila: string;
  quantidade: number;
  expiracaoMs?: number | null;
  corpo?: string | null;
}

// ---------------------------------------------------------------------------------------------
// Quorum
// ---------------------------------------------------------------------------------------------

export interface Membro {
  no: string;
  online: boolean;
  lider: boolean;
}

export interface NoQuorum {
  nome: string;
  emExecucao: boolean;
}

export interface EstadoQuorum {
  fila: string;
  lider: string | null;
  mensagens: number;
  temQuorum: boolean;
  estado: string | null;
  membros: Membro[];
  nos: NoQuorum[];
}

// ---------------------------------------------------------------------------------------------
// Streams
// ---------------------------------------------------------------------------------------------

export interface Stream {
  nome: string;
  mensagens: number;
  lider: string | null;
  membros: string[];
  argumentos: Record<string, unknown>;
}

export interface EstadoStreams {
  stream: Stream;
  particoes: Stream[];
}

export interface PublicacaoStream {
  destino: string;
  publicadas: number;
  confirmadas: number;
  particoes: Record<string, number>;
}

export type TipoOffset = 'FIRST' | 'LAST' | 'NEXT' | 'OFFSET' | 'TIMESTAMP' | 'ARMAZENADO';
export type ProtocoloLeitura = 'STREAM' | 'AMQP';

export interface LeituraStreamRequest {
  offset: TipoOffset;
  valor?: string | null;
  maximo: number;
  protocolo: ProtocoloLeitura;
  consumidor?: string | null;
  armazenar: boolean;
  superStream: boolean;
}

export interface EventoLido {
  offset: number | null;
  hora: string | null;
  corpo: string;
  particao: string | null;
}

export interface LeituraStream {
  mensagens: EventoLido[];
  offsetArmazenado: number | null;
  offsetInicial: number | null;
  offsetFinal: number | null;
}

// ---------------------------------------------------------------------------------------------
// Request/Reply
// ---------------------------------------------------------------------------------------------

export type ModoResposta = 'FILA_PROPRIA' | 'DIRECT_REPLY_TO';

export interface ConsultaFreteRequest {
  cep: string;
  pesoKg: number;
  modo: ModoResposta;
  quantidade: number;
  timeoutMs: number;
}

export interface ConsultaFrete {
  correlationId: string;
  replyTo: string;
  cep: string;
  valor: number | null;
  prazoDias: number | null;
  duracaoMs: number;
  timeout: boolean;
}

export interface ConsultasFrete {
  modo: ModoResposta;
  consultas: ConsultaFrete[];
}

// ---------------------------------------------------------------------------------------------
// Fluxo
// ---------------------------------------------------------------------------------------------

export const FILAS_PRIORIDADE = [
  'lab.pedidos.prioridade',
  'lab.pedidos.prioridade-quorum',
] as const;
export type FilaPrioridade = (typeof FILAS_PRIORIDADE)[number];

export interface NoAlarme {
  nome: string;
  memoriaUsadaBytes: number;
  memoriaLimiteBytes: number;
  alarmeMemoria: boolean;
  alarmeDisco: boolean;
}

export interface Alarmes {
  nos: NoAlarme[];
  conexaoBloqueada: boolean;
  motivo: string | null;
  desde: string | null;
}

// ---------------------------------------------------------------------------------------------
// Observabilidade
// ---------------------------------------------------------------------------------------------

export interface Taxas {
  publicacao: number;
  entrega: number;
  ack: number;
  redelivery: number;
}

export interface TotaisPainel {
  mensagens: number;
  prontas: number;
  naoConfirmadas: number;
}

export interface FilaPainel {
  nome: string;
  prontas: number;
  naoConfirmadas: number;
  consumidores: number;
  utilizacao: number | null;
  taxaPublicacao: number;
  taxaEntrega: number;
}

export interface Painel {
  taxas: Taxas;
  totais: TotaisPainel;
  filas: FilaPainel[];
}

export interface Comparacao {
  metrica: string;
  prometheus: number | null;
  api: number | null;
  campoApi: string;
}

export interface Metricas {
  caminho: string;
  totalLinhas: number;
  linhasFiltradas: number;
  linhas: string[];
  comparacao: Comparacao[];
  observacao: string | null;
}

// ---------------------------------------------------------------------------------------------
// Console
// ---------------------------------------------------------------------------------------------

export type OperacaoAmqp = 'PUBLICAR' | 'OBTER';

export interface ConsoleHttpRequest {
  metodo: string;
  caminho: string;
  corpo?: string | null;
}

export interface ConsoleAmqpRequest {
  operacao: OperacaoAmqp;
  usuario: 'lab_app' | 'lab_leitor';
  exchange?: string | null;
  routingKey?: string | null;
  fila?: string | null;
  corpo?: string | null;
}

export interface ConsoleResposta {
  status: number;
  resposta: string | null;
  tipoConteudo: string | null;
}
