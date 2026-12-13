import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import {
  AcaoEntrega,
  Declaracao,
  DeclaracaoRequest,
  EstadoFila,
  Obtencao,
  Publicacao,
  Purga,
  Remocao,
  Resultado,
} from '../../core/api/modelos';

@Service()
export class FilasApi {
  private readonly http = inject(HttpClient);

  estado(fila: string) {
    return this.http.get<Resultado<EstadoFila>>('/v1/filas/estado', { params: { fila } });
  }

  declarar(pedido: DeclaracaoRequest) {
    return this.http.post<Resultado<Declaracao>>('/v1/filas/declarar', pedido);
  }

  /** basic.publish pela default exchange ("") com routing key = nome da fila. */
  publicar(fila: string, quantidade: number, prefixo: string) {
    return this.http.post<Resultado<Publicacao>>('/v1/filas/publicar', {
      fila,
      quantidade,
      prefixo,
    });
  }

  obter(fila: string, acao: AcaoEntrega) {
    return this.http.post<Resultado<Obtencao>>('/v1/filas/obter', { fila, acao });
  }

  purgar(fila: string) {
    return this.http.post<Resultado<Purga>>('/v1/filas/purgar', { fila });
  }

  remover(nome: string) {
    return this.http.delete<Resultado<Remocao>>(`/v1/filas/${encodeURIComponent(nome)}`);
  }
}
