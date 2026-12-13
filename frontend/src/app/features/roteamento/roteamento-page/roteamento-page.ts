import { Component, computed, inject, signal } from '@angular/core';
import {
  BindingRequest,
  BindingTopologia,
  ExchangeTopologia,
  Roteamento,
  RoteamentoRequest,
  Topologia,
} from '../../../core/api/modelos';
import { mensagemDeErro } from '../../../core/util/erros';
import { marcadoDe, valorDe } from '../../../core/util/eventos-dom';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { RoteamentoApi } from '../roteamento-api';

export const ROUTING_KEYS_SUGERIDAS: readonly string[] = [
  'pedido.criado.sp',
  'pedido.cancelado.rj',
  'pagamento.aprovado.sp',
  'pedido.criado.rj',
  'entrega.saiu.mg',
];

/** Exchanges internas que não interessam ao roteamento (super stream). */
const OCULTAS = ['lab.eventos-particionados'];

/**
 * Lê cabeçalhos digitados como "chave=valor", um por linha (linhas vazias são ignoradas).
 * Devolve o mapa ou uma mensagem de erro com a linha problemática.
 */
export function lerCabecalhos(texto: string): { valor: Record<string, string> } | { erro: string } {
  const valor: Record<string, string> = {};
  const linhas = texto.split('\n');
  for (let i = 0; i < linhas.length; i++) {
    const linha = linhas[i].trim();
    if (!linha) continue;
    const igual = linha.indexOf('=');
    if (igual <= 0) return { erro: `Linha ${i + 1}: use chave=valor (ex.: uf=sp).` };
    valor[linha.slice(0, igual).trim()] = linha.slice(igual + 1).trim();
  }
  return { valor };
}

/** Como o binding casa: a routing key (direct/topic), "todas" (fanout) ou os cabeçalhos (headers). */
export function descreverBinding(binding: BindingTopologia, tipoExchange: string): string {
  if (tipoExchange === 'fanout') return 'qualquer mensagem (fanout ignora a routing key)';
  if (tipoExchange === 'headers') {
    const args = binding.argumentos;
    const modo = typeof args['x-match'] === 'string' ? args['x-match'] : 'all';
    const pares = Object.entries(args)
      .filter(([chave]) => !chave.startsWith('x-'))
      .map(([chave, v]) => `${chave}=${String(v)}`);
    return `x-match=${modo}: ${pares.join(', ') || '(nenhum cabeçalho)'}`;
  }
  return binding.routingKey === '' ? '"" (vazia)' : binding.routingKey;
}

/** Filas que receberam a mensagem (contagem depois > antes). */
export function filasQueReceberam(roteamento: Roteamento): string[] {
  return roteamento.entregas.filter((e) => e.recebeu).map((e) => e.fila);
}

/** Frase que resume o destino da publicação. */
export function resumirRoteamento(roteamento: Roteamento): string {
  const filas = filasQueReceberam(roteamento);
  if (roteamento.devolvida) {
    return `Devolvida pelo broker (basic.return ${roteamento.devolvida.codigo} ${roteamento.devolvida.texto}): nenhuma fila casou e mandatory=true.`;
  }
  if (roteamento.viaAlternateExchange) {
    return `Nenhum binding casou: a alternate exchange recebeu e entregou em ${filas.join(', ') || 'nenhuma fila'}.`;
  }
  if (!filas.length) {
    return 'Nenhuma fila recebeu: sem mandatory nem alternate exchange, a mensagem sumiu em silêncio.';
  }
  return `Roteada para ${filas.length} ${filas.length === 1 ? 'fila' : 'filas'}: ${filas.join(', ')}.`;
}

@Component({
  selector: 'app-roteamento-page',
  imports: [PaginaCabecalho, TabelaEndpoints],
  templateUrl: './roteamento-page.html',
  styleUrl: './roteamento-page.scss',
  host: { class: 'pagina', 'data-tipo': 'exchange' },
})
export class RoteamentoPage {
  private readonly api = inject(RoteamentoApi);

  protected readonly valorDe = valorDe;
  protected readonly marcadoDe = marcadoDe;
  protected readonly descreverBinding = descreverBinding;
  protected readonly sugestoes = ROUTING_KEYS_SUGERIDAS;

  protected readonly topologia = signal<Topologia | null>(null);
  protected readonly lendo = signal(false);
  protected readonly erroTopologia = signal<string | null>(null);

  protected readonly exchanges = computed<ExchangeTopologia[]>(() =>
    (this.topologia()?.exchanges ?? []).filter((e) => !OCULTAS.includes(e.nome)),
  );
  protected readonly filas = computed(() =>
    (this.topologia()?.filas ?? []).filter((f) => !f.nome.startsWith('lab.eventos')),
  );

