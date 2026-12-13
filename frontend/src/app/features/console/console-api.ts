import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import {
  ConsoleAmqpRequest,
  ConsoleHttpRequest,
  ConsoleResposta,
  Resultado,
} from '../../core/api/modelos';

@Service()
export class ConsoleApi {
  private readonly http = inject(HttpClient);

  /** Qualquer chamada sob /api/ da API de gerenciamento (erros do RabbitMQ voltam como resposta). */
  gerenciamento(pedido: ConsoleHttpRequest) {
    return this.http.post<Resultado<ConsoleResposta>>('/v1/console/http', pedido);
  }

  /** PUBLICAR/OBTER por AMQP como lab_app ou lab_leitor (status = reply code do AMQP). */
  amqp(pedido: ConsoleAmqpRequest) {
    return this.http.post<Resultado<ConsoleResposta>>('/v1/console/amqp', pedido);
  }
}
