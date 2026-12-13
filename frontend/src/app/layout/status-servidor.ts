import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ServidorStatus } from '../core/api/servidor-status';
import { formatarDuracao } from '../core/util/formatos';

/** Badge com o estado do SeaweedFS (via backend). Sem os buckets do lab, vira um link para o Início (Preparar). */
@Component({
  selector: 'app-status-servidor',
  imports: [RouterLink],
  template: `
    @if (status.estado() === 'DEGRADADO') {
      <a routerLink="/" class="badge-status" data-estado="DEGRADADO" [attr.title]="dica">
        <span class="ponto" aria-hidden="true"></span>
        <span>degradado · preparar</span>
      </a>
    } @else {
      <span class="badge-status" [attr.data-estado]="status.estado()" [attr.title]="dica">
        <span class="ponto" aria-hidden="true"></span>
        <span>{{ texto() }}</span>
      </span>
    }
  `,
  host: { role: 'status' },
  styles: `
    .badge-status {
      display: inline-flex;
      align-items: center;
      gap: 7px;
      padding: 3px 10px 3px 8px;
      border-radius: 999px;
      font-family: var(--fonte-mono);
      font-size: 0.74rem;
      font-weight: 600;
      background: var(--superficie-2);
      color: var(--tinta-2);
      white-space: nowrap;
      text-decoration: none;
    }
    .ponto {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      background: var(--tinta-3);
    }
    [data-estado='ATIVO'] {
      background: var(--ok-fundo);
      color: var(--ok);
    }
    [data-estado='ATIVO'] .ponto {
      background: var(--ok);
      box-shadow: 0 0 0 3px color-mix(in srgb, var(--ok) 22%, transparent);
    }
    [data-estado='DEGRADADO'] {
      background: var(--alerta-fundo);
      color: var(--alerta);
    }
    [data-estado='DEGRADADO'] .ponto {
      background: var(--alerta);
    }
    a[data-estado='DEGRADADO']:hover {
      text-decoration: underline;
    }
    [data-estado='INDISPONIVEL'] {
      background: var(--perigo-fundo);
      color: var(--perigo);
    }
    [data-estado='INDISPONIVEL'] .ponto {
      background: var(--perigo);
    }
  `,
})
export class StatusServidor {
  protected readonly status = inject(ServidorStatus);
  protected readonly dica =
    'Estado do master, do gateway S3 e dos buckets do lab, atualizado a cada 15 s (fora do terminal)';

  protected readonly texto = computed(() => {
    switch (this.status.estado()) {
      case 'ATIVO': {
        const versao = this.status.versao();
        return `ativo${versao ? ' · v' + versao : ''} · ${formatarDuracao(this.status.latenciaMs())}`;
      }
      case 'INDISPONIVEL':
        return 'SeaweedFS/backend offline';
      default:
        return 'verificando…';
    }
  });
}