  // Publicar
  protected readonly exchange = signal('lab.pedidos');
  protected readonly routingKey = signal('pedido.criado.sp');
  protected readonly corpo = signal('{"pedido": 1001, "uf": "sp"}');
  protected readonly mandatory = signal(true);
  protected readonly cabecalhosTexto = signal('tipo=pedido\nuf=sp');
  protected readonly publicando = signal(false);
  protected readonly roteamento = signal<Roteamento | null>(null);
  protected readonly erroPublicar = signal<string | null>(null);
  protected readonly tipoExchange = computed(
    () => this.exchanges().find((e) => e.nome === this.exchange())?.tipo ?? '',
  );
  protected readonly resumo = computed(() => {
    const r = this.roteamento();
    return r ? resumirRoteamento(r) : '';
  });

  // Bindings
  protected readonly bindingExchange = signal('lab.pedidos');
  protected readonly bindingFila = signal('lab.pedidos.rj');
  protected readonly bindingRoutingKey = signal('pedido.*.rj');
  protected readonly alterandoBinding = signal(false);
  protected readonly mensagemBinding = signal<string | null>(null);
  protected readonly erroBinding = signal<string | null>(null);

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'GET /api/exchanges/lab · /api/bindings/lab',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list bindings',
      descricao: 'A topologia: exchanges, seus argumentos e os bindings para as filas.',
    },
    {
      endpoint: 'exchange.declare',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin declare exchange --name lab.pedidos --type topic --durable true',
      descricao:
        'Cria a exchange (direct, fanout, topic ou headers), com alternate-exchange opcional.',
    },
    {
      endpoint: 'queue.bind / queue.unbind',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin declare binding --source lab.pedidos --destination-type queue --destination lab.pedidos.rj --routing-key "pedido.*.rj"',
      descricao:
        'Liga (ou desliga) uma fila a uma exchange com um padrão de routing key ou cabeçalhos.',
    },
    {
      endpoint: 'confirm.select + basic.publish (mandatory)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --exchange lab.pedidos --routing-key pedido.criado.sp --payload \'{"pedido":1001}\'',
      descricao:
        'Publica com confirmação do broker; com mandatory, pede a devolução se nenhuma fila casar.',
    },
    {
      endpoint: 'basic.return',
      cli: '# sem equivalente na CLI: o broker devolve ao publicador (312 NO_ROUTE) a mensagem mandatory sem rota',
      descricao: 'Chega ao canal do publicador antes do basic.ack da confirmação.',
    },
    {
      endpoint: 'queue.declare (passive)',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/queues/lab/lab.pedidos.sp?columns=messages'",
      descricao:
        'Conta as mensagens das filas candidatas antes e depois, para mostrar quem recebeu.',
    },
  ];

  constructor() {
    this.carregar();
  }

  protected carregar(): void {
    this.lendo.set(true);
    this.erroTopologia.set(null);
    this.api.topologia().subscribe({
      next: (r) => {
        this.topologia.set(r.dados);
        this.lendo.set(false);
      },
      error: (e) => {
        this.erroTopologia.set(mensagemDeErro(e));
        this.lendo.set(false);
      },
    });
  }

  protected publicar(): void {
    const pedido: RoteamentoRequest = {
      exchange: this.exchange(),
      routingKey: this.routingKey().trim(),
      corpo: this.corpo(),
      mandatory: this.mandatory(),
    };
    if (this.tipoExchange() === 'headers') {
      const lidos = lerCabecalhos(this.cabecalhosTexto());
      if ('erro' in lidos) {
        this.erroPublicar.set(lidos.erro);
        return;
      }
      pedido.cabecalhos = lidos.valor;
    }
    this.publicando.set(true);
    this.erroPublicar.set(null);
    this.roteamento.set(null);
    this.api.publicar(pedido).subscribe({
      next: (r) => {
        this.roteamento.set(r.dados);
        this.publicando.set(false);
        this.carregar();
      },
      error: (e) => {
        this.erroPublicar.set(mensagemDeErro(e));
        this.publicando.set(false);
      },
    });
  }

  protected criarBinding(): void {
    this.alterarBinding(true);
  }

  protected removerBinding(): void {
    this.alterarBinding(false);
  }

  private alterarBinding(criar: boolean): void {
    const pedido: BindingRequest = {
      exchange: this.bindingExchange(),
      fila: this.bindingFila(),
      routingKey: this.bindingRoutingKey().trim(),
      argumentos: {},
    };
    this.alterandoBinding.set(true);
    this.erroBinding.set(null);
    this.mensagemBinding.set(null);
    const descricao = `${pedido.exchange} → ${pedido.fila} (${pedido.routingKey || '""'})`;
    const fim = (mensagem: string) => {
      this.mensagemBinding.set(mensagem);
      this.alterandoBinding.set(false);
      this.carregar();
    };
    const falha = (e: unknown) => {
      this.erroBinding.set(mensagemDeErro(e));
      this.alterandoBinding.set(false);
    };
    if (criar) {
      this.api.criarBinding(pedido).subscribe({
        next: () => fim(`queue.bind: binding ${descricao} criado.`),
        error: falha,
      });
    } else {
      this.api.removerBinding(pedido).subscribe({
        next: (r) =>
          fim(
            r.dados.removido
              ? `queue.unbind: binding ${descricao} removido.`
              : `O binding ${descricao} não existia.`,
          ),
        error: falha,
      });
    }
  }
}
