import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ConsumidoresSessao } from '../../../core/api/consumidores-sessao';
import {
  EstadoDlx,
  EventoConsumidor,
  Mensagem,
  ModoConsumidor,
  Morte,
  Publicacao,
} from '../../../core/api/modelos';
import { mensagemDeErro } from '../../../core/util/erros';
import { numeroDe, valorDe } from '../../../core/util/eventos-dom';
import { formatarData } from '../../../core/util/formatos';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { DlxApi } from '../dlx-api';

export const FILA_PAGAMENTOS = 'lab.pagamentos';
export const FILAS_DLQ = ['lab.dlq.pagamentos', 'lab.dlq.tarefas'] as const;
export type FilaDlq = (typeof FILAS_DLQ)[number];

/** As duas filas com x-max-length 3 e o x-overflow de cada uma. */
export const FILAS_LIMITE = [
  { fila: 'lab.tarefas.relatorios', overflow: 'drop-head' },
  { fila: 'lab.tarefas.notas', overflow: 'reject-publish' },
] as const;
export type FilaLimite = (typeof FILAS_LIMITE)[number]['fila'];

/** Modos do consumidor de lab.pagamentos nesta tela. */
export type ModoPagamentos = Extract<ModoConsumidor, 'RETENTAR' | 'REJECT_REQUEUE'>;

const MOTIVOS: Record<string, string> = {
  expired: 'expirou (TTL)',
  rejected: 'rejeitada (reject/nack sem requeue)',
  maxlen: 'descartada por fila cheia (x-max-length)',
  delivery_limit: 'passou do delivery-limit',
};

/** "expired" → "expirou (TTL)"; motivos desconhecidos voltam como vieram. */
export function rotuloMotivo(motivo: string): string {
  return MOTIVOS[motivo] ?? motivo;
}

/** Uma entrada do x-death numa frase: "rejected ×2 em lab.pagamentos (exchange lab.dlx, routing key dlq)". */
export function formatarMorte(morte: Morte): string {
  const exchange = morte.exchange ? morte.exchange : '(default)';
  const chaves = morte.routingKeys.length ? morte.routingKeys.join(', ') : '—';
  return `${morte.motivo} ×${morte.contagem} em ${morte.fila} (exchange ${exchange}, routing key ${chaves})`;
}

/** Resumo de todas as mortes ("rejected ×1 em lab.pagamentos; expired ×1 em lab.pagamentos.espera"). */
export function resumirMortes(mortes: readonly Morte[]): string {
  if (!mortes.length) return 'sem x-death';
  return mortes.map((m) => `${m.motivo} ×${m.contagem} em ${m.fila}`).join('; ');
}

/** O resumo pronto do backend, ou o calculado a partir das mortes. */
export function resumoDaMensagem(mensagem: Pick<Mensagem, 'mortes' | 'resumoMortes'>): string {
  return mensagem.resumoMortes ?? resumirMortes(mensagem.mortes);
}

/** Total de vezes que a mensagem morreu (soma das contagens do x-death). */
export function totalMortes(mortes: readonly Morte[]): number {
  return mortes.reduce((t, m) => t + m.contagem, 0);
}

/** Argumentos de fila como "chave=valor" (sem o x-queue-type, que já aparece na coluna Tipo). */
export function formatarArgumentos(argumentos: Record<string, unknown>): string[] {
  return Object.entries(argumentos)
    .filter(([chave]) => chave !== 'x-queue-type')
    .map(
      ([chave, valor]) => `${chave}=${typeof valor === 'string' ? valor : JSON.stringify(valor)}`,
    );
}

/** O que esperar de uma publicação nas filas com limite (drop-head × reject-publish). */
export function explicarPublicacaoLimite(publicacao: Publicacao): string {
  if (publicacao.nacks > 0) {
    return `${publicacao.confirmadas} confirmadas e ${publicacao.nacks} recusadas com basic.nack: com reject-publish, a fila cheia recusa a mensagem nova e o publicador fica sabendo.`;
  }
  return `${publicacao.confirmadas} de ${publicacao.publicadas} confirmadas: com drop-head, o broker aceita a nova e descarta a mais antiga da fila (que vai para a DLX com motivo maxlen).`;
}

const ROTULO_EVENTO: Partial<Record<EventoConsumidor['tipo'], string>> = {
  INICIADO: 'iniciado',
  ENTREGA: 'entrega',
  ACK: 'ack',
  NACK: 'nack',
  REJEICAO: 'rejeição',
  REPUBLICADA: 'republicada na espera',
  PARADO: 'parado',
  CANCELADO_PELO_BROKER: 'cancelado pelo broker',
  ERRO: 'erro',
};

