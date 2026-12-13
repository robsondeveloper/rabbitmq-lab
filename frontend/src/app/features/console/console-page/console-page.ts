import { Component, computed, inject, signal } from '@angular/core';
import {
  ConsoleAmqpRequest,
  ConsoleHttpRequest,
  ConsoleResposta,
  OperacaoAmqp,
} from '../../../core/api/modelos';
import { mensagemDeErro, statusDoErro } from '../../../core/util/erros';
import { valorDe } from '../../../core/util/eventos-dom';
import { faixaStatus, formatarJson } from '../../../core/util/formatos';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { ConsoleApi } from '../console-api';

export const METODOS_HTTP = ['GET', 'PUT', 'POST', 'DELETE'] as const;
export type MetodoHttp = (typeof METODOS_HTTP)[number];

export type UsuarioAmqp = ConsoleAmqpRequest['usuario'];
export const USUARIOS_AMQP: readonly UsuarioAmqp[] = ['lab_app', 'lab_leitor'];

export interface ExemploHttp {
  rotulo: string;
  metodo: MetodoHttp;
  caminho: string;
  corpo?: string;
}

export const EXEMPLOS_HTTP: readonly ExemploHttp[] = [
  { rotulo: 'GET /api/queues/lab', metodo: 'GET', caminho: '/api/queues/lab' },
  { rotulo: 'GET /api/bindings/lab', metodo: 'GET', caminho: '/api/bindings/lab' },
  { rotulo: 'GET /api/overview', metodo: 'GET', caminho: '/api/overview' },
  { rotulo: 'GET /api/permissions', metodo: 'GET', caminho: '/api/permissions' },
  { rotulo: 'DELETE /api/vhosts/%2F', metodo: 'DELETE', caminho: '/api/vhosts/%2F' },
];

export interface ExemploAmqp {
  rotulo: string;
  pedido: ConsoleAmqpRequest;
}

export const EXEMPLOS_AMQP: readonly ExemploAmqp[] = [
  {
    rotulo: 'lab_app publica pedido.criado.sp',
    pedido: {
      operacao: 'PUBLICAR',
      usuario: 'lab_app',
      exchange: 'lab.pedidos',
      routingKey: 'pedido.criado.sp',
      fila: null,
      corpo: '{"pedido": 2001}',
    },
  },
  {
    rotulo: 'lab_leitor tenta publicar',
    pedido: {
      operacao: 'PUBLICAR',
      usuario: 'lab_leitor',
      exchange: 'lab.pedidos',
      routingKey: 'pedido.criado.sp',
      fila: null,
      corpo: '{"pedido": 2002}',
    },
  },
  {
    rotulo: 'lab_leitor obtém de lab.auditoria',
    pedido: { operacao: 'OBTER', usuario: 'lab_leitor', fila: 'lab.auditoria' },
  },
];

/**
 * Separa o caminho digitado em caminho e query string:
 * "/api/queues/lab?columns=name" → { caminho: "/api/queues/lab", query: "columns=name" }.
 */
export function separarCaminho(texto: string): { caminho: string; query: string } {
  const limpo = texto.trim();
  const i = limpo.indexOf('?');
  return i < 0
    ? { caminho: limpo, query: '' }
    : { caminho: limpo.slice(0, i), query: limpo.slice(i + 1) };
}

/** Erro de formato do caminho (o backend aceita só /api/... sem ".."), ou null se estiver ok. */
export function validarCaminho(texto: string): string | null {
  const { caminho } = separarCaminho(texto);
  if (!caminho) return 'Informe o caminho, ex.: /api/queues/lab.';
  if (!caminho.startsWith('/api/')) return 'O caminho precisa começar com /api/.';
  if (caminho.split('/').includes('..')) return 'Caminhos com ".." não são aceitos.';
  return null;
}

/** Monta o pedido AMQP só com os campos que a operação usa. */
export function montarPedidoAmqp(
  operacao: OperacaoAmqp,
  usuario: UsuarioAmqp,
  campos: { exchange: string; routingKey: string; fila: string; corpo: string },
): ConsoleAmqpRequest {
  if (operacao === 'OBTER') return { operacao, usuario, fila: campos.fila.trim() };
  return {
    operacao,
    usuario,
    exchange: campos.exchange.trim(),
    routingKey: campos.routingKey.trim(),
    fila: null,
    corpo: campos.corpo,
  };
}

interface RespostaExibida {
  origem: string;
  resposta: ConsoleResposta;
}

@Component({
  selector: 'app-console-page',
  imports: [PaginaCabecalho, TabelaEndpoints],
  templateUrl: './console-page.html',
  styleUrl: './console-page.scss',
  host: { class: 'pagina', 'data-tipo': 'api' },
})
export class ConsolePage {
  private readonly api = inject(ConsoleApi);

