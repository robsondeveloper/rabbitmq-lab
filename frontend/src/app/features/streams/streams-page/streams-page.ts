import { Component, computed, inject, signal } from '@angular/core';
import { ConsumidoresSessao } from '../../../core/api/consumidores-sessao';
import {
  EstadoStreams,
  EventoConsumidor,
  EventoLido,
  LeituraStream,
  LeituraStreamRequest,
  ProtocoloLeitura,
  PublicacaoStream,
  TipoOffset,
} from '../../../core/api/modelos';
import { mensagemDeErro } from '../../../core/util/erros';
import { marcadoDe, numeroDe, valorDe } from '../../../core/util/eventos-dom';
import { formatarBytes, formatarData } from '../../../core/util/formatos';
import { BotaoCopiar } from '../../../shared/ui/botao-copiar/botao-copiar';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { StreamsApi } from '../streams-api';

export const STREAM_LAB = 'lab.eventos';
export const SUPER_STREAM_LAB = 'lab.eventos-particionados';

/** Os campos do formulário de leitura, como o aluno os preencheu. */
export interface FormLeitura {
  offset: TipoOffset;
  valor: string;
  maximo: number;
  protocolo: ProtocoloLeitura;
  consumidor: string;
  armazenar: boolean;
  superStream: boolean;
}

export const TIPOS_OFFSET: readonly { valor: TipoOffset; rotulo: string; explicacao: string }[] = [
  { valor: 'FIRST', rotulo: 'FIRST', explicacao: 'Do primeiro evento ainda retido.' },
  {
    valor: 'LAST',
    rotulo: 'LAST',
    explicacao: 'Do último chunk gravado (os eventos mais recentes).',
  },
  { valor: 'NEXT', rotulo: 'NEXT', explicacao: 'Só o que chegar depois de conectar.' },
  { valor: 'OFFSET', rotulo: 'OFFSET (valor)', explicacao: 'De um offset numérico exato.' },
  {
    valor: 'TIMESTAMP',
    rotulo: 'TIMESTAMP (valor ISO)',
    explicacao: 'Do primeiro chunk gravado a partir de uma hora.',
  },
  {
    valor: 'ARMAZENADO',
    rotulo: 'ARMAZENADO',
    explicacao: 'De onde o consumidor nomeado parou (query_offset + 1). Só no protocolo stream.',
  },
];

/** Tipos de offset que exigem o campo "valor". */
export function offsetExigeValor(tipo: TipoOffset): boolean {
  return tipo === 'OFFSET' || tipo === 'TIMESTAMP';
}

/**
 * Confere o formulário antes de chamar o backend. Devolve a frase do problema ou null.
 * ARMAZENADO + AMQP NÃO é barrado aqui de propósito: o backend responde 400 e a tela mostra o porquê.
 */
export function validarLeitura(form: FormLeitura): string | null {
  const valor = form.valor.trim();
  if (form.offset === 'OFFSET' && !/^\d+$/.test(valor)) {
    return 'Informe um offset numérico (0, 1, 2...).';
  }
  if (form.offset === 'TIMESTAMP' && (!valor || Number.isNaN(Date.parse(valor)))) {
    return 'Informe uma data/hora ISO-8601, ex.: 2026-12-13T15:04:05Z.';
  }
  if (form.offset === 'ARMAZENADO' && !form.consumidor.trim()) {
    return 'O offset armazenado pertence a um consumidor nomeado: preencha o nome do consumidor.';
  }
  if (form.consumidor.trim() && !/^[A-Za-z0-9._-]{1,40}$/.test(form.consumidor.trim())) {
    return 'Nome do consumidor: até 40 letras, números, ponto, hífen ou sublinhado.';
  }
  if (!Number.isInteger(form.maximo) || form.maximo < 1 || form.maximo > 500) {
    return 'Máximo entre 1 e 500.';
  }
  return null;
}

/** Monta o corpo de POST /v1/streams/ler a partir do formulário. */
export function montarLeitura(form: FormLeitura): LeituraStreamRequest {
  const consumidor = form.consumidor.trim() || null;
  return {
    offset: form.offset,
    valor: offsetExigeValor(form.offset) ? form.valor.trim() || null : null,
    maximo: form.maximo,
    protocolo: form.protocolo,
    consumidor,
    armazenar: consumidor !== null && (form.armazenar || form.offset === 'ARMAZENADO'),
    superStream: form.superStream,
  };
}

