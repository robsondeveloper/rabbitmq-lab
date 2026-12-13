import { DestroyRef, Signal, inject, signal } from '@angular/core';

/**
 * Sinal com o horário atual, atualizado a cada `intervaloMs`. Usado para contagens regressivas
 * de TTL no navegador sem consultar o servidor a cada segundo.
 * Deve ser chamado em contexto de injeção (ex.: inicializador de campo de um componente).
 */
export function criarRelogio(intervaloMs = 1000): Signal<number> {
  const agora = signal(Date.now());
  const id = setInterval(() => agora.set(Date.now()), intervaloMs);
  inject(DestroyRef).onDestroy(() => clearInterval(id));
  return agora.asReadonly();
}

/** TTL restante, descontando o tempo decorrido desde que a resposta chegou. */
export function ttlRestante(ttl: number, recebidoEm: number, agora: number): number {
  if (ttl < 0) return ttl;
  return Math.max(0, ttl - Math.floor((agora - recebidoEm) / 1000));
}

/** Segundos que faltam até uma data ISO (nunca negativo). */
export function segundosAte(iso: string | null | undefined, agora: number): number {
  if (!iso) return 0;
  const alvo = Date.parse(iso);
  if (Number.isNaN(alvo)) return 0;
  return Math.max(0, Math.floor((alvo - agora) / 1000));
}
