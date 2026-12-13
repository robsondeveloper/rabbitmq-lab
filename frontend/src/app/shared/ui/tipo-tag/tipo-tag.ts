import { Component, computed, input } from '@angular/core';
import { ROTULO_TIPO, TipoModulo } from '../../../core/modulos';

/** Etiqueta com a cor e o nome da área do lab (SISTEMA, REGO, BUNDLE...). */
@Component({
  selector: 'app-tipo-tag',
  template: `{{ texto() }}`,
  host: {
    class: 'tipo-tag',
    '[attr.data-tipo]': 'tipo()',
  },
  styles: `
    :host {
      display: inline-block;
      min-width: 5.4em;
      padding: 1px 6px;
      border-radius: 4px;
      font-family: var(--fonte-mono);
      font-size: 0.68rem;
      font-weight: 700;
      letter-spacing: 0.05em;
      text-align: center;
      color: var(--cor-tipo);
      background: color-mix(in srgb, var(--cor-tipo) 11%, white);
      border: 1px solid color-mix(in srgb, var(--cor-tipo) 28%, white);
      line-height: 1.6;
      white-space: nowrap;
    }
  `,
})
export class TipoTag {
  readonly tipo = input.required<TipoModulo>();
  /** Texto alternativo; por padrão usa o rótulo do tipo. */
  readonly rotulo = input<string>();

  protected readonly texto = computed(() => this.rotulo() ?? ROTULO_TIPO[this.tipo()]);
}