export interface GrupoParticao {
  particao: string;
  quantidade: number;
  offsets: number[];
}

/** Agrupa as mensagens lidas por partição (stream simples = um grupo com o nome do stream). */
export function agruparPorParticao(
  mensagens: readonly EventoLido[],
  padrao = STREAM_LAB,
): GrupoParticao[] {
  const grupos = new Map<string, GrupoParticao>();
  for (const m of mensagens) {
    const nome = m.particao ?? padrao;
    const grupo = grupos.get(nome) ?? { particao: nome, quantidade: 0, offsets: [] };
    grupo.quantidade++;
    if (m.offset !== null) grupo.offsets.push(m.offset);
    grupos.set(nome, grupo);
  }
  return [...grupos.values()].sort((a, b) => a.particao.localeCompare(b.particao));
}

export interface FatiaParticao {
  nome: string;
  quantidade: number;
  /** 0 a 100, uma casa decimal. */
  percentual: number;
}

/** Distribuição de uma publicação no super stream, ordenada pelo nome da partição. */
export function distribuicaoParticoes(particoes: Record<string, number>): FatiaParticao[] {
  const total = Object.values(particoes).reduce((s, n) => s + n, 0);
  return Object.entries(particoes)
    .map(([nome, quantidade]) => ({
      nome,
      quantidade,
      percentual: total ? Math.round((quantidade / total) * 1000) / 10 : 0,
    }))
    .sort((a, b) => a.nome.localeCompare(b.nome));
}

/** Offsets de uma leitura (para comparar duas leituras do mesmo ponto). */
export function offsetsLidos(leitura: LeituraStream): (number | null)[] {
  return leitura.mensagens.map((m) => m.offset);
}

/** Duas leituras viram os mesmos eventos? (ler de novo de FIRST devolve os mesmos offsets: ler não apaga). */
export function mesmasLeituras(a: LeituraStream, b: LeituraStream): boolean {
  const oa = offsetsLidos(a);
  const ob = offsetsLidos(b);
  return oa.length > 0 && oa.length === ob.length && oa.every((o, i) => o === ob[i]);
}

/** Hora sugerida para reler por TIMESTAMP: a do evento do meio da última leitura (que tenha hora). */
export function timestampSugerido(mensagens: readonly EventoLido[]): string | null {
  const comHora = mensagens.filter((m) => m.hora);
  if (!comHora.length) return null;
  return comHora[Math.floor(comHora.length / 2)].hora;
}

/** Offset do consumidor contínuo (modo STREAM de /v1/consumidores): first, last, next, offset:N, timestamp:ISO. */
export function offsetConsumidor(tipo: TipoOffset, valor = ''): string {
  switch (tipo) {
    case 'OFFSET':
      return `offset:${valor.trim()}`;
    case 'TIMESTAMP':
      return `timestamp:${valor.trim()}`;
    case 'ARMAZENADO':
      return 'next';
    default:
      return tipo.toLowerCase();
  }
}

/** Entregas recebidas por um consumidor contínuo, na ordem de chegada. */
export function entregasDe(eventos: readonly EventoConsumidor[], consumidor: string) {
  return eventos.filter((e) => e.tipo === 'ENTREGA' && e.consumidor === consumidor);
}

const CONSUMIDOR_CONTINUO = 'leitor-continuo';

@Component({
  selector: 'app-streams-page',
  imports: [PaginaCabecalho, TabelaEndpoints, BotaoCopiar],
  providers: [ConsumidoresSessao],
  templateUrl: './streams-page.html',
  styleUrl: './streams-page.scss',
  host: { class: 'pagina', 'data-tipo': 'stream' },
})
export class StreamsPage {
  private readonly api = inject(StreamsApi);
  protected readonly sessao = inject(ConsumidoresSessao);

  protected readonly valorDe = valorDe;
  protected readonly numeroDe = numeroDe;
  protected readonly marcadoDe = marcadoDe;
  protected readonly formatarData = formatarData;
  protected readonly formatarBytes = formatarBytes;
  protected readonly tiposOffset = TIPOS_OFFSET;
  protected readonly offsetExigeValor = offsetExigeValor;
  protected readonly nomeContinuo = CONSUMIDOR_CONTINUO;