export function rotuloEvento(tipo: EventoConsumidor['tipo']): string {
  return ROTULO_EVENTO[tipo] ?? tipo.toLowerCase();
}

@Component({
  selector: 'app-dlx-page',
  imports: [PaginaCabecalho, TabelaEndpoints],
  templateUrl: './dlx-page.html',
  styleUrl: './dlx-page.scss',
  providers: [ConsumidoresSessao],
  host: { class: 'pagina', 'data-tipo': 'dlx' },
})
export class DlxPage {
  private readonly api = inject(DlxApi);
  protected readonly sessao = inject(ConsumidoresSessao);

  protected readonly valorDe = valorDe;
  protected readonly numeroDe = numeroDe;
  protected readonly formatarData = formatarData;
  protected readonly formatarArgumentos = formatarArgumentos;
  protected readonly rotuloMotivo = rotuloMotivo;
  protected readonly formatarMorte = formatarMorte;
  protected readonly resumoDaMensagem = resumoDaMensagem;
  protected readonly totalMortes = totalMortes;
  protected readonly rotuloEvento = rotuloEvento;
  protected readonly explicarPublicacaoLimite = explicarPublicacaoLimite;
  protected readonly filasDlq = FILAS_DLQ;
  protected readonly filasLimite = FILAS_LIMITE;

  protected readonly estado = signal<EstadoDlx | null>(null);
  protected readonly expiracaoMs = signal(5000);
  protected readonly corpoTtl = signal('pagamento-ttl');
  protected readonly publicacaoTtl = signal<Publicacao | null>(null);
  protected readonly publicacoesLimite = signal<Record<string, Publicacao>>({});
  protected readonly modo = signal<ModoPagamentos>('RETENTAR');
  protected readonly maxTentativas = signal(3);
  protected readonly atrasoMs = signal(300);
  protected readonly publicacaoVenenosa = signal<Publicacao | null>(null);
  protected readonly filaDlq = signal<FilaDlq>('lab.dlq.pagamentos');
  protected readonly quantidadeDlq = signal(10);
  protected readonly mensagensDlq = signal<Mensagem[] | null>(null);
  protected readonly filaListada = signal<string | null>(null);
  protected readonly aviso = signal<string | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected readonly consumidorAtivo = computed(
    () => this.sessao.consumidores().find((c) => c.fila === FILA_PAGAMENTOS) ?? null,
  );
  protected readonly eventosRecentes = computed(() => this.sessao.eventos().slice(-30).reverse());

