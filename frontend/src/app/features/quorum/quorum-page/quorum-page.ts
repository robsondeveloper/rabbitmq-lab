import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { Consumo, EstadoQuorum, Membro, Publicacao } from '../../../core/api/modelos';
import { mensagemDeErro, statusDoErro } from '../../../core/util/erros';
import { marcadoDe, numeroDe } from '../../../core/util/eventos-dom';
import { BotaoCopiar } from '../../../shared/ui/botao-copiar/botao-copiar';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { QuorumApi } from '../quorum-api';

export const INTERVALO_ATUALIZACAO_MS = 3000;
export const FILA_QUORUM = 'lab.pedidos.quorum';

/** Maioria necessária: 2 de 3, 3 de 5. */
export function maioria(total: number): number {
  return Math.floor(total / 2) + 1;
}

export type SituacaoQuorum = 'saudavel' | 'degradado' | 'sem-quorum';

/** Todas as réplicas online = saudável; maioria online = degradado (continua); abaixo da maioria = para. */
export function situacaoQuorum(online: number, total: number): SituacaoQuorum {
  if (total === 0 || online < maioria(total)) return 'sem-quorum';
  return online === total ? 'saudavel' : 'degradado';
}

/** "2 de 3 réplicas online · a fila continua" */
export function resumoQuorum(membros: readonly Pick<Membro, 'online'>[]): string {
  const total = membros.length;
  const online = membros.filter((m) => m.online).length;
  const base = `${online} de ${total} réplicas online`;
  switch (situacaoQuorum(online, total)) {
    case 'saudavel':
      return `${base} · todas as réplicas em dia`;
    case 'degradado':
      return `${base} · com maioria, a fila continua`;
    case 'sem-quorum':
      return `${base} · sem quórum, a fila para`;
  }
}

/** "rabbit@rabbitmq-2" → "rabbitmq-2" (o nome do serviço no docker compose). */
export function servicoDoNo(no: string | null | undefined): string {
  if (!no) return 'rabbitmq-1';
  const arroba = no.indexOf('@');
  return arroba >= 0 ? no.slice(arroba + 1) : no;
}

/** Um nó em execução para rodar o rabbitmq-queues (de preferência o 1; nunca um nó parado). */
export function noParaCli(estado: Pick<EstadoQuorum, 'nos'> | null): string {
  const rodando = estado?.nos.filter((n) => n.emExecucao).map((n) => servicoDoNo(n.nome)) ?? [];
  return rodando.includes('rabbitmq-1') ? 'rabbitmq-1' : (rodando[0] ?? 'rabbitmq-1');
}

/** O nó a voltar: o primeiro parado, ou (se todos rodam) o líder atual. */
export function noParaSubir(estado: Pick<EstadoQuorum, 'nos' | 'lider'> | null): string {
  const parado = estado?.nos.find((n) => !n.emExecucao);
  return servicoDoNo(parado?.nome ?? estado?.lider);
}

/** Mensagem amigável para uma falha ao publicar/consumir: 503 é falta de quórum (ou broker fora). */
export function mensagemFalhaQuorum(status: number, mensagemBackend: string): string {
  if (status === 503) {
    return `Sem quórum: com menos de 2 dos 3 nós, o líder não consegue replicar na maioria e o broker não confirma a publicação. Suba um nó de volta (docker compose start) e tente de novo. Detalhe: ${mensagemBackend}`;
  }
  if (status === 504) {
    return `O broker não respondeu a tempo (provável eleição de líder em andamento). Tente de novo em alguns segundos. Detalhe: ${mensagemBackend}`;
  }
  return mensagemBackend;
}

@Component({
  selector: 'app-quorum-page',
  imports: [PaginaCabecalho, TabelaEndpoints, BotaoCopiar],
  templateUrl: './quorum-page.html',
  styleUrl: './quorum-page.scss',
  host: { class: 'pagina', 'data-tipo': 'quorum' },
})
export class QuorumPage {
  private readonly api = inject(QuorumApi);

  protected readonly numeroDe = numeroDe;
  protected readonly marcadoDe = marcadoDe;
  protected readonly servicoDoNo = servicoDoNo;
  protected readonly intervaloSegundos = INTERVALO_ATUALIZACAO_MS / 1000;

