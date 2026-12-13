import { Component, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ConsumidoresSessao } from '../../../core/api/consumidores-sessao';
import {
  Chamada,
  ConsultaFrete,
  ConsultasFrete,
  EventoConsumidor,
  ModoResposta,
} from '../../../core/api/modelos';
import { mensagemDeErro } from '../../../core/util/erros';
import { numeroDe, valorDe } from '../../../core/util/eventos-dom';
import { formatarData, formatarDuracao } from '../../../core/util/formatos';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { RpcApi } from '../rpc-api';

export const FILA_FRETE = 'lab.frete.consultas';
export const NOME_SERVIDOR = 'servidor-frete';
export const MODOS_RESPOSTA: readonly ModoResposta[] = ['FILA_PROPRIA', 'DIRECT_REPLY_TO'];

export const ROTULO_MODO: Record<ModoResposta, string> = {
  FILA_PROPRIA: 'Fila de resposta própria (amq.gen-…)',
  DIRECT_REPLY_TO: 'Direct Reply-To (amq.rabbitmq.reply-to)',
};

export interface ResumoConsultas {
  total: number;
  respondidas: number;
  timeouts: number;
  /** Média das durações das respondidas (null se nenhuma respondeu). */
  mediaMs: number | null;
}

/** Quantas consultas tiveram resposta, quantas deram timeout e a duração média das respondidas. */
export function resumirConsultas(consultas: readonly ConsultaFrete[]): ResumoConsultas {
  const respondidas = consultas.filter((c) => !c.timeout);
  const soma = respondidas.reduce((t, c) => t + c.duracaoMs, 0);
  return {
    total: consultas.length,
    respondidas: respondidas.length,
    timeouts: consultas.length - respondidas.length,
    mediaMs: respondidas.length ? soma / respondidas.length : null,
  };
}

/** "5 de 5 respondidas · média 12 ms" ou "0 de 3 respondidas · 3 timeouts". */
export function textoResumoConsultas(resumo: ResumoConsultas): string {
  const partes = [`${resumo.respondidas} de ${resumo.total} respondidas`];
  if (resumo.mediaMs !== null) partes.push(`média ${formatarDuracao(resumo.mediaMs)}`);
  if (resumo.timeouts) partes.push(`${resumo.timeouts} timeout${resumo.timeouts > 1 ? 's' : ''}`);
  return partes.join(' · ');
}

/** 23.9 → "R$ 23,90"; null → "—". */
export function formatarValor(valor: number | null | undefined): string {
  if (valor === null || valor === undefined) return '—';
  return valor.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
}

/** Quantas vezes cada método AMQP aparece nas chamadas (na ordem da primeira aparição). */
export function contarMetodos(chamadas: readonly Chamada[]): { metodo: string; vezes: number }[] {
  const contagem = new Map<string, number>();
  for (const c of chamadas) contagem.set(c.metodo, (contagem.get(c.metodo) ?? 0) + 1);
  return Array.from(contagem, ([metodo, vezes]) => ({ metodo, vezes }));
}

/** O CEP é aceito pelo backend como 00000-000 ou 00000000. */
export function cepValido(cep: string): boolean {
  return /^\d{5}-?\d{3}$/.test(cep.trim());
}

const ROTULO_EVENTO: Partial<Record<EventoConsumidor['tipo'], string>> = {
  INICIADO: 'servidor ligado',
  ENTREGA: 'pedido recebido',
  RESPOSTA: 'resposta enviada',
  ACK: 'ack',
  PARADO: 'servidor desligado',
  CANCELADO_PELO_BROKER: 'cancelado pelo broker',
  ERRO: 'erro',
};

export function rotuloEventoRpc(tipo: EventoConsumidor['tipo']): string {
  return ROTULO_EVENTO[tipo] ?? tipo.toLowerCase();
}

interface ResultadoModo {
  dados: ConsultasFrete;
  metodos: { metodo: string; vezes: number }[];
}

@Component({
  selector: 'app-rpc-page',
  imports: [PaginaCabecalho, TabelaEndpoints],
  templateUrl: './rpc-page.html',
  styleUrl: './rpc-page.scss',
  providers: [ConsumidoresSessao],
  host: { class: 'pagina', 'data-tipo': 'rpc' },
})
export class RpcPage {
  private readonly api = inject(RpcApi);
  protected readonly sessao = inject(ConsumidoresSessao);

