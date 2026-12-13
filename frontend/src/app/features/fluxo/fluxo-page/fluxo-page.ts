import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { forkJoin } from 'rxjs';
import { ConsumidoresSessao } from '../../../core/api/consumidores-sessao';
import {
  Alarmes,
  Consumidor,
  Consumo,
  EstadoFila,
  EventoConsumidor,
  FILAS_PRIORIDADE,
  FilaPrioridade,
  NoAlarme,
  Publicacao,
} from '../../../core/api/modelos';
import { mensagemDeErro, statusDoErro } from '../../../core/util/erros';
import { numeroDe, valorDe } from '../../../core/util/eventos-dom';
import { formatarBytes, formatarData } from '../../../core/util/formatos';
import { BotaoCopiar } from '../../../shared/ui/botao-copiar/botao-copiar';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { FluxoApi } from '../fluxo-api';

/** Fila quorum com x-single-active-consumer=true criada pelo preparar (Lab.PEDIDOS_SAC). */
export const FILA_SAC = 'lab.pedidos.sac';
export const CONSUMIDORES_SAC = ['sac-A', 'sac-B'] as const;

export const COMANDO_ALARME_LIGAR =
  'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl set_vm_memory_high_watermark 0.0001';
export const COMANDO_ALARME_RESTAURAR =
  'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl set_vm_memory_high_watermark 0.6';

const INTERVALO_ALARMES_MS = 3000;
const INTERVALO_SAC_MS = 2500;

/** Corpos na ordem esperada com prioridade: todos os VIP (vip-1, vip-2...) e depois os normais (normal-01...). */
export function ordemVipEsperada(normais: number, vip: number): string[] {
  const vips = Array.from({ length: vip }, (_, i) => `vip-${i + 1}`);
  const comuns = Array.from(
    { length: normais },
    (_, i) => `normal-${String(i + 1).padStart(2, '0')}`,
  );
  return [...vips, ...comuns];
}

/** Uma mensagem consumida é VIP? (priority > 0 ou corpo vip-*). */
export function ehVip(corpo: string, prioridade: number | null): boolean {
  return (prioridade ?? 0) > 0 || corpo.startsWith('vip');
}

export interface AnaliseOrdem {
  /** Posições (1, 2, 3...) em que os VIP saíram. */
  posicoesVip: number[];
  /** Todos os VIP saíram antes do primeiro normal? */
  vipsPrimeiro: boolean;
}

/** Confere a ordem de um consumo: os VIP furaram a fila? */
export function analisarOrdem(consumo: Pick<Consumo, 'corpos' | 'prioridades'>): AnaliseOrdem {
  const posicoesVip: number[] = [];
  consumo.corpos.forEach((corpo, i) => {
    if (ehVip(corpo, consumo.prioridades[i] ?? null)) posicoesVip.push(i + 1);
  });
  const vipsPrimeiro = posicoesVip.every((p, i) => p === i + 1);
  return { posicoesVip, vipsPrimeiro };
}

/** Uso de memória em % do limite (high watermark), uma casa decimal. Pode passar de 100 com o alarme ligado. */
export function usoMemoria(no: Pick<NoAlarme, 'memoriaUsadaBytes' | 'memoriaLimiteBytes'>): number {
  if (no.memoriaLimiteBytes <= 0) return no.memoriaUsadaBytes > 0 ? Infinity : 0;
  return Math.round((no.memoriaUsadaBytes / no.memoriaLimiteBytes) * 1000) / 10;
}

/** Largura da barra de memória (0 a 100). */
export function larguraMemoria(percentual: number): number {
  if (!Number.isFinite(percentual)) return 100;
  return Math.max(0, Math.min(100, percentual));
}

/** Texto do uso de memória ("27,5%", "> 9999%" quando o limite é minúsculo). */
export function textoUso(percentual: number): string {
  if (!Number.isFinite(percentual) || percentual > 9999) return '> 9999%';
  return `${percentual.toLocaleString('pt-BR', { maximumFractionDigits: 1 })}%`;
}

/**
 * Tag do consumidor ativo de uma fila com single active consumer. O campo `consumidorAtivo` da API de
 * gerenciamento pode vir nulo; nesse caso vale o consumidor marcado `ativo` na lista.
 */
