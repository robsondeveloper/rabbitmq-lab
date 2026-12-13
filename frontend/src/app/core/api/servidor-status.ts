import { HttpClient, HttpContext } from '@angular/common/http';
import { DestroyRef, Service, inject, signal } from '@angular/core';
import { SILENCIOSO } from '../terminal/terminal-interceptor';
import { EstadoSaude, Resultado, Saude } from './modelos';

export type EstadoServidor = EstadoSaude | 'VERIFICANDO';

const INTERVALO_MS = 15_000;

/** Consulta /v1/sistema/saude periodicamente (silencioso, fora do terminal) para o badge de status. */
@Service()
export class ServidorStatus {
  private readonly http = inject(HttpClient);

  readonly estado = signal<EstadoServidor>('VERIFICANDO');
  readonly versao = signal<string | null>(null);
  readonly latenciaMs = signal<number | null>(null);

  constructor() {
    this.verificar();
    const timer = setInterval(() => this.verificar(), INTERVALO_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  /** Pode ser chamado pelas páginas depois de preparar/recriar para atualizar o badge na hora. */
  verificar(): void {
    this.http
      .get<Resultado<Saude>>('/v1/sistema/saude', {
        context: new HttpContext().set(SILENCIOSO, true),
      })
      .subscribe({
        next: (r) => {
          this.estado.set(r.dados.estado);
          this.versao.set(r.dados.versao);
          this.latenciaMs.set(r.dados.latenciaMs);
        },
        error: () => {
          this.estado.set('INDISPONIVEL');
          this.latenciaMs.set(null);
        },
      });
  }
}
