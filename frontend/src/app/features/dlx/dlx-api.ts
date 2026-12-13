import { HttpClient, HttpParams } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import {
  EstadoDlx,
  Mensagem,
  Publicacao,
  PublicacaoDlxRequest,
  Purga,
  Resultado,
} from '../../core/api/modelos';

@Service()
export class DlxApi {
  private readonly http = inject(HttpClient);

  /** Filas do cenário de pagamentos/tarefas: papel, argumentos, política e contagens. */
  estado() {
    return this.http.get<Resultado<EstadoDlx>>('/v1/dlx/estado');
  }

  /** basic.publish (default exchange) com confirms e `expiration` opcional. */
  publicar(pedido: PublicacaoDlxRequest) {
    return this.http.post<Resultado<Publicacao>>('/v1/dlx/publicar', pedido);
  }

  /** Espia a DLQ sem consumir (ack_requeue_true); cada mensagem traz o x-death interpretado. */
  mensagens(fila: string, quantidade: number) {
    const params = new HttpParams().set('fila', fila).set('quantidade', quantidade);
    return this.http.get<Resultado<Mensagem[]>>('/v1/dlx/mensagens', { params });
  }

  /** queue.purge: esvazia uma fila para repetir o experimento. */
  purgar(fila: string) {
    return this.http.post<Resultado<Purga>>('/v1/filas/purgar', { fila });
  }
}
