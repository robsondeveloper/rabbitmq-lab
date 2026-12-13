import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import {
  BindingRequest,
  BindingTopologia,
  Remocao,
  Resultado,
  Roteamento,
  RoteamentoRequest,
  Topologia,
} from '../../core/api/modelos';

@Service()
export class RoteamentoApi {
  private readonly http = inject(HttpClient);

  topologia() {
    return this.http.get<Resultado<Topologia>>('/v1/roteamento/topologia');
  }

  publicar(pedido: RoteamentoRequest) {
    return this.http.post<Resultado<Roteamento>>('/v1/roteamento/publicar', pedido);
  }

  criarBinding(pedido: BindingRequest) {
    return this.http.post<Resultado<BindingTopologia>>('/v1/roteamento/bindings', pedido);
  }

  removerBinding(pedido: BindingRequest) {
    return this.http.post<Resultado<Remocao>>('/v1/roteamento/bindings/remover', pedido);
  }
}
