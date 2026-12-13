import { Component, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ConsumidoresSessao } from '../../../core/api/consumidores-sessao';
import {
  AcaoEntrega,
  Consumidor,
  Declaracao,
  DeclaracaoRequest,
  EstadoFila,
  EventoConsumidor,
  ModoConsumidor,
  Obtencao,
  Publicacao,
  Remocao,
} from '../../../core/api/modelos';
import { mensagemDeErro } from '../../../core/util/erros';
import { marcadoDe, numeroDe, valorDe } from '../../../core/util/eventos-dom';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { FilasApi } from '../filas-api';

export const FILA_TAREFAS = 'lab.tarefas.emails';

export interface OpcaoAcao {
  acao: AcaoEntrega;
  rotulo: string;
  explicacao: string;
}

export const ACOES: readonly OpcaoAcao[] = [
  { acao: 'ACK', rotulo: 'basic.ack', explicacao: 'confirma: a mensagem sai da fila' },
  {
    acao: 'NACK_REQUEUE',
    rotulo: 'basic.nack requeue=true',
    explicacao: 'recusa e devolve à fila: a próxima entrega vem com redelivered=true',
  },
  {
    acao: 'REJECT',
    rotulo: 'basic.reject requeue=false',
    explicacao: 'descarta: com a policy lab-dlx, vai para a DLX (lab.dlq.tarefas)',
  },
  {
    acao: 'REJECT_REQUEUE',
    rotulo: 'basic.reject requeue=true',
    explicacao: 'recusa uma só e devolve à fila (como o nack, mas sem multiple)',
  },
];

export const MODOS_FILA: readonly { modo: ModoConsumidor; rotulo: string }[] = [
  { modo: 'ACK', rotulo: 'ACK: processa e confirma' },
  { modo: 'AUTO_ACK', rotulo: 'AUTO_ACK: sem ack (entregue = esquecida)' },
  { modo: 'REJECT', rotulo: 'REJECT: rejeita sem requeue (vai para a DLX)' },
];

const PADRAO_NOME_FILA = /^(lab|teste)\.[a-z0-9._-]+$/;

/** Mensagem de erro para um nome de fila de teste, ou null se ele for aceito pelo backend. */
export function validarNomeFila(nome: string): string | null {
  const limpo = nome.trim();
  if (!limpo) return 'Informe o nome da fila.';
  if (!/^(lab|teste)\./.test(limpo)) return 'O nome precisa começar com lab. ou teste.';
  if (!PADRAO_NOME_FILA.test(limpo)) {
    return 'Use só minúsculas, números, ponto, hífen e sublinhado.';
  }
  return null;
}

/** Frase que resume um basic.get: o que veio, se foi reentregue e o que aconteceu com a mensagem. */
export function descreverObtencao(obtencao: Obtencao): string {
  if (obtencao.vazia || !obtencao.mensagem) {
    return 'basic.get-empty: a fila estava vazia.';
  }
  const m = obtencao.mensagem;
  const acao = ACOES.find((a) => a.acao === obtencao.acao);
  const reentrega = m.redelivered ? ' (redelivered=true: já foi entregue antes)' : '';
  const restantes = obtencao.restantes === null ? '' : ` Restam ${obtencao.restantes} na fila.`;
  return `"${m.corpo}"${reentrega} → ${acao ? acao.rotulo : obtencao.acao}.${restantes}`;
}

/** O que o resultado da declaração ensina sobre as flags escolhidas. */
export function explicarDeclaracao(pedido: DeclaracaoRequest, declaracao: Declaracao): string {
  if (!declaracao.existeAposFecharConexao) {
    if (pedido.exclusiva) {
      return 'Exclusiva: a fila pertencia à conexão que a declarou e sumiu quando ela fechou.';
    }
    return 'A fila não existe mais depois que a conexão fechou.';
  }
  const partes: string[] = ['A fila continua existindo depois que a conexão fechou'];
  if (pedido.autoDelete) {
    partes.push(
      'auto-delete só apaga quando o último consumidor sai (e ela nunca teve consumidor)',
    );
  }
  partes.push(
    pedido.duravel
      ? 'durável: sobrevive a um reinício do broker'
      : 'transiente: some num reinício do broker',
  );
  return partes.join('; ') + '.';
}

/** Linha legível de um evento de consumidor: "consumidor-A · ENTREGA email-3 (redelivered)". */
export function descreverEvento(evento: EventoConsumidor): string {
  const quem = evento.consumidor ?? 'broker';
  const corpo = evento.mensagem ? ` ${evento.mensagem.corpo}` : '';
  const reentrega = evento.mensagem?.redelivered ? ' (redelivered)' : '';
  const detalhe = evento.detalhe ? ` · ${evento.detalhe}` : '';
  return `${quem} · ${evento.tipo}${corpo}${reentrega}${detalhe}`;
}

