import { HttpClient, HttpContext } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import {
  EstadoStreams,
  LeituraStream,
  LeituraStreamRequest,
  PublicacaoStream,
  Resultado,
} from '../../core/api/modelos';
import { SILENCIOSO } from '../../core/terminal/terminal-interceptor';

@Service()
export class StreamsApi {
  private readonly http = inject(HttpClient);

  /** Stream lab.eventos e as partições do super stream. `silencioso` = fora do terminal (recarga automática). */
  estado(silencioso = false) {
    return this.http.get<Resultado<EstadoStreams>>('/v1/streams/estado', {
      context: new HttpContext().set(SILENCIOSO, silencioso),
    });
  }

  publicar(quantidade: number, superStream: boolean) {
    return this.http.post<Resultado<PublicacaoStream>>('/v1/streams/publicar', {
      quantidade,
      superStream,
    });
  }

  ler(pedido: LeituraStreamRequest) {
    return this.http.post<Resultado<LeituraStream>>('/v1/streams/ler', pedido);
  }
}