export function consumidorAtivoDe(
  estado: Pick<EstadoFila, 'consumidorAtivo' | 'consumidores'>,
): string | null {
  return estado.consumidorAtivo ?? estado.consumidores.find((c) => c.ativo)?.tag ?? null;
}

/** Nome (sac-A) do consumidor simulado que tem a tag informada (sac-A-sess). */
export function nomeDaTag(tag: string | null, consumidores: readonly Consumidor[]): string | null {
  if (!tag) return null;
  return consumidores.find((c) => c.tag === tag)?.nome ?? null;
}

/** Eventos BLOQUEADO / DESBLOQUEADO (connection.blocked / unblocked) recebidos pelo SSE. */
export function eventosDeBloqueio(eventos: readonly EventoConsumidor[]): EventoConsumidor[] {
  return eventos.filter((e) => e.tipo === 'BLOQUEADO' || e.tipo === 'DESBLOQUEADO');
}

/** Quantas entregas cada consumidor recebeu (pelos eventos ENTREGA do SSE). */
export function entregasPorConsumidor(
  eventos: readonly EventoConsumidor[],
  fila: string,
): Record<string, number> {
  const contagem: Record<string, number> = {};
  for (const e of eventos) {
    if (e.tipo !== 'ENTREGA' || e.fila !== fila || !e.consumidor) continue;
    contagem[e.consumidor] = (contagem[e.consumidor] ?? 0) + 1;
  }
  return contagem;
}

@Component({
  selector: 'app-fluxo-page',
  imports: [PaginaCabecalho, TabelaEndpoints, BotaoCopiar],
  providers: [ConsumidoresSessao],
  templateUrl: './fluxo-page.html',
  styleUrl: './fluxo-page.scss',
  host: { class: 'pagina', 'data-tipo': 'fluxo' },
})
export class FluxoPage {
  private readonly api = inject(FluxoApi);
  protected readonly sessao = inject(ConsumidoresSessao);

  protected readonly valorDe = valorDe;
  protected readonly numeroDe = numeroDe;
  protected readonly formatarBytes = formatarBytes;
  protected readonly formatarData = formatarData;
  protected readonly usoMemoria = usoMemoria;
  protected readonly larguraMemoria = larguraMemoria;
  protected readonly textoUso = textoUso;
  protected readonly ehVip = ehVip;
  protected readonly filasPrioridade = FILAS_PRIORIDADE;
  protected readonly filaSac = FILA_SAC;
  protected readonly comandoLigar = COMANDO_ALARME_LIGAR;
  protected readonly comandoRestaurar = COMANDO_ALARME_RESTAURAR;

  // Prioridade
  protected readonly filaPrioridade = signal<FilaPrioridade>('lab.pedidos.prioridade');
  protected readonly normais = signal(20);
  protected readonly vip = signal(3);
  protected readonly publicandoPrioridade = signal(false);
  protected readonly publicacaoPrioridade = signal<Publicacao | null>(null);
  protected readonly consumindo = signal(false);
  protected readonly consumo = signal<Consumo | null>(null);
  protected readonly erroPrioridade = signal<string | null>(null);
  protected readonly analise = computed(() => {
    const c = this.consumo();
    return c ? analisarOrdem(c) : null;
  });
  protected readonly linhasConsumo = computed(() => {
    const c = this.consumo();
    if (!c) return [];
    return c.corpos.map((corpo, i) => ({
      posicao: i + 1,
      corpo,
      prioridade: c.prioridades[i] ?? null,
      vip: ehVip(corpo, c.prioridades[i] ?? null),
    }));
  });

  // Single active consumer
  protected readonly prioridadeA = signal(0);
  protected readonly prioridadeB = signal(0);
  protected readonly estadoSac = signal<EstadoFila | null>(null);
  protected readonly erroSac = signal<string | null>(null);
  protected readonly ligandoSac = signal(false);
  protected readonly publicandoSac = signal(false);
  protected readonly avisoSac = signal<string | null>(null);
  protected readonly consumidoresSac = computed(() =>
    this.sessao.consumidores().filter((c) => c.fila === FILA_SAC),
  );
  protected readonly tagAtiva = computed(() => {
    const e = this.estadoSac();
    return e ? consumidorAtivoDe(e) : null;
  });
  protected readonly nomeAtivo = computed(() => nomeDaTag(this.tagAtiva(), this.consumidoresSac()));
  protected readonly entregasSac = computed(() =>
    entregasPorConsumidor(this.sessao.eventos(), FILA_SAC),
  );

