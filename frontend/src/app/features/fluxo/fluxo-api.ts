import { HttpClient, HttpContext } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import {
  Alarmes,
  Consumo,
  EstadoFila,
  FilaPrioridade,
  Publicacao,
  Resultado,
} from '../../core/api/modelos';
import { SILENCIOSO } from '../../core/terminal/terminal-interceptor';

function contexto(silencioso: boolean): HttpContext {
  return new HttpContext().set(SILENCIOSO, silencioso);
}

@Service()
export class FluxoApi {
  private readonly http = inject(HttpClient);

  publicarPrioridade(fila: FilaPrioridade, normais: number, vip: number) {
    return this.http.post<Resultado<Publicacao>>('/v1/fluxo/prioridade/publicar', {
      fila,
      normais,
      vip,
    });
  }

  consumirPrioridade(fila: FilaPrioridade) {
    return this.http.post<Resultado<Consumo>>('/v1/fluxo/prioridade/consumir', { fila });
  }

  alarmes(silencioso = false) {
    return this.http.get<Resultado<Alarmes>>('/v1/fluxo/alarmes', {
      context: contexto(silencioso),
    });
  }

  /** Corpo `{}` obrigatório: POST sem Content-Type JSON recebe 415. */
  publicarTeste() {
    return this.http.post<Resultado<Publicacao>>('/v1/fluxo/publicar-teste', {});
  }

  estadoFila(fila: string, silencioso = false) {
    return this.http.get<Resultado<EstadoFila>>('/v1/filas/estado', {
      params: { fila },
      context: contexto(silencioso),
    });
  }

  publicarNaFila(fila: string, quantidade: number, prefixo: string) {
    return this.http.post<Resultado<Publicacao>>('/v1/filas/publicar', {
      fila,
      quantidade,
      prefixo,
    });
  }
}
