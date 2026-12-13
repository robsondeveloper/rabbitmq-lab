/** Duração em segundos para leitura humana: 45s, 2min 5s, 3h 10min, 2d 4h. */
export function formatarSegundos(segundos: number | null | undefined): string {
  if (segundos === null || segundos === undefined || Number.isNaN(segundos)) return '—';
  if (segundos <= 0) return '0s';
  const s = Math.floor(segundos);
  if (s < 60) return `${s}s`;
  const minutos = Math.floor(s / 60);
  const resto = s % 60;
  if (minutos < 60) return resto ? `${minutos}min ${resto}s` : `${minutos}min`;
  const horas = Math.floor(minutos / 60);
  if (horas < 24) return minutos % 60 ? `${horas}h ${minutos % 60}min` : `${horas}h`;
  const dias = Math.floor(horas / 24);
  return horas % 24 ? `${dias}d ${horas % 24}h` : `${dias}d`;
}

/** Duração em ms com precisão adequada à escala (0.42 ms, 12 ms, 1503 ms). */
export function formatarDuracao(ms: number | null | undefined): string {
  if (ms === null || ms === undefined || Number.isNaN(ms)) return '—';
  if (ms < 1) return `${ms.toFixed(2)} ms`;
  if (ms < 10) return `${ms.toFixed(1)} ms`;
  return `${Math.round(ms)} ms`;
}

/** Faixa de latência usada para colorir durações. */
export function faixaLatencia(ms: number | null): 'rapida' | 'media' | 'lenta' {
  if (ms === null || ms < 30) return 'rapida';
  if (ms < 300) return 'media';
  return 'lenta';
}

/**
 * Largura (0–100%) de uma barra de latência em escala logarítmica:
 * 0,1 ms ≈ 0% e 3000 ms ≈ 100%. Em escala linear, 2 ms nem apareceria ao lado de 1500 ms.
 */
export function larguraLatencia(ms: number | null): number {
  if (ms === null || ms <= 0) return 0;
  const min = Math.log10(0.1);
  const max = Math.log10(3000);
  const valor = (Math.log10(ms) - min) / (max - min);
  return Math.max(2, Math.min(100, valor * 100));
}

/** Esconde um valor sensível como o terminal do lab: os 4 primeiros caracteres + "••••". */
export function mascarar(valor: string | null | undefined, visiveis = 4): string {
  if (!valor) return '';
  if (valor.length < 8) return '••••';
  return valor.slice(0, visiveis) + '••••';
}

/** Data/hora curta em pt-BR a partir de ISO-8601 ou de segundos desde a época (claims exp/iat). */
export function formatarData(valor: string | number | null | undefined): string {
  if (valor === null || valor === undefined || valor === '') return '—';
  const data = typeof valor === 'number' ? new Date(valor * 1000) : new Date(valor);
  if (Number.isNaN(data.getTime())) return String(valor);
  return data.toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'medium' });
}

/** Tenta formatar um texto como JSON indentado; devolve o próprio texto se não for JSON. */
export function formatarJson(valor: unknown): string {
  if (valor === null || valor === undefined) return '';
  if (typeof valor !== 'string') return JSON.stringify(valor, null, 2);
  try {
    return JSON.stringify(JSON.parse(valor), null, 2);
  } catch {
    return valor;
  }
}

/** Faixa de um status HTTP para colorir: 2xx ok, 401/403 negado, outros 4xx/5xx erro. */
export function faixaStatus(
  status: number | null | undefined,
): 'ok' | 'neutro' | 'negado' | 'erro' {
  if (status === null || status === undefined) return 'neutro';
  if (status >= 200 && status < 300) return 'ok';
  if (status === 401 || status === 403) return 'negado';
  if (status >= 400) return 'erro';
  return 'neutro';
}

/** Tamanho em bytes para leitura humana: 512 B, 4,0 KB, 11,0 MB (base 1024, como o RabbitMQ mostra memória e disco). */
export function formatarBytes(bytes: number | null | undefined): string {
  if (bytes === null || bytes === undefined || Number.isNaN(bytes)) return '—';
  if (bytes < 1024) return `${bytes} B`;
  const unidades = ['KB', 'MB', 'GB', 'TB'];
  let valor = bytes / 1024;
  let i = 0;
  while (valor >= 1024 && i < unidades.length - 1) {
    valor /= 1024;
    i++;
  }
  return `${valor.toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 })} ${unidades[i]}`;
}
