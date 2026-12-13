import { Service, computed, signal } from '@angular/core';
import { ALVOS, AlvoChamada, Chamada } from '../api/modelos';

/**
 * Uma linha do terminal: uma chamada à API do lab e o que ela fez no RabbitMQ (AMQP, stream, API de gerenciamento,
 * Prometheus), ou um evento que chegou pelo SSE dos consumidores simulados (metodo "SSE").
 */
export interface EntradaTerminal {
  id: number;
  hora: Date;
  metodo: string;
  url: string;
  status: number | null;
  chamadas: Chamada[];
  duracaoMs: number | null;
  /** Erro sem envelope (ex.: backend fora do ar). */
  erro: string | null;
}

const LIMITE_ENTRADAS = 150;

/** Ordem fixa dos alvos no resumo do dock. */
export { ALVOS };

export interface TotalAlvo {
  alvo: AlvoChamada;
  total: number;
}

@Service()
export class TerminalStore {
  private sequencia = 0;
  private readonly _entradas = signal<EntradaTerminal[]>([]);

  readonly entradas = this._entradas.asReadonly();
  /** Aberto por padrão em telas largas; no celular começa recolhido para não cobrir a página. */
  readonly aberto = signal(
    typeof window === 'undefined' || window.matchMedia('(min-width: 900px)').matches,
  );

  /** Quantas chamadas cada alvo recebeu (só os que aparecem), para o topo do dock. */
  readonly totaisPorAlvo = computed<TotalAlvo[]>(() => {
    const contagem = new Map<AlvoChamada, number>();
    for (const entrada of this._entradas()) {
      for (const chamada of entrada.chamadas) {
        contagem.set(chamada.alvo, (contagem.get(chamada.alvo) ?? 0) + 1);
      }
    }
    return ALVOS.filter((alvo) => contagem.has(alvo)).map((alvo) => ({
      alvo,
      total: contagem.get(alvo) ?? 0,
    }));
  });

  registrar(entrada: Omit<EntradaTerminal, 'id' | 'hora'>): void {
    const nova: EntradaTerminal = { ...entrada, id: ++this.sequencia, hora: new Date() };
    this._entradas.update((lista) => [...lista, nova].slice(-LIMITE_ENTRADAS));
  }

  limpar(): void {
    this._entradas.set([]);
  }

  alternar(): void {
    this.aberto.update((valor) => !valor);
  }
}