  // Estado
  protected readonly estado = signal<EstadoStreams | null>(null);
  protected readonly carregandoEstado = signal(false);
  protected readonly erroEstado = signal<string | null>(null);
  protected readonly retencao = computed(() => {
    const args = this.estado()?.stream.argumentos ?? {};
    const bytes = args['x-max-length-bytes'];
    return {
      idade: args['x-max-age'] !== undefined ? String(args['x-max-age']) : '—',
      bytes: typeof bytes === 'number' ? formatarBytes(bytes) : bytes ? String(bytes) : '—',
      segmento:
        typeof args['x-stream-max-segment-size-bytes'] === 'number'
          ? formatarBytes(args['x-stream-max-segment-size-bytes'] as number)
          : '—',
    };
  });
  protected readonly argumentos = computed(() =>
    Object.entries(this.estado()?.stream.argumentos ?? {}).map(([chave, valor]) => ({
      chave,
      valor: String(valor),
    })),
  );

  // Publicação
  protected readonly quantidade = signal(50);
  protected readonly publicando = signal(false);
  protected readonly publicacao = signal<PublicacaoStream | null>(null);
  protected readonly erroPublicacao = signal<string | null>(null);
  protected readonly distribuicao = computed(() =>
    distribuicaoParticoes(this.publicacao()?.particoes ?? {}),
  );

  // Leitura
  protected readonly form = signal<FormLeitura>({
    offset: 'FIRST',
    valor: '',
    maximo: 50,
    protocolo: 'STREAM',
    consumidor: '',
    armazenar: false,
    superStream: false,
  });
  protected readonly lendo = signal(false);
  protected readonly leitura = signal<LeituraStream | null>(null);
  protected readonly pedidoLido = signal<LeituraStreamRequest | null>(null);
  protected readonly erroLeitura = signal<string | null>(null);
  protected readonly grupos = computed(() => agruparPorParticao(this.leitura()?.mensagens ?? []));
  protected readonly sugestaoTimestamp = computed(() =>
    timestampSugerido(this.leitura()?.mensagens ?? []),
  );

  // Ler duas vezes
  protected readonly releituras = signal<[LeituraStream, LeituraStream] | null>(null);
  protected readonly relendo = signal(false);
  protected readonly erroReleitura = signal<string | null>(null);
  protected readonly iguais = computed(() => {
    const r = this.releituras();
    return r ? mesmasLeituras(r[0], r[1]) : false;
  });

