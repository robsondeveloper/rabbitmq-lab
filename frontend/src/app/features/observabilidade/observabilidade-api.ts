import { HttpClient, HttpContext } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { Metricas, Painel, Resultado } from '../../core/api/modelos';
import { SILENCIOSO } from '../../core/terminal/terminal-interceptor';

export type CaminhoPrometheus = '/metrics' | '/metrics/per-object';

@Service()
export class ObservabilidadeApi {
  private readonly http = inject(HttpClient);

  /** `silencioso` = fora do terminal (atualização periódica). */
  painel(silencioso = false) {
    return this.http.get<Resultado<Painel>>('/v1/observabilidade/painel', {
      context: new HttpContext().set(SILENCIOSO, silencioso),
    });
  }

  prometheus(caminho: CaminhoPrometheus, filtro: string) {
    const params: Record<string, string> = { caminho };
    if (filtro.trim()) params['filtro'] = filtro.trim();
    return this.http.get<Resultado<Metricas>>('/v1/observabilidade/prometheus', { params });
  }
}
