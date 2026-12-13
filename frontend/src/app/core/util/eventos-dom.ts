/** Valor de um input, select ou textarea a partir do evento. */
export function valorDe(evento: Event): string {
  return (evento.target as HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement).value;
}

/** Número de um input (NaN vira o padrão). */
export function numeroDe(evento: Event, padrao = 0): number {
  const n = Number(valorDe(evento));
  return Number.isFinite(n) ? n : padrao;
}

/** Estado de um checkbox a partir do evento. */
export function marcadoDe(evento: Event): boolean {
  return (evento.target as HTMLInputElement).checked;
}
