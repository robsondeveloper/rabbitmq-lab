import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { ConsumidoresSessao } from '../../../core/api/consumidores-sessao';
import { Carga, Comparacao, FilaPainel, Metricas, Painel } from '../../../core/api/modelos';
import { mensagemDeErro } from '../../../core/util/erros';
import { marcadoDe, numeroDe, valorDe } from '../../../core/util/eventos-dom';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { CaminhoPrometheus, ObservabilidadeApi } from '../observabilidade-api';

export const FILA_CARGA_PADRAO = 'lab.tarefas.emails';
export const CONSUMIDOR_LENTO = 'consumidor-lento';
const INTERVALO_PAINEL_MS = 3000;
const LIMITE_AMOSTRAS = 40;

export interface Amostra {
  /** Date.now() da coleta. */
  em: number;
  prontas: number;
  naoConfirmadas: number;
}

export type Tendencia = 'crescendo' | 'estavel' | 'caindo' | 'sem dados';

/** Variação de prontas e não confirmadas entre a primeira e a última amostra. */
export function variacao(amostras: readonly Amostra[]): {
  prontas: number;
  naoConfirmadas: number;
  segundos: number;
} {
  if (amostras.length < 2) return { prontas: 0, naoConfirmadas: 0, segundos: 0 };
  const a = amostras[0];
  const b = amostras[amostras.length - 1];
  return {
    prontas: b.prontas - a.prontas,
    naoConfirmadas: b.naoConfirmadas - a.naoConfirmadas,
    segundos: Math.round((b.em - a.em) / 1000),
  };
}

/** A fila está crescendo (produtor mais rápido que o consumidor), estável ou esvaziando? */
export function tendencia(amostras: readonly Amostra[]): Tendencia {
  if (amostras.length < 2) return 'sem dados';
  const v = variacao(amostras);
  const total = v.prontas + v.naoConfirmadas;
  if (total > 0) return 'crescendo';
  if (total < 0) return 'caindo';
  return 'estavel';
}

/** Acrescenta uma amostra mantendo só as `limite` mais recentes. */
export function acrescentarAmostra(
  amostras: readonly Amostra[],
  nova: Amostra,
  limite = LIMITE_AMOSTRAS,
): Amostra[] {
  return [...amostras, nova].slice(-limite);
}

/** Filas do painel, opcionalmente só as que têm mensagens ou consumidores (a escolhida sempre aparece). */
export function filtrarFilas(
  filas: readonly FilaPainel[],
  soAtivas: boolean,
  sempre: string | null = null,
): FilaPainel[] {
  if (!soAtivas) return [...filas];
  return filas.filter(
    (f) => f.nome === sempre || f.prontas + f.naoConfirmadas > 0 || f.consumidores > 0,
  );
}

/** Utilização do consumidor em % (0,12 → "12%"); null → "—". */
export function formatarUtilizacao(utilizacao: number | null): string {
  if (utilizacao === null || utilizacao === undefined) return '—';
  return `${Math.round(utilizacao * 100)}%`;
}

/** Taxa em mensagens/s com uma casa ("20,0/s"). */
export function formatarTaxa(taxa: number): string {
  return `${taxa.toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })}/s`;
}

/**
 * Filtra as linhas cruas do Prometheus no navegador: `termo` (sem diferenciar maiúsculas) e, se
 * `semComentarios`, tira as linhas `# HELP` / `# TYPE`.
 */
export function filtrarLinhas(
  linhas: readonly string[],
  termo: string,
  semComentarios: boolean,
): string[] {
  const t = termo.trim().toLowerCase();
  return linhas.filter(
    (l) => (!semComentarios || !l.startsWith('#')) && (!t || l.toLowerCase().includes(t)),
  );
}

export type SituacaoComparacao = 'igual' | 'diferente' | 'sem dado';

