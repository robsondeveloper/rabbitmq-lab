import { HttpErrorResponse } from '@angular/common/http';

interface Violacao {
  field?: string;
  message?: string;
}

/** Transforma qualquer erro HTTP numa frase que explica o que aconteceu. */
export function mensagemDeErro(erro: unknown): string {
  if (!(erro instanceof HttpErrorResponse)) {
    return erro instanceof Error ? erro.message : 'Erro inesperado.';
  }
  if (erro.status === 0) {
    return 'Sem resposta do backend. Confira se ele está rodando na porta 28880.';
  }
  const corpo: unknown = erro.error;
  if (typeof corpo === 'object' && corpo !== null) {
    const { mensagem, violations } = corpo as { mensagem?: unknown; violations?: unknown };
    if (typeof mensagem === 'string' && mensagem) {
      return mensagem;
    }
    if (Array.isArray(violations) && violations.length > 0) {
      return (violations as Violacao[]).map((v) => v.message ?? 'valor inválido').join(' · ');
    }
  }
  if (erro.status === 502 || erro.status === 504) {
    return `O backend não respondeu (HTTP ${erro.status}). Ele ainda pode estar subindo.`;
  }
  return `Falha na requisição (HTTP ${erro.status}).`;
}

/** Status HTTP de um erro (0 se não for uma resposta HTTP). */
export function statusDoErro(erro: unknown): number {
  return erro instanceof HttpErrorResponse ? erro.status : 0;
}
