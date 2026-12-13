import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { Credenciais, No, Preparacao, SituacaoPasso, Status } from '../../../core/api/modelos';
import { ServidorStatus } from '../../../core/api/servidor-status';
import { MODULOS } from '../../../core/modulos';
import { mensagemDeErro } from '../../../core/util/erros';
import { formatarBytes, formatarSegundos } from '../../../core/util/formatos';
import { BotaoCopiar } from '../../../shared/ui/botao-copiar/botao-copiar';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { TipoTag } from '../../../shared/ui/tipo-tag/tipo-tag';
import { SistemaApi } from '../sistema-api';

export const ROTULO_SITUACAO: Record<SituacaoPasso, string> = {
  CRIADO: 'criado',
  JA_EXISTIA: 'já existia',
  ATUALIZADO: 'atualizado',
};

/** Contagem dos passos da preparação por situação. */
export function resumirPassos(preparacao: Preparacao): Record<SituacaoPasso, number> {
  const resumo: Record<SituacaoPasso, number> = { CRIADO: 0, JA_EXISTIA: 0, ATUALIZADO: 0 };
  for (const passo of preparacao.passos) resumo[passo.situacao]++;
  return resumo;
}

/** Percentual (0 a 100, inteiro) de um uso sobre um limite; 0 quando não há limite. */
export function percentualUso(usado: number, limite: number): number {
  if (!limite || limite <= 0) return 0;
  return Math.round((usado / limite) * 100);
}

/** "3 de 3" nós em execução. */
export function resumirNos(nos: readonly No[]): string {
  const rodando = nos.filter((n) => n.emExecucao).length;
  return `${rodando} de ${nos.length}`;
}

/** Texto curto de onde a fila mora: o nó (classic) ou os membros (quorum/stream). */
export function localDaFila(no: string | null, membros: readonly string[]): string {
  if (membros.length > 0) return membros.map(nomeCurtoNo).join(', ');
  return no ? nomeCurtoNo(no) : '—';
}

/** "rabbit@rabbitmq-2" → "rabbitmq-2". */
export function nomeCurtoNo(nome: string): string {
  const i = nome.indexOf('@');
  return i >= 0 ? nome.slice(i + 1) : nome;
}

@Component({
  selector: 'app-inicio-page',
  imports: [PaginaCabecalho, TabelaEndpoints, TipoTag, RouterLink, BotaoCopiar],
  templateUrl: './inicio-page.html',
  styleUrl: './inicio-page.scss',
  host: { class: 'pagina', 'data-tipo': 'sistema' },
})
export class InicioPage {
  private readonly api = inject(SistemaApi);
  private readonly servidor = inject(ServidorStatus);

  protected readonly modulos = MODULOS.filter((m) => m.rota !== '');
  protected readonly status = signal<Status | null>(null);
  protected readonly carregando = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly preparacao = signal<{ titulo: string; dados: Preparacao } | null>(null);
  protected readonly confirmandoRecriar = signal(false);
  protected readonly credenciais = signal<Credenciais | null>(null);

  protected readonly rotuloSituacao = ROTULO_SITUACAO;
  protected readonly formatarBytes = formatarBytes;
  protected readonly formatarSegundos = formatarSegundos;
  protected readonly percentualUso = percentualUso;
  protected readonly localDaFila = localDaFila;
  protected readonly nomeCurtoNo = nomeCurtoNo;

  protected readonly resumoNos = computed(() => {
    const s = this.status();
    return s ? resumirNos(s.nos) : '—';
  });
  protected readonly resumoPreparacao = computed(() => {
    const p = this.preparacao();
    return p ? resumirPassos(p.dados) : null;
  });

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'GET /api/overview',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/overview'",
      descricao:
        'Versão do RabbitMQ e do Erlang, nome do cluster e totais de filas, conexões e mensagens.',
    },
    {
      endpoint: 'GET /api/nodes',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl cluster_status',
      descricao: 'Os nós do cluster: em execução, memória, disco, alarmes e uptime.',
    },
    {
      endpoint: 'GET /api/feature-flags',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl list_feature_flags',
      descricao:
        'A flag khepri_db diz que os metadados estão no Khepri (Raft), e não mais no Mnesia.',
    },
    {
      endpoint: 'GET /api/queues/lab',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list queues',
      descricao: 'As filas do vhost lab, com tipo, mensagens prontas e não confirmadas.',
    },
    {
      endpoint: 'GET /api/exchanges/lab',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list exchanges',
      descricao: 'As exchanges do vhost lab e seus argumentos (ex.: alternate-exchange).',
    },
    {
      endpoint: 'GET /api/connections',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl list_connections user name',
      descricao: 'Conexões AMQP abertas: quem conectou, com qual usuário e em qual nó.',
    },
    {
      endpoint: 'PUT /api/vhosts/lab · /api/users · /api/permissions',
      cli: "curl -s -u lab_admin -X PUT 'http://localhost:21672/api/vhosts/lab'",
      descricao:
        'Preparar dados: vhost, usuários, permissões, exchanges, filas, bindings e a policy lab-dlx.',
    },
  ];

  constructor() {
    this.carregar();
    this.api
      .credenciais()
      .subscribe({ next: (r) => this.credenciais.set(r.dados), error: () => undefined });
  }

  protected carregar(): void {
    this.carregando.set(true);
    this.erro.set(null);
    this.api.status().subscribe({
      next: (r) => {
        this.status.set(r.dados);
        this.carregando.set(false);
      },
      error: (e) => {
        this.erro.set(mensagemDeErro(e));
        this.carregando.set(false);
      },
    });
  }

  protected async preparar(): Promise<void> {
    await this.executar('Preparar dados', () => firstValueFrom(this.api.preparar()));
  }

  protected async recriar(): Promise<void> {
    if (!this.confirmandoRecriar()) {
      this.confirmandoRecriar.set(true);
      return;
    }
    this.confirmandoRecriar.set(false);
    await this.executar('Recriar do zero', () => firstValueFrom(this.api.recriar()));
  }

  private async executar(
    titulo: string,
    acao: () => Promise<{ dados: Preparacao }>,
  ): Promise<void> {
    this.ocupado.set(true);
    this.erro.set(null);
    this.preparacao.set(null);
    try {
      const r = await acao();
      this.preparacao.set({ titulo, dados: r.dados });
      this.carregar();
      this.servidor.verificar();
    } catch (e) {
      this.erro.set(mensagemDeErro(e));
    } finally {
      this.ocupado.set(false);
    }
  }
}
