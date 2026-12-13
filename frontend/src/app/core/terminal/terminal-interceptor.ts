import {
  HttpContextToken,
  HttpErrorResponse,
  HttpInterceptorFn,
  HttpResponse,
} from '@angular/common/http';
import { inject } from '@angular/core';
import { tap } from 'rxjs';
import { Chamada } from '../api/modelos';
import { mensagemDeErro } from '../util/erros';
import { TerminalStore } from './terminal-store';

/**
 * Marque uma requisição com este token para que ela NÃO apareça no terminal
 * (ex.: o badge de saúde, consultado a cada 15 s).
 */
export const SILENCIOSO = new HttpContextToken<boolean>(() => false);

interface ComEnvelope {
  chamadas: Chamada[];
  duracaoMs?: number;
}

export function temEnvelope(corpo: unknown): corpo is ComEnvelope {
  return (
    typeof corpo === 'object' &&
    corpo !== null &&
    Array.isArray((corpo as { chamadas?: unknown }).chamadas)
  );
}

/**
 * Interceptor central: toda resposta da API que traz `chamadas` (sucesso ou erro) é registrada
 * no terminal. Assim nenhuma página precisa lembrar de alimentar o terminal manualmente.
 */
export const terminalInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.context.get(SILENCIOSO) || !req.url.startsWith('/v1')) {
    return next(req);
  }
  const terminal = inject(TerminalStore);
  const base = { metodo: req.method, url: req.urlWithParams };

  return next(req).pipe(
    tap({
      next: (evento) => {
        if (evento instanceof HttpResponse) {
          const corpo: unknown = evento.body;
          terminal.registrar({
            ...base,
            status: evento.status,
            chamadas: temEnvelope(corpo) ? corpo.chamadas : [],
            duracaoMs: temEnvelope(corpo) ? (corpo.duracaoMs ?? null) : null,
            erro: null,
          });
        }
      },
      error: (erro: unknown) => {
        if (erro instanceof HttpErrorResponse) {
          const corpo: unknown = erro.error;
          terminal.registrar({
            ...base,
            status: erro.status || null,
            chamadas: temEnvelope(corpo) ? corpo.chamadas : [],
            duracaoMs: temEnvelope(corpo) ? (corpo.duracaoMs ?? null) : null,
            erro: mensagemDeErro(erro),
          });
        }
      },
    }),
  );
};
