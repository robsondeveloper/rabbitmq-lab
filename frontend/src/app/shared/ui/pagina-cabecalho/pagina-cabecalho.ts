import { Component, input } from '@angular/core';
import { TipoModulo } from '../../../core/modulos';
import { TipoTag } from '../tipo-tag/tipo-tag';

/**
 * Cabeçalho padrão das páginas: a área do lab + o caminho que a página mais usa,
 * o título e um parágrafo de abertura (conteúdo projetado).
 */
@Component({
  selector: 'app-pagina-cabecalho',
  imports: [TipoTag],
  template: `
    <p class="chave-linha">
      <app-tipo-tag [tipo]="tipo()" />
      <code>{{ caminho() }}</code>
    </p>
    <h1>{{ titulo() }}</h1>
    <div class="abertura"><ng-content /></div>
  `,
  styleUrl: './pagina-cabecalho.scss',
  host: { '[attr.data-tipo]': 'tipo()' },
})
export class PaginaCabecalho {
  readonly tipo = input.required<TipoModulo>();
  readonly caminho = input.required<string>();
  readonly titulo = input.required<string>();
}