/** Os dois lados batem? (a API atualiza a cada 5 s, então diferenças pequenas são esperadas durante uma carga). */
export function compararMetrica(c: Pick<Comparacao, 'prometheus' | 'api'>): SituacaoComparacao {
  if (c.prometheus === null || c.api === null) return 'sem dado';
  return Math.abs(c.prometheus - c.api) < 1e-9 ? 'igual' : 'diferente';
}

@Component({
  selector: 'app-observabilidade-page',
  imports: [PaginaCabecalho, TabelaEndpoints],
  providers: [ConsumidoresSessao],
  templateUrl: './observabilidade-page.html',
  styleUrl: './observabilidade-page.scss',
  host: { class: 'pagina', 'data-tipo': 'metricas' },
})
export class ObservabilidadePage {
  private readonly api = inject(ObservabilidadeApi);
  protected readonly sessao = inject(ConsumidoresSessao);

  protected readonly valorDe = valorDe;
  protected readonly numeroDe = numeroDe;
  protected readonly marcadoDe = marcadoDe;
  protected readonly formatarUtilizacao = formatarUtilizacao;
  protected readonly formatarTaxa = formatarTaxa;
  protected readonly compararMetrica = compararMetrica;
  protected readonly nomeLento = CONSUMIDOR_LENTO;

  // Painel
  protected readonly painel = signal<Painel | null>(null);
  protected readonly erroPainel = signal<string | null>(null);
  protected readonly carregandoPainel = signal(false);
  protected readonly automatico = signal(true);
  protected readonly soAtivas = signal(true);
  protected readonly amostras = signal<Amostra[]>([]);
  protected readonly filasVisiveis = computed(() =>
    filtrarFilas(this.painel()?.filas ?? [], this.soAtivas(), this.fila()),
  );
  protected readonly nomesFilas = computed(() => {
    const nomes = (this.painel()?.filas ?? []).map((f) => f.nome);
    return nomes.includes(this.fila()) ? nomes : [this.fila(), ...nomes];
  });
  protected readonly filaEscolhida = computed(
    () => this.painel()?.filas.find((f) => f.nome === this.fila()) ?? null,
  );
  protected readonly variacao = computed(() => variacao(this.amostras()));
  protected readonly tendencia = computed(() => tendencia(this.amostras()));

  // Carga e consumidor lento
  protected readonly fila = signal(FILA_CARGA_PADRAO);
  protected readonly porSegundo = signal(20);
  protected readonly atrasoMs = signal(2000);
  protected readonly prefetch = signal(5);
  protected readonly carga = signal<Carga | null>(null);
  protected readonly erroCarga = signal<string | null>(null);
  protected readonly alterandoCarga = signal(false);
  protected readonly iniciandoLento = signal(false);
  protected readonly lento = computed(
    () => this.sessao.consumidores().find((c) => c.nome === CONSUMIDOR_LENTO) ?? null,
  );
  protected readonly cargaLigada = computed(() => !!this.carga()?.ligado);