/** Percentual (inteiro) das entregas que cada consumidor recebeu. */
export function parcelaRecebida(consumidores: readonly Consumidor[]): Record<string, number> {
  const total = consumidores.reduce((soma, c) => soma + c.recebidas, 0);
  const saida: Record<string, number> = {};
  for (const c of consumidores) {
    saida[c.nome] = total ? Math.round((c.recebidas / total) * 100) : 0;
  }
  return saida;
}

@Component({
  selector: 'app-filas-page',
  imports: [PaginaCabecalho, TabelaEndpoints],
  providers: [ConsumidoresSessao],
  templateUrl: './filas-page.html',
  styleUrl: './filas-page.scss',
  host: { class: 'pagina', 'data-tipo': 'fila' },
})
export class FilasPage {
  private readonly api = inject(FilasApi);
  protected readonly sessao = inject(ConsumidoresSessao);

  protected readonly fila = FILA_TAREFAS;
  protected readonly acoes = ACOES;
  protected readonly modos = MODOS_FILA;
  protected readonly valorDe = valorDe;
  protected readonly numeroDe = numeroDe;
  protected readonly marcadoDe = marcadoDe;
  protected readonly descreverEvento = descreverEvento;

  // Estado da fila
  protected readonly estado = signal<EstadoFila | null>(null);
  protected readonly lendoEstado = signal(false);
  protected readonly erro = signal<string | null>(null);

  // Publicar / purgar
  protected readonly quantidade = signal(20);
  protected readonly publicacao = signal<Publicacao | null>(null);
  protected readonly mensagemPurga = signal<string | null>(null);
  protected readonly ocupadoFila = signal(false);

  // basic.get
  protected readonly acao = signal<AcaoEntrega>('NACK_REQUEUE');
  protected readonly obtencoes = signal<Obtencao[]>([]);
  protected readonly obtendo = signal(false);
  protected readonly ultimaObtencao = computed(() => this.obtencoes()[0] ?? null);
  protected readonly descricaoObtencao = computed(() => {
    const o = this.ultimaObtencao();
    return o ? descreverObtencao(o) : '';
  });

  // Consumidores simulados
  protected readonly prefetch = signal(10);
  protected readonly atrasoA = signal(1500);
  protected readonly atrasoB = signal(200);
  protected readonly modo = signal<ModoConsumidor>('ACK');
  protected readonly ligando = signal(false);
  protected readonly erroConsumidores = signal<string | null>(null);
  protected readonly parcelas = computed(() => parcelaRecebida(this.sessao.consumidores()));
  protected readonly ultimosEventos = computed(() =>
    this.sessao
      .eventos()
      .filter((e) => e.fila === null || e.fila === FILA_TAREFAS)
      .slice(-40)
      .reverse(),
  );