  private timerTtl: ReturnType<typeof setTimeout> | undefined;

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'GET /api/queues/lab',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list queues',
      descricao:
        'Argumentos (x-dead-letter-*, x-message-ttl, x-max-length, x-overflow, x-delivery-limit) e a policy efetiva.',
    },
    {
      endpoint: 'GET /api/policies/lab',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl list_policies -p lab',
      descricao:
        'A policy lab-dlx põe dead-letter-exchange nas filas lab.tarefas.* sem redeclarar.',
    },
    {
      endpoint: 'basic.publish (expiration)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --routing-key lab.pagamentos --payload pagamento-ttl --properties \'{"expiration":"5000","delivery_mode":2}\'',
      descricao:
        'TTL por mensagem, em ms e como texto. Ao expirar, vai para a DLX com motivo expired.',
    },
    {
      endpoint: 'basic.reject (requeue=false)',
      cli: '# sem equivalente na CLI: o consumidor rejeita a entrega; com DLX, ela vira dead letter (rejected)',
      descricao:
        'Modo RETENTAR: republica na fila de espera até maxTentativas e então rejeita para a DLQ.',
    },
    {
      endpoint: 'basic.reject (requeue=true)',
      cli: '# sem equivalente na CLI: devolve a mensagem para a quorum queue e soma 1 ao delivery-count',
      descricao:
        'Em quorum queue, passar do x-delivery-limit manda a mensagem para a DLX (delivery_limit).',
    },
    {
      endpoint: 'POST /api/queues/lab/<fila>/get',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin get messages --queue lab.dlq.pagamentos --count 10 --ack-mode ack_requeue_true',
      descricao:
        'Espia a DLQ sem consumir; o cabeçalho x-death conta por que e quantas vezes cada mensagem morreu.',
    },
    {
      endpoint: 'queue.purge',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin purge queue --name lab.dlq.pagamentos',
      descricao: 'Esvazia uma fila para repetir o experimento.',
    },
  ];

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.timerTtl));
    void this.atualizar();
  }

  protected async atualizar(): Promise<void> {
    await this.executar(async () => {
      const r = await firstValueFrom(this.api.estado());
      this.estado.set(r.dados);
    });
  }

  protected async publicarTtl(): Promise<void> {
    await this.executar(async () => {
      const espera = this.expiracaoMs();
      const r = await firstValueFrom(
        this.api.publicar({
          fila: FILA_PAGAMENTOS,
          quantidade: 1,
          expiracaoMs: espera,
          corpo: this.corpoTtl(),
        }),
      );
      this.publicacaoTtl.set(r.dados);
      this.aviso.set(
        `Mensagem publicada com expiration ${espera} ms. A tela recarrega o estado e a DLQ quando o prazo passar.`,
      );
      await this.recarregarEstado();
      clearTimeout(this.timerTtl);
      this.timerTtl = setTimeout(() => {
        this.filaDlq.set('lab.dlq.pagamentos');
        void this.executar(async () => {
          await this.recarregarEstado();
          await this.recarregarDlq();
          this.aviso.set(null);
        });
      }, espera + 1500);
    });
  }

  protected async publicarLimite(fila: FilaLimite): Promise<void> {
    await this.executar(async () => {
      const r = await firstValueFrom(this.api.publicar({ fila, quantidade: 5 }));
      this.publicacoesLimite.update((mapa) => ({ ...mapa, [fila]: r.dados }));
      await this.recarregarEstado();
    });
  }

  protected async publicarVenenosa(): Promise<void> {
    await this.executar(async () => {
      const r = await firstValueFrom(
        this.api.publicar({ fila: FILA_PAGAMENTOS, quantidade: 1, corpo: 'pagamento-venenoso' }),
      );
      this.publicacaoVenenosa.set(r.dados);
      await this.recarregarEstado();
    });
  }

  protected async iniciarConsumidor(): Promise<void> {
    const modo = this.modo();
    await this.executar(async () => {
      const atual = this.consumidorAtivo();
      if (atual) await firstValueFrom(this.sessao.parar(atual.nome));
      await firstValueFrom(
        this.sessao.iniciar({
          nome: modo === 'RETENTAR' ? 'pagamentos-retentar' : 'pagamentos-rejeitar',
          fila: FILA_PAGAMENTOS,
          prefetch: 1,
          atrasoMs: this.atrasoMs(),
          modo,
          maxTentativas: modo === 'RETENTAR' ? this.maxTentativas() : null,
        }),
      );
    });
  }

  protected async pararConsumidor(): Promise<void> {
    const atual = this.consumidorAtivo();
    if (!atual) return;
    await this.executar(async () => {
      await firstValueFrom(this.sessao.parar(atual.nome));
      await this.recarregarEstado();
    });
  }

  protected async listarDlq(): Promise<void> {
    await this.executar(() => this.recarregarDlq());
  }

  protected async purgar(fila: string): Promise<void> {
    await this.executar(async () => {
      const r = await firstValueFrom(this.api.purgar(fila));
      this.aviso.set(`${r.dados.removidas} mensagem(ns) removida(s) de ${r.dados.fila}.`);
      await this.recarregarEstado();
      if (this.filaListada() === fila) await this.recarregarDlq();
    });
  }

  protected escolherDlq(evento: Event): void {
    const valor = valorDe(evento);
    if ((FILAS_DLQ as readonly string[]).includes(valor)) this.filaDlq.set(valor as FilaDlq);
  }

  protected escolherModo(evento: Event): void {
    this.modo.set(valorDe(evento) === 'REJECT_REQUEUE' ? 'REJECT_REQUEUE' : 'RETENTAR');
  }

  private async recarregarEstado(): Promise<void> {
    const r = await firstValueFrom(this.api.estado());
    this.estado.set(r.dados);
  }

  private async recarregarDlq(): Promise<void> {
    const fila = this.filaDlq();
    const r = await firstValueFrom(this.api.mensagens(fila, this.quantidadeDlq()));
    this.mensagensDlq.set(r.dados);
    this.filaListada.set(fila);
  }

  private async executar(acao: () => Promise<void>): Promise<void> {
    this.ocupado.set(true);
    this.erro.set(null);
    try {
      await acao();
    } catch (e) {
      this.erro.set(mensagemDeErro(e));
    } finally {
      this.ocupado.set(false);
    }
  }
}
