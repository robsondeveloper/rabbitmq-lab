import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { ConsultaFreteRequest, ConsultasFrete, Resultado } from '../../core/api/modelos';

@Service()
export class RpcApi {
  private readonly http = inject(HttpClient);

  /** Faz `quantidade` consultas de frete por request/reply e espera cada resposta até `timeoutMs`. */
  consultar(pedido: ConsultaFreteRequest) {
    return this.http.post<Resultado<ConsultasFrete>>('/v1/rpc/consultar', pedido);
  }
}