  protected readonly valorDe = valorDe;
  protected readonly faixaStatus = faixaStatus;
  protected readonly metodos = METODOS_HTTP;
  protected readonly usuarios = USUARIOS_AMQP;
  protected readonly exemplosHttp = EXEMPLOS_HTTP;
  protected readonly exemplosAmqp = EXEMPLOS_AMQP;

  protected readonly aba = signal<'HTTP' | 'AMQP'>('HTTP');

  // HTTP
  protected readonly metodo = signal<MetodoHttp>('GET');
  protected readonly caminho = signal('/api/queues/lab');
  protected readonly corpo = signal('');
  protected readonly erroCaminho = computed(() => validarCaminho(this.caminho()));

  // AMQP
  protected readonly operacao = signal<OperacaoAmqp>('PUBLICAR');
  protected readonly usuario = signal<UsuarioAmqp>('lab_app');
  protected readonly exchange = signal('lab.pedidos');
  protected readonly routingKey = signal('pedido.criado.sp');
  protected readonly fila = signal('lab.auditoria');
  protected readonly corpoAmqp = signal('{"pedido": 2001}');

  protected readonly resultado = signal<RespostaExibida | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly bloqueado = signal(false);
  protected readonly respostaFormatada = computed(() => {
    const r = this.resultado();
    return r?.resposta.resposta ? formatarJson(r.resposta.resposta) : '';
  });

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'GET /api/queues/lab',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/queues/lab'",
      descricao: 'As filas do vhost lab com todas as estatísticas (o que a interface web mostra).',
    },
    {
      endpoint: 'GET /api/bindings/lab',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list bindings',
      descricao: 'Todos os bindings, inclusive os implícitos da default exchange (source "").',
    },
    {
      endpoint: 'basic.publish (como lab_app/lab_leitor)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --exchange lab.pedidos --routing-key pedido.criado.sp --payload x',
      descricao:
        'Publica com o usuário escolhido: o lab_leitor recebe 403 ACCESS_REFUSED (sem write).',
    },
    {
      endpoint: 'basic.get + basic.ack',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin get messages --queue lab.auditoria --count 1 --ack-mode ack_requeue_false',
      descricao: 'Obtém uma mensagem da fila e a confirma (o lab_leitor tem read em lab.*).',
    },
    {
      endpoint: 'POST /v1/console/http · /v1/console/amqp',
      cli: 'curl -s -X POST \'http://localhost:28880/v1/console/http\' -H \'Content-Type: application/json\' -d \'{"metodo":"GET","caminho":"/api/queues/lab"}\'',
      descricao: 'O backend do lab: aplica a lista de bloqueio e repassa ao RabbitMQ.',
    },
  ];

  protected usarExemploHttp(exemplo: ExemploHttp): void {
    this.metodo.set(exemplo.metodo);
    this.caminho.set(exemplo.caminho);
    this.corpo.set(exemplo.corpo ?? '');
  }

  protected usarExemploAmqp(exemplo: ExemploAmqp): void {
    const p = exemplo.pedido;
    this.operacao.set(p.operacao);
    this.usuario.set(p.usuario);
    if (p.exchange) this.exchange.set(p.exchange);
    if (p.routingKey) this.routingKey.set(p.routingKey);
    if (p.fila) this.fila.set(p.fila);
    if (p.corpo) this.corpoAmqp.set(p.corpo);
  }

  protected enviarHttp(): void {
    if (this.erroCaminho()) return;
    const corpo = this.corpo().trim();
    const pedido: ConsoleHttpRequest = {
      metodo: this.metodo(),
      caminho: this.caminho().trim(),
      corpo: corpo ? this.corpo() : null,
    };
    this.iniciar();
    this.api.gerenciamento(pedido).subscribe({
      next: (r) => this.concluir(`${pedido.metodo} ${pedido.caminho}`, r.dados),
      error: (e) => this.falhar(e),
    });
  }

  protected executarAmqp(): void {
    const pedido = montarPedidoAmqp(this.operacao(), this.usuario(), {
      exchange: this.exchange(),
      routingKey: this.routingKey(),
      fila: this.fila(),
      corpo: this.corpoAmqp(),
    });
    const alvo =
      pedido.operacao === 'OBTER'
        ? `de ${pedido.fila}`
        : `em ${pedido.exchange || '""'} / ${pedido.routingKey}`;
    this.iniciar();
    this.api.amqp(pedido).subscribe({
      next: (r) => this.concluir(`${pedido.operacao} ${alvo} como ${pedido.usuario}`, r.dados),
      error: (e) => this.falhar(e),
    });
  }

  private iniciar(): void {
    this.ocupado.set(true);
    this.erro.set(null);
    this.bloqueado.set(false);
    this.resultado.set(null);
  }

  private concluir(origem: string, resposta: ConsoleResposta): void {
    this.resultado.set({ origem, resposta });
    this.ocupado.set(false);
  }

  private falhar(e: unknown): void {
    this.bloqueado.set(statusDoErro(e) === 403);
    this.erro.set(mensagemDeErro(e));
    this.ocupado.set(false);
  }
}
