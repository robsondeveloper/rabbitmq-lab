import { HttpClient } from '@angular/common/http';
import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { tap } from 'rxjs';
import { TerminalStore } from '../terminal/terminal-store';
import {
  Carga,
  Consumidor,
  ConsumidorRequest,
  EventoConsumidor,
  Remocao,
  Resultado,
} from './modelos';

/** Estado do EventSource da sessão. */
export type EstadoSse = 'desligado' | 'conectando' | 'conectado' | 'reconectando';

const LIMITE_EVENTOS = 200;

/** "sessao-3fa9c1a2e0": um id por tela aberta (o backend aceita [A-Za-z0-9-]{8,64}). */
export function novaSessao(): string {
  const bytes = new Uint8Array(6);
  crypto.getRandomValues(bytes);
  return 'sessao-' + Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

/** Conta os eventos por consumidor e tipo (lógica pura, testada no Vitest). */
export function contarEventos(
  eventos: readonly EventoConsumidor[],
): Record<string, Partial<Record<EventoConsumidor['tipo'], number>>> {
  const contagem: Record<string, Partial<Record<EventoConsumidor['tipo'], number>>> = {};
  for (const evento of eventos) {
    const nome = evento.consumidor ?? '—';
    const porTipo = (contagem[nome] ??= {});
    porTipo[evento.tipo] = (porTipo[evento.tipo] ?? 0) + 1;
  }
  return contagem;
}

/**
 * Consumidores simulados de UMA tela. Forneça nos `providers` do componente: a sessão nasce com a tela e, quando
 * ela é destruída (o aluno sai da tela), fecha o EventSource e apaga os consumidores no backend. O backend também
 * encerra a sessão quando o último assinante do SSE desconecta, então fechar a aba não deixa consumidor órfão.
 *
 * Cada evento que traz `chamada` (basic.deliver, basic.ack, connection.blocked...) vai para o terminal como uma
 * entrada "SSE".
 */
@Injectable()
export class ConsumidoresSessao {
  private readonly http = inject(HttpClient);
  private readonly terminal = inject(TerminalStore);
  private fonte: EventSource | null = null;

  readonly sessao = novaSessao();
  readonly estado = signal<EstadoSse>('desligado');
  readonly eventos = signal<EventoConsumidor[]>([]);
  readonly consumidores = signal<Consumidor[]>([]);
  /** connection.blocked visto pelo backend (evento BLOQUEADO até chegar DESBLOQUEADO). */
  readonly bloqueado = signal<string | null>(null);
  readonly contagem = computed(() => contarEventos(this.eventos()));

  constructor() {
    inject(DestroyRef).onDestroy(() => this.encerrar());
  }

  /** Abre o SSE (idempotente). Chamado antes de iniciar o primeiro consumidor. */
  conectar(): void {
    if (this.fonte || typeof EventSource === 'undefined') return;
    const fonte = new EventSource(
      `/v1/consumidores/eventos?sessao=${encodeURIComponent(this.sessao)}`,
    );
    this.fonte = fonte;
    this.estado.set('conectando');
    fonte.onopen = () => this.estado.set('conectado');
    fonte.onerror = () =>
      this.estado.set(fonte.readyState === EventSource.CLOSED ? 'desligado' : 'reconectando');
    fonte.onmessage = (mensagem: MessageEvent<string>) => {
      let evento: EventoConsumidor;
      try {
        evento = JSON.parse(mensagem.data) as EventoConsumidor;
      } catch {
        return;
      }
      this.receber(evento);
    };
  }

  /** Trata um evento do SSE (público para os testes). */
  receber(evento: EventoConsumidor): void {
    if (evento.tipo === 'PING') return;
    if (evento.tipo === 'BLOQUEADO') this.bloqueado.set(evento.detalhe ?? 'connection.blocked');
    if (evento.tipo === 'DESBLOQUEADO') this.bloqueado.set(null);
    this.eventos.update((lista) => [...lista, evento].slice(-LIMITE_EVENTOS));
    this.atualizarContadores(evento);
    if (evento.chamada) {
      this.terminal.registrar({
        metodo: 'SSE',
        url: `${evento.tipo}${evento.consumidor ? ' · ' + evento.consumidor : ''}`,
        status: evento.chamada.status,
        chamadas: [evento.chamada],
        duracaoMs: null,
        erro: evento.tipo === 'ERRO' ? (evento.detalhe ?? 'erro no consumidor') : null,
      });
    }
  }

  iniciar(pedido: Omit<ConsumidorRequest, 'sessao'>) {
    this.conectar();
    return this.http
      .post<Resultado<Consumidor>>('/v1/consumidores', { ...pedido, sessao: this.sessao })
      .pipe(
        tap((r) =>
          this.consumidores.update((lista) => [
            ...lista.filter((c) => c.nome !== r.dados.nome),
            r.dados,
          ]),
        ),
      );
  }

  /** Recarrega a lista de consumidores da sessão (contadores vindos do backend). */
  listar(): void {
    this.http
      .get<Resultado<Consumidor[]>>('/v1/consumidores', { params: { sessao: this.sessao } })
      .subscribe({ next: (r) => this.consumidores.set(r.dados), error: () => undefined });
  }

  parar(nome: string, abrupto = false) {
    return this.http
      .delete<Resultado<Remocao>>(`/v1/consumidores/${encodeURIComponent(nome)}`, {
        params: { sessao: this.sessao, abrupto },
      })
      .pipe(tap(() => this.consumidores.update((l) => l.filter((c) => c.nome !== nome))));
  }

  pararTodos() {
    return this.http
      .delete<Resultado<Remocao[]>>('/v1/consumidores', { params: { sessao: this.sessao } })
      .pipe(tap(() => this.consumidores.set([])));
  }

  carga(ligado: boolean, porSegundo: number, fila: string) {
    this.conectar();
    return this.http.post<Resultado<Carga>>('/v1/observabilidade/carga', {
      sessao: this.sessao,
      ligado,
      porSegundo,
      fila,
    });
  }

  limparEventos(): void {
    this.eventos.set([]);
  }

  /** Fecha o SSE e apaga os consumidores (ao sair da tela). */
  encerrar(): void {
    if (this.fonte) {
      this.fonte.close();
      this.fonte = null;
      // fetch keepalive: continua mesmo se a tela (ou a aba) estiver sendo fechada
      if (typeof fetch !== 'undefined') {
        void fetch(`/v1/consumidores?sessao=${encodeURIComponent(this.sessao)}`, {
          method: 'DELETE',
          keepalive: true,
        }).catch(() => undefined);
      }
    }
    this.estado.set('desligado');
  }

  private atualizarContadores(evento: EventoConsumidor): void {
    if (!evento.consumidor) return;
    const campo: Partial<Record<EventoConsumidor['tipo'], keyof Consumidor>> = {
      ENTREGA: 'recebidas',
      ACK: 'confirmadas',
      RESPOSTA: 'confirmadas',
      NACK: 'rejeitadas',
      REJEICAO: 'rejeitadas',
      REPUBLICADA: 'rejeitadas',
    };
    const alvo = campo[evento.tipo];
    if (evento.tipo === 'PARADO' || evento.tipo === 'CANCELADO_PELO_BROKER') {
      this.consumidores.update((lista) => lista.filter((c) => c.nome !== evento.consumidor));
      return;
    }
    if (!alvo) return;
    this.consumidores.update((lista) =>
      lista.map((c) => {
        if (c.nome !== evento.consumidor) return c;
        const atualizado = { ...c, [alvo]: (c[alvo] as number) + 1 };
        atualizado.pendentes = Math.max(
          0,
          atualizado.recebidas - atualizado.confirmadas - atualizado.rejeitadas,
        );
        return atualizado;
      }),
    );
  }
}