  // Prometheus
  protected readonly caminho = signal<CaminhoPrometheus>('/metrics/per-object');
  protected readonly filtro = signal(FILA_CARGA_PADRAO);
  protected readonly refino = signal('');
  protected readonly semComentarios = signal(false);
  protected readonly metricas = signal<Metricas | null>(null);
  protected readonly lendoMetricas = signal(false);
  protected readonly erroMetricas = signal<string | null>(null);
  protected readonly linhasVisiveis = computed(() =>
    filtrarLinhas(this.metricas()?.linhas ?? [], this.refino(), this.semComentarios()),
  );

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'GET /api/overview',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/overview?columns=message_stats,queue_totals'",
      descricao: 'Taxas do cluster (publish, deliver, ack, redeliver) e totais de mensagens.',
    },
    {
      endpoint: 'GET /api/queues/lab',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list queues',
      descricao:
        'Por fila: messages_ready, messages_unacknowledged, consumers, consumer_utilisation.',
    },
    {
      endpoint: 'basic.publish (gerador de carga)',
      cli: "docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --routing-key lab.tarefas.emails --payload 'carga'",
      descricao: 'N publicações por segundo na fila escolhida, pela default exchange.',
    },
    {
      endpoint: 'basic.qos + basic.consume (consumidor lento)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list consumers',
      descricao: 'Prefetch limita quantas ficam unacked; o atraso por mensagem segura o ack.',
    },
    {
      endpoint: 'GET http://rabbitmq-1:15692/metrics',
      cli: "docker exec -it rabbitmq-lab-rabbitmq-1 sh -c 'wget -qO- http://localhost:15692/metrics'",
      descricao:
        'Métricas agregadas no formato Prometheus (endpoint interno, não publicado no host).',
    },
    {
      endpoint: 'GET http://rabbitmq-1:15692/metrics/per-object',
      cli: "docker exec -it rabbitmq-lab-rabbitmq-1 sh -c 'wget -qO- http://localhost:15692/metrics/per-object'",
      descricao: 'Uma série por fila, conexão e canal: mais detalhe, muito mais linhas.',
    },
  ];

  constructor() {
    this.carregarPainel(true);
    const timer = setInterval(() => {
      if (this.automatico()) this.carregarPainel(true);
    }, INTERVALO_PAINEL_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  // ---------------------------------------------------------------- painel

  protected carregarPainel(silencioso = false): void {
    if (!silencioso) this.carregandoPainel.set(true);
    this.api.painel(silencioso).subscribe({
      next: (r) => {
        this.painel.set(r.dados);
        this.erroPainel.set(null);
        this.carregandoPainel.set(false);
        const f = r.dados.filas.find((x) => x.nome === this.fila());
        if (f) {
          this.amostras.update((lista) =>
            acrescentarAmostra(lista, {
              em: Date.now(),
              prontas: f.prontas,
              naoConfirmadas: f.naoConfirmadas,
            }),
          );
        }
      },
      error: (e) => {
        this.erroPainel.set(mensagemDeErro(e));
        this.carregandoPainel.set(false);
      },
    });
  }

  protected escolherFila(evento: Event): void {
    this.fila.set(valorDe(evento));
    this.amostras.set([]);
  }

  // ---------------------------------------------------------------- carga

  protected alternarCarga(ligado: boolean): void {
    this.alterandoCarga.set(true);
    this.erroCarga.set(null);
    this.sessao.carga(ligado, this.porSegundo(), this.fila()).subscribe({
      next: (r) => {
        this.carga.set(r.dados);
        this.alterandoCarga.set(false);
      },
      error: (e) => {
        this.erroCarga.set(mensagemDeErro(e));
        this.alterandoCarga.set(false);
      },
    });
  }

  protected iniciarLento(): void {
    this.iniciandoLento.set(true);
    this.erroCarga.set(null);
    this.sessao
      .iniciar({
        nome: CONSUMIDOR_LENTO,
        fila: this.fila(),
        prefetch: this.prefetch(),
        atrasoMs: this.atrasoMs(),
        modo: 'ACK',
      })
      .subscribe({
        next: () => this.iniciandoLento.set(false),
        error: (e) => {
          this.erroCarga.set(mensagemDeErro(e));
          this.iniciandoLento.set(false);
        },
      });
  }

  protected pararLento(): void {
    this.erroCarga.set(null);
    this.sessao.parar(CONSUMIDOR_LENTO).subscribe({
      error: (e) => this.erroCarga.set(mensagemDeErro(e)),
    });
  }

  // ---------------------------------------------------------------- prometheus

  protected escolherCaminho(evento: Event): void {
    const valor = valorDe(evento);
    if (valor === '/metrics' || valor === '/metrics/per-object') this.caminho.set(valor);
  }

  protected lerPrometheus(): void {
    this.lendoMetricas.set(true);
    this.erroMetricas.set(null);
    this.api.prometheus(this.caminho(), this.filtro()).subscribe({
      next: (r) => {
        this.metricas.set(r.dados);
        this.lendoMetricas.set(false);
      },
      error: (e) => {
        this.metricas.set(null);
        this.erroMetricas.set(mensagemDeErro(e));
        this.lendoMetricas.set(false);
      },
    });
  }
}