  protected readonly estado = signal<EstadoQuorum | null>(null);
  protected readonly erroEstado = signal<string | null>(null);
  protected readonly automatico = signal(true);
  protected readonly quantidadePublicar = signal(100);
  protected readonly quantidadeConsumir = signal(10);
  protected readonly publicacao = signal<Publicacao | null>(null);
  protected readonly consumo = signal<Consumo | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected readonly online = computed(
    () => this.estado()?.membros.filter((m) => m.online).length ?? 0,
  );
  protected readonly total = computed(() => this.estado()?.membros.length ?? 0);
  protected readonly situacao = computed(() => situacaoQuorum(this.online(), this.total()));
  protected readonly resumo = computed(() => resumoQuorum(this.estado()?.membros ?? []));
  protected readonly lider = computed(() => servicoDoNo(this.estado()?.lider));
  protected readonly comandoParar = computed(() => `docker compose stop ${this.lider()}`);
  protected readonly comandoSubir = computed(
    () => `docker compose start ${noParaSubir(this.estado())}`,
  );
  protected readonly comandoStatus = computed(
    () =>
      `docker exec -it rabbitmq-lab-${noParaCli(this.estado())} rabbitmq-queues quorum_status ${FILA_QUORUM} --vhost lab`,
  );

  private consultando = false;

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'queue.declare (x-queue-type=quorum)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin declare queue --name lab.pedidos.quorum --type quorum --durable true',
      descricao:
        'Quorum queue: sempre durável, replicada em 3 membros (um líder e seguidores Raft).',
    },
    {
      endpoint: 'GET /api/queues/lab/lab.pedidos.quorum',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/queues/lab/lab.pedidos.quorum'",
      descricao: 'leader, members e online: quem lidera e quais réplicas respondem.',
    },
    {
      endpoint: 'GET /api/nodes',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/nodes?columns=name,running'",
      descricao: 'Quais nós do cluster estão em execução.',
    },
    {
      endpoint: 'rabbitmq-queues quorum_status',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-queues quorum_status lab.pedidos.quorum --vhost lab',
      descricao:
        'Estado Raft de cada membro: líder/seguidor, term, índice do log (commit, last applied).',
    },
    {
      endpoint: 'confirm.select + basic.publish',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --routing-key lab.pedidos.quorum --payload pedido-001 --properties \'{"delivery_mode":2}\'',
      descricao:
        'O ack só chega depois que a maioria das réplicas gravou; sem quórum, não chega (503).',
    },
    {
      endpoint: 'basic.get + basic.ack',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin get messages --queue lab.pedidos.quorum --count 10 --ack-mode ack_requeue_false',
      descricao: 'Consome N pedidos; também depende do líder e da maioria.',
    },
  ];

  constructor() {
    void this.atualizar(false);
    const id = setInterval(() => {
      if (this.automatico()) void this.atualizar(true);
    }, INTERVALO_ATUALIZACAO_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(id));
  }

  /** Lê o estado. A atualização automática é silenciosa (não vai para o terminal). */
  protected async atualizar(silencioso: boolean): Promise<void> {
    if (this.consultando) return;
    this.consultando = true;
    try {
      const r = await firstValueFrom(this.api.estado(silencioso));
      this.estado.set(r.dados);
      this.erroEstado.set(null);
    } catch (e) {
      this.erroEstado.set(mensagemDeErro(e));
    } finally {
      this.consultando = false;
    }
  }

  protected async publicar(): Promise<void> {
    this.publicacao.set(null);
    await this.executar(async () => {
      const r = await firstValueFrom(this.api.publicar(this.quantidadePublicar()));
      this.publicacao.set(r.dados);
    });
  }

  protected async consumir(): Promise<void> {
    this.consumo.set(null);
    await this.executar(async () => {
      const r = await firstValueFrom(this.api.consumir(this.quantidadeConsumir()));
      this.consumo.set(r.dados);
    });
  }

  private async executar(acao: () => Promise<void>): Promise<void> {
    this.ocupado.set(true);
    this.erro.set(null);
    try {
      await acao();
    } catch (e) {
      this.erro.set(mensagemFalhaQuorum(statusDoErro(e), mensagemDeErro(e)));
    } finally {
      this.ocupado.set(false);
      void this.atualizar(true);
    }
  }
}
