import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import {
  Interrupcao,
  Matriz,
  ModoInterrupcao,
  PublicacaoMatriz,
  Resultado,
} from '../../core/api/modelos';

@Service()
export class ConfiabilidadeApi {
  private readonly http = inject(HttpClient);

  /** As 4 filas lab.demo.* contadas com queue.declare passivo + o uptime do nó 1. */
  matriz() {
    return this.http.get<Resultado<Matriz>>('/v1/confiabilidade/matriz');
  }

  /** Recria as filas que sumiram e publica `quantidade` mensagens em cada combinação. */
  publicar(quantidade: number, confirmacoes: boolean) {
    return this.http.post<Resultado<PublicacaoMatriz>>('/v1/confiabilidade/publicar', {
      quantidade,
      confirmacoes,
    });
  }

  /** Consome de lab.demo.duravel-persistente, processa `processar` e derruba o canal. */
  interromper(modo: ModoInterrupcao, processar: number) {
    return this.http.post<Resultado<Interrupcao>>('/v1/confiabilidade/interromper', {
      modo,
      processar,
    });
  }
}