  // Alarmes
  protected readonly alarmes = signal<Alarmes | null>(null);
  protected readonly erroAlarmes = signal<string | null>(null);
  protected readonly carregandoAlarmes = signal(false);
  protected readonly testando = signal(false);
  protected readonly resultadoTeste = signal<Publicacao | null>(null);
  protected readonly erroTeste = signal<{ status: number; mensagem: string } | null>(null);
  protected readonly bloqueios = computed(() =>
    eventosDeBloqueio(this.sessao.eventos()).slice(-10),
  );
  protected readonly algumAlarme = computed(
    () =>
      !!this.alarmes()?.nos.some((n) => n.alarmeMemoria || n.alarmeDisco) ||
      !!this.alarmes()?.conexaoBloqueada,
  );

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'basic.publish (priority)',
      cli: "docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --routing-key lab.pedidos.prioridade --payload 'vip-1' --properties '{\"priority\":9}'",
      descricao: 'Publica pela default exchange com a propriedade priority (VIP = 9).',
    },
    {
      endpoint: 'basic.get + basic.ack',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin get messages --queue lab.pedidos.prioridade --count 1 --ack-mode ack_requeue_false',
      descricao: 'Retira uma por vez: a ordem de saída mostra a prioridade.',
    },
    {
      endpoint: 'basic.consume (x-priority) em fila x-single-active-consumer',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list consumers',
      descricao: 'Dois consumidores registrados, um só recebe; o outro assume quando o ativo cai.',
    },
    {
      endpoint: 'GET /api/queues/lab/lab.pedidos.sac',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/queues/lab/lab.pedidos.sac'",
      descricao: 'single_active_consumer_tag e consumer_details (quem está ativo).',
    },
    {
      endpoint: 'GET /api/nodes',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/nodes?columns=name,mem_used,mem_limit,mem_alarm,disk_free_alarm'",
      descricao: 'Memória usada × limite (high watermark) e os alarmes de cada nó.',
    },
    {
      endpoint: 'connection.blocked / connection.unblocked',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl list_connections name state',
      descricao:
        'O broker avisa o cliente (BlockedListener) e para de ler das conexões que publicam.',
    },
    {
      endpoint: 'set_vm_memory_high_watermark',
      cli: COMANDO_ALARME_LIGAR,
      descricao: 'Força o alarme de memória (restaure com 0.6). Afeta o cluster inteiro.',
    },
  ];

  constructor() {
    this.sessao.conectar();
    this.carregarAlarmes(true);
    this.carregarSac(true);
    const timerAlarmes = setInterval(() => this.carregarAlarmes(true), INTERVALO_ALARMES_MS);
    const timerSac = setInterval(() => {
      if (this.consumidoresSac().length || this.estadoSac()?.consumidores.length) {
        this.carregarSac(true);
      }
    }, INTERVALO_SAC_MS);
    inject(DestroyRef).onDestroy(() => {
      clearInterval(timerAlarmes);
      clearInterval(timerSac);
    });
  }

  // ---------------------------------------------------------------- prioridade

  protected escolherFila(evento: Event): void {
    const valor = valorDe(evento);
    const fila = FILAS_PRIORIDADE.find((f) => f === valor);
    if (fila) this.filaPrioridade.set(fila);
  }

  protected publicarPrioridade(): void {
    this.publicandoPrioridade.set(true);
    this.erroPrioridade.set(null);
    this.consumo.set(null);
    this.api.publicarPrioridade(this.filaPrioridade(), this.normais(), this.vip()).subscribe({
      next: (r) => {
        this.publicacaoPrioridade.set(r.dados);
        this.publicandoPrioridade.set(false);
      },
      error: (e) => {
        this.erroPrioridade.set(mensagemDeErro(e));
        this.publicandoPrioridade.set(false);
      },
    });
  }

  protected consumirPrioridade(): void {
    this.consumindo.set(true);
    this.erroPrioridade.set(null);
    this.api.consumirPrioridade(this.filaPrioridade()).subscribe({
      next: (r) => {
        this.consumo.set(r.dados);
        this.consumindo.set(false);
      },
      error: (e) => {
        this.erroPrioridade.set(mensagemDeErro(e));
        this.consumindo.set(false);
      },
    });
  }

  // ---------------------------------------------------------------- single active consumer

  protected carregarSac(silencioso = false): void {
    this.api.estadoFila(FILA_SAC, silencioso).subscribe({
      next: (r) => {
        this.estadoSac.set(r.dados);
        this.erroSac.set(null);
      },
      error: (e) => this.erroSac.set(mensagemDeErro(e)),
    });
  }

  protected ligarSac(): void {
    this.ligandoSac.set(true);
    this.erroSac.set(null);
    this.avisoSac.set(null);
    const prioridades = [this.prioridadeA(), this.prioridadeB()];
    forkJoin(
      CONSUMIDORES_SAC.map((nome, i) =>
        this.sessao.iniciar({
          nome,
          fila: FILA_SAC,
          prefetch: 1,
          atrasoMs: 1000,
          modo: 'ACK',
          prioridade: prioridades[i],
        }),
      ),
    ).subscribe({
      next: () => {
        this.ligandoSac.set(false);
        this.carregarSac();
      },
      error: (e) => {
        this.erroSac.set(mensagemDeErro(e));
        this.ligandoSac.set(false);
      },
    });
  }

  protected publicarSac(): void {
    this.publicandoSac.set(true);
    this.erroSac.set(null);
    this.api.publicarNaFila(FILA_SAC, 10, 'pedido-sac').subscribe({
      next: () => {
        this.publicandoSac.set(false);
        this.carregarSac(true);
      },
      error: (e) => {
        this.erroSac.set(mensagemDeErro(e));
        this.publicandoSac.set(false);
      },
    });
  }

  protected derrubarAtivo(): void {
    const nome = this.nomeAtivo();
    if (!nome) {
      this.avisoSac.set(
        'Ainda não sei quem está ativo (a API de gerenciamento atualiza a cada 5 s). Clique em “Atualizar fila” e tente de novo.',
      );
      return;
    }
    this.avisoSac.set(null);
    this.erroSac.set(null);
    this.sessao.parar(nome, true).subscribe({
      next: () => {
        this.avisoSac.set(
          `${nome} caiu (canal fechado sem basic.cancel). O broker promove o outro consumidor; a mensagem sem ack volta com redelivered=true.`,
        );
        this.carregarSac(true);
      },
      error: (e) => this.erroSac.set(mensagemDeErro(e)),
    });
  }

  protected pararSac(): void {
    this.erroSac.set(null);
    this.avisoSac.set(null);
    this.sessao.pararTodos().subscribe({
      next: () => this.carregarSac(true),
      error: (e) => this.erroSac.set(mensagemDeErro(e)),
    });
  }

  // ---------------------------------------------------------------- alarmes

  protected carregarAlarmes(silencioso = false): void {
    if (!silencioso) this.carregandoAlarmes.set(true);
    this.api.alarmes(silencioso).subscribe({
      next: (r) => {
        this.alarmes.set(r.dados);
        this.erroAlarmes.set(null);
        this.carregandoAlarmes.set(false);
      },
      error: (e) => {
        this.erroAlarmes.set(mensagemDeErro(e));
        this.carregandoAlarmes.set(false);
      },
    });
  }

  protected publicarTeste(): void {
    this.testando.set(true);
    this.erroTeste.set(null);
    this.resultadoTeste.set(null);
    this.api.publicarTeste().subscribe({
      next: (r) => {
        this.resultadoTeste.set(r.dados);
        this.testando.set(false);
      },
      error: (e) => {
        this.erroTeste.set({ status: statusDoErro(e), mensagem: mensagemDeErro(e) });
        this.testando.set(false);
        this.carregarAlarmes(true);
      },
    });
  }
}
