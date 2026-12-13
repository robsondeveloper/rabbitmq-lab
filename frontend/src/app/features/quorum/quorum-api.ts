import { HttpClient, HttpContext } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { Consumo, EstadoQuorum, Publicacao, Resultado } from '../../core/api/modelos';
import { SILENCIOSO } from '../../core/terminal/terminal-interceptor';

@Service()
export class QuorumApi {
  private readonly http = inject(HttpClient);

  /**
   * Líder, membros e nós de lab.pedidos.quorum. Com `silencioso`, a consulta não aparece no terminal
   * (a atualização automática a cada 3 s encheria o terminal).
   */
  estado(silencioso = false) {
    const context = new HttpContext().set(SILENCIOSO, silencioso);
    return this.http.get<Resultado<EstadoQuorum>>('/v1/quorum/estado', { context });
  }

  /** confirm.select + N × basic.publish persistente; sem quórum, 503. */
  publicar(quantidade: number) {
    return this.http.post<Resultado<Publicacao>>('/v1/quorum/publicar', { quantidade });
  }

  /** basic.get + basic.ack até N mensagens. */
  consumir(quantidade: number) {
    return this.http.post<Resultado<Consumo>>('/v1/quorum/consumir', { quantidade });
  }
}
