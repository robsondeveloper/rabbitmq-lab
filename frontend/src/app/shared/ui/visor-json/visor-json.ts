import { Component, computed, input } from '@angular/core';
import { formatarJson } from '../../../core/util/formatos';
import { BotaoCopiar } from '../botao-copiar/botao-copiar';

/** JSON indentado num bloco escuro, recolhível, com botão de copiar. */
@Component({
  selector: 'app-visor-json',
  imports: [BotaoCopiar],
  template: `
    <details [open]="aberto()">
      <summary>{{ rotulo() }}</summary>
      <div class="copiar">
        <app-botao-copiar [texto]="texto()" [rotulo]="'Copiar ' + rotulo()" />
      </div>
      <pre class="bloco-codigo" tabindex="0">{{ texto() }}</pre>
    </details>
  `,
  styles: `
    :host {
      display: block;
      min-width: 0;
    }
    details {
      position: relative;
    }
    .copiar {
      position: absolute;
      top: -2px;
      right: 0;
    }
    pre {
      margin-top: 8px;
    }
  `,
})
export class VisorJson {
  readonly valor = input.required<unknown>();
  readonly rotulo = input('JSON');
  readonly aberto = input(false);

  protected readonly texto = computed(() => formatarJson(this.valor()));
}