  // Declarar fila de teste
  protected readonly nomeTeste = signal('teste.minha-fila');
  protected readonly duravel = signal(true);
  protected readonly exclusiva = signal(false);
  protected readonly autoDelete = signal(false);
  protected readonly declarando = signal(false);
  protected readonly declaracao = signal<{ pedido: DeclaracaoRequest; dados: Declaracao } | null>(
    null,
  );
  protected readonly remocao = signal<Remocao | null>(null);
  protected readonly erroDeclaracao = signal<string | null>(null);
  protected readonly erroNome = computed(() => validarNomeFila(this.nomeTeste()));
  protected readonly explicacao = computed(() => {
    const d = this.declaracao();
    return d ? explicarDeclaracao(d.pedido, d.dados) : '';
  });

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'queue.declare',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin declare queue --name teste.minha-fila --type classic --durable true --auto-delete false',
      descricao:
        'Cria a fila (idempotente) com durable, exclusive e auto-delete. Exclusiva não existe na CLI: pertence a uma conexão AMQP.',
    },
    {
      endpoint: 'basic.publish (exchange "")',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --routing-key lab.tarefas.emails --payload email-1',
      descricao:
        'Publica pela default exchange: a routing key é o nome da fila, sem binding explícito.',
    },
    {
      endpoint: 'basic.get + basic.ack/nack/reject',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin get messages --queue lab.tarefas.emails --count 1 --ack-mode reject_requeue_true',
      descricao:
        'Puxa UMA mensagem (polling) e decide: confirmar, devolver (requeue) ou descartar.',
    },
    {
      endpoint: 'basic.qos + basic.consume',
      cli: '# sem equivalente na CLI: o consumidor fica inscrito e o broker empurra até "prefetch" mensagens sem ack',
      descricao:
        'Assinatura: o broker empurra as mensagens (basic.deliver) até o limite do prefetch.',
    },
    {
      endpoint: 'queue.purge',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin purge queue --name lab.tarefas.emails',
      descricao: 'Apaga as mensagens prontas (as que estão com consumidores, sem ack, ficam).',
    },
    {
      endpoint: 'GET /api/queues/lab/<fila>',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/queues/lab/lab.tarefas.emails'",
      descricao: 'Estado da fila: prontas, sem ack, consumidores e o prefetch de cada um.',
    },
  ];

  constructor() {
    this.atualizarEstado();
  }

  protected atualizarEstado(): void {
    this.lendoEstado.set(true);
    this.api.estado(FILA_TAREFAS).subscribe({
      next: (r) => {
        this.estado.set(r.dados);
        this.lendoEstado.set(false);
      },
      error: (e) => {
        this.erro.set(mensagemDeErro(e));
        this.lendoEstado.set(false);
      },
    });
  }

  protected publicar(): void {
    this.ocupadoFila.set(true);
    this.erro.set(null);
    this.mensagemPurga.set(null);
    const quantidade = Math.max(1, Math.min(1000, Math.round(this.quantidade())));
    this.api.publicar(FILA_TAREFAS, quantidade, 'email').subscribe({
      next: (r) => {
        this.publicacao.set(r.dados);
        this.ocupadoFila.set(false);
        this.atualizarEstado();
      },
      error: (e) => {
        this.erro.set(mensagemDeErro(e));
        this.ocupadoFila.set(false);
      },
    });
  }

  protected purgar(): void {
    this.ocupadoFila.set(true);
    this.erro.set(null);
    this.publicacao.set(null);
    this.api.purgar(FILA_TAREFAS).subscribe({
      next: (r) => {
        this.mensagemPurga.set(`queue.purge removeu ${r.dados.removidas} mensagens prontas.`);
        this.ocupadoFila.set(false);
        this.atualizarEstado();
      },
      error: (e) => {
        this.erro.set(mensagemDeErro(e));
        this.ocupadoFila.set(false);
      },
    });
  }

  protected obter(): void {
    this.obtendo.set(true);
    this.erro.set(null);
    this.api.obter(FILA_TAREFAS, this.acao()).subscribe({
      next: (r) => {
        this.obtencoes.update((lista) => [r.dados, ...lista].slice(0, 8));
        this.obtendo.set(false);
      },
      error: (e) => {
        this.erro.set(mensagemDeErro(e));
        this.obtendo.set(false);
      },
    });
  }

  protected async ligarConsumidores(): Promise<void> {
    this.ligando.set(true);
    this.erroConsumidores.set(null);
    try {
      if (this.sessao.consumidores().length) await firstValueFrom(this.sessao.pararTodos());
      const comum = { fila: FILA_TAREFAS, prefetch: this.prefetch(), modo: this.modo() };
      await firstValueFrom(
        this.sessao.iniciar({ ...comum, nome: 'consumidor-A', atrasoMs: this.atrasoA() }),
      );
      await firstValueFrom(
        this.sessao.iniciar({ ...comum, nome: 'consumidor-B', atrasoMs: this.atrasoB() }),
      );
      this.atualizarEstado();
    } catch (e) {
      this.erroConsumidores.set(mensagemDeErro(e));
    } finally {
      this.ligando.set(false);
    }
  }

  protected async pararConsumidores(): Promise<void> {
    this.erroConsumidores.set(null);
    try {
      await firstValueFrom(this.sessao.pararTodos());
      this.atualizarEstado();
    } catch (e) {
      this.erroConsumidores.set(mensagemDeErro(e));
    }
  }

  protected declarar(): void {
    if (this.erroNome()) return;
    const pedido: DeclaracaoRequest = {
      nome: this.nomeTeste().trim(),
      duravel: this.duravel(),
      exclusiva: this.exclusiva(),
      autoDelete: this.autoDelete(),
    };
    this.declarando.set(true);
    this.erroDeclaracao.set(null);
    this.remocao.set(null);
    this.declaracao.set(null);
    this.api.declarar(pedido).subscribe({
      next: (r) => {
        this.declaracao.set({ pedido, dados: r.dados });
        this.declarando.set(false);
      },
      error: (e) => {
        this.erroDeclaracao.set(mensagemDeErro(e));
        this.declarando.set(false);
      },
    });
  }

  protected removerTeste(): void {
    if (this.erroNome()) return;
    this.declarando.set(true);
    this.erroDeclaracao.set(null);
    this.api.remover(this.nomeTeste().trim()).subscribe({
      next: (r) => {
        this.remocao.set(r.dados);
        this.declaracao.set(null);
        this.declarando.set(false);
      },
      error: (e) => {
        this.erroDeclaracao.set(mensagemDeErro(e));
        this.declarando.set(false);
      },
    });
  }
}
