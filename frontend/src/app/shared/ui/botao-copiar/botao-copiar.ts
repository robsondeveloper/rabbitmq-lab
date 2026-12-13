import { Component, DestroyRef, inject, input, signal } from '@angular/core';

/** Botão "Copiar" que usa a Clipboard API e confirma a cópia para leitores de tela. */
@Component({
  selector: 'app-botao-copiar',
  template: `
    <button type="button" class="botao botao--mini" (click)="copiar()" [attr.aria-label]="rotulo()">
      {{ copiado() ? 'Copiado!' : 'Copiar' }}
    </button>
    <span class="sr-only" aria-live="polite">{{
      copiado() ? 'Copiado para a área de transferência' : ''
    }}</span>
  `,
  host: { class: 'botao-copiar' },
  styles: `
    :host {
      display: inline-flex;
    }
  `,
})
export class BotaoCopiar {
  readonly texto = input.required<string>();
  readonly rotulo = input('Copiar para a área de transferência');

  protected readonly copiado = signal(false);
  private timer: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.timer));
  }

  protected async copiar(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.texto());
      this.copiado.set(true);
      clearTimeout(this.timer);
      this.timer = setTimeout(() => this.copiado.set(false), 1800);
    } catch {
      this.copiado.set(false);
    }
  }
}