  // Consumidor contínuo
  protected readonly offsetContinuo = signal<'first' | 'last' | 'next'>('next');
  protected readonly erroContinuo = signal<string | null>(null);
  protected readonly iniciandoContinuo = signal(false);
  protected readonly continuoAtivo = computed(() =>
    this.sessao.consumidores().some((c) => c.nome === CONSUMIDOR_CONTINUO),
  );
  protected readonly entregasContinuo = computed(() =>
    entregasDe(this.sessao.eventos(), CONSUMIDOR_CONTINUO).slice(-50),
  );

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'GET /api/queues/lab (x-queue-type=stream)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-streams stream_status lab.eventos --vhost lab',
      descricao: 'Mensagens, líder, réplicas e argumentos de retenção do stream.',
    },
    {
      endpoint: 'publish (protocolo stream)',
      cli: "docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --routing-key lab.eventos --payload 'evento'",
      descricao:
        'Producer com confirmação. Aproximado na CLI: o rabbitmqadmin publica pela API HTTP (AMQP por dentro).',
    },
    {
      endpoint: 'subscribe + OffsetSpecification',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-streams list_stream_consumers --vhost lab',
      descricao:
        'Consumidor do protocolo stream a partir de first, last, next, offset(n) ou timestamp.',
    },
    {
      endpoint: 'basic.qos + basic.consume (x-stream-offset)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list consumers',
      descricao:
        'O mesmo stream lido por AMQP: prefetch obrigatório e ack manual; o cliente guarda a posição.',
    },
    {
      endpoint: 'query_offset / store_offset',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-streams list_stream_tracking lab.eventos --vhost lab',
      descricao:
        'Offset gravado no próprio stream por consumidor nomeado (só no protocolo stream).',
    },
    {
      endpoint: 'super stream (3 partições)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-streams add_super_stream lab.eventos-particionados --partitions 3 --vhost lab',
      descricao:
        'Um stream lógico em 3 streams; o producer escolhe a partição pelo hash do id do pedido.',
    },
  ];

  constructor() {
    this.carregarEstado();
  }

  protected carregarEstado(silencioso = false): void {
    this.carregandoEstado.set(true);
    if (!silencioso) this.erroEstado.set(null);
    this.api.estado(silencioso).subscribe({
      next: (r) => {
        this.estado.set(r.dados);
        this.erroEstado.set(null);
        this.carregandoEstado.set(false);
      },
      error: (e) => {
        this.erroEstado.set(mensagemDeErro(e));
        this.carregandoEstado.set(false);
      },
    });
  }

  protected publicar(superStream: boolean, quantidade = this.quantidade()): void {
    this.publicando.set(true);
    this.erroPublicacao.set(null);
    this.api.publicar(quantidade, superStream).subscribe({
      next: (r) => {
        this.publicacao.set(r.dados);
        this.publicando.set(false);
        this.carregarEstado(true);
      },
      error: (e) => {
        this.publicacao.set(null);
        this.erroPublicacao.set(mensagemDeErro(e));
        this.publicando.set(false);
      },
    });
  }

  protected alterarForm<K extends keyof FormLeitura>(campo: K, valor: FormLeitura[K]): void {
    this.form.update((f) => ({ ...f, [campo]: valor }));
  }

  protected usarTimestampSugerido(): void {
    const hora = this.sugestaoTimestamp();
    if (!hora) return;
    this.form.update((f) => ({ ...f, offset: 'TIMESTAMP', valor: hora }));
  }

  protected ler(): void {
    const form = this.form();
    const problema = validarLeitura(form);
    if (problema) {
      this.erroLeitura.set(problema);
      return;
    }
    const pedido = montarLeitura(form);
    this.lendo.set(true);
    this.erroLeitura.set(null);
    this.api.ler(pedido).subscribe({
      next: (r) => {
        this.leitura.set(r.dados);
        this.pedidoLido.set(pedido);
        this.lendo.set(false);
      },
      error: (e) => {
        this.leitura.set(null);
        this.erroLeitura.set(mensagemDeErro(e));
        this.lendo.set(false);
      },
    });
  }

  protected lerDuasVezes(): void {
    const pedido: LeituraStreamRequest = {
      offset: 'FIRST',
      valor: null,
      maximo: 10,
      protocolo: 'STREAM',
      consumidor: null,
      armazenar: false,
      superStream: false,
    };
    this.relendo.set(true);
    this.erroReleitura.set(null);
    this.releituras.set(null);
    this.api.ler(pedido).subscribe({
      next: (primeira) =>
        this.api.ler(pedido).subscribe({
          next: (segunda) => {
            this.releituras.set([primeira.dados, segunda.dados]);
            this.relendo.set(false);
          },
          error: (e) => this.falhaReleitura(e),
        }),
      error: (e) => this.falhaReleitura(e),
    });
  }

  private falhaReleitura(erro: unknown): void {
    this.erroReleitura.set(mensagemDeErro(erro));
    this.relendo.set(false);
  }

  protected abrirContinuo(): void {
    this.iniciandoContinuo.set(true);
    this.erroContinuo.set(null);
    this.sessao
      .iniciar({
        nome: CONSUMIDOR_CONTINUO,
        fila: STREAM_LAB,
        prefetch: 100,
        atrasoMs: 0,
        modo: 'STREAM',
        offset: this.offsetContinuo(),
      })
      .subscribe({
        next: () => this.iniciandoContinuo.set(false),
        error: (e) => {
          this.erroContinuo.set(mensagemDeErro(e));
          this.iniciandoContinuo.set(false);
        },
      });
  }

  protected pararContinuo(): void {
    this.erroContinuo.set(null);
    this.sessao.parar(CONSUMIDOR_CONTINUO).subscribe({
      error: (e) => this.erroContinuo.set(mensagemDeErro(e)),
    });
  }

  protected escolherOffsetContinuo(evento: Event): void {
    const valor = valorDe(evento);
    if (valor === 'first' || valor === 'last' || valor === 'next') this.offsetContinuo.set(valor);
  }

  protected escolherOffset(evento: Event): void {
    this.alterarForm('offset', valorDe(evento) as TipoOffset);
  }

  protected escolherProtocolo(evento: Event): void {
    this.alterarForm('protocolo', valorDe(evento) as ProtocoloLeitura);
  }
}