  protected readonly valorDe = valorDe;
  protected readonly numeroDe = numeroDe;
  protected readonly formatarValor = formatarValor;
  protected readonly formatarDuracao = formatarDuracao;
  protected readonly formatarData = formatarData;
  protected readonly rotuloEvento = rotuloEventoRpc;
  protected readonly modos = MODOS_RESPOSTA;
  protected readonly rotuloModo = ROTULO_MODO;

  protected readonly atrasoServidor = signal(200);
  protected readonly cep = signal('78000-000');
  protected readonly pesoKg = signal(2.5);
  protected readonly modo = signal<ModoResposta>('FILA_PROPRIA');
  protected readonly quantidade = signal(5);
  protected readonly timeoutMs = signal(3000);
  protected readonly resultados = signal<Partial<Record<ModoResposta, ResultadoModo>>>({});
  protected readonly ultimoModo = signal<ModoResposta | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected readonly servidor = computed(
    () => this.sessao.consumidores().find((c) => c.nome === NOME_SERVIDOR) ?? null,
  );
  protected readonly cepOk = computed(() => cepValido(this.cep()));
  protected readonly ultimo = computed(() => {
    const modo = this.ultimoModo();
    return modo ? (this.resultados()[modo] ?? null) : null;
  });
  protected readonly resumo = computed(() => {
    const r = this.ultimo();
    return r ? textoResumoConsultas(resumirConsultas(r.dados.consultas)) : null;
  });
  protected readonly comparacao = computed(() => {
    const mapa = this.resultados();
    return MODOS_RESPOSTA.map((m) => ({ modo: m, resultado: mapa[m] ?? null }));
  });
  protected readonly eventosRecentes = computed(() => this.sessao.eventos().slice(-30).reverse());

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'queue.declare (nome vazio, exclusive)',
      cli: '# sem equivalente na CLI: o broker gera o nome amq.gen-... e a fila some com a conexão',
      descricao: 'FILA_PROPRIA: o cliente cria a própria fila de resposta e consome dela.',
    },
    {
      endpoint: 'basic.consume amq.rabbitmq.reply-to (no_ack)',
      cli: '# sem equivalente na CLI: pseudo-fila do Direct Reply-To, consumida no mesmo canal que publica',
      descricao: 'DIRECT_REPLY_TO: nenhuma fila é declarada; a resposta volta direto para o canal.',
    },
    {
      endpoint: 'basic.publish (reply_to, correlation_id)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --routing-key lab.frete.consultas --payload \'{"cep":"78000-000","pesoKg":2.5}\' --properties \'{"reply_to":"amq.gen-...","correlation_id":"frete-1"}\'',
      descricao:
        'O pedido diz para onde responder (reply_to) e leva um id para casar a resposta (correlation_id).',
    },
    {
      endpoint: 'basic.consume lab.frete.consultas (modo FRETE)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list consumers',
      descricao: 'O servidor de frete: calcula e publica a resposta na fila indicada em reply_to.',
    },
    {
      endpoint: 'basic.cancel',
      cli: '# sem equivalente na CLI: encerra o consumidor da fila de resposta',
      descricao: 'Fim da consulta (com resposta ou por timeout no cliente).',
    },
  ];

  protected async ligarServidor(): Promise<void> {
    await this.executar(async () => {
      await firstValueFrom(
        this.sessao.iniciar({
          nome: NOME_SERVIDOR,
          fila: FILA_FRETE,
          prefetch: 10,
          atrasoMs: this.atrasoServidor(),
          modo: 'FRETE',
        }),
      );
    });
  }

  protected async desligarServidor(): Promise<void> {
    await this.executar(async () => {
      await firstValueFrom(this.sessao.parar(NOME_SERVIDOR));
    });
  }

  protected async consultar(): Promise<void> {
    if (!this.cepOk()) {
      this.erro.set('Informe o CEP no formato 00000-000.');
      return;
    }
    const modo = this.modo();
    await this.executar(async () => {
      const r = await firstValueFrom(
        this.api.consultar({
          cep: this.cep().trim(),
          pesoKg: this.pesoKg(),
          modo,
          quantidade: this.quantidade(),
          timeoutMs: this.timeoutMs(),
        }),
      );
      this.resultados.update((mapa) => ({
        ...mapa,
        [modo]: { dados: r.dados, metodos: contarMetodos(r.chamadas) },
      }));
      this.ultimoModo.set(modo);
    });
  }

  protected escolherModo(evento: Event): void {
    this.modo.set(valorDe(evento) === 'DIRECT_REPLY_TO' ? 'DIRECT_REPLY_TO' : 'FILA_PROPRIA');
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
