import AxeBuilder from '@axe-core/playwright';
import { expect, test as base, type Page } from '@playwright/test';

/** Todo teste falha se a página registrar erro no console do navegador. */
export const test = base.extend<{ errosConsole: string[] }>({
  errosConsole: [
    async ({ page }, use) => {
      const erros: string[] = [];
      page.on('pageerror', (e) => erros.push(e.message));
      page.on('console', (m) => {
        // Respostas 4xx esperadas (ex.: o 403 do console, o AccessDenied, a URL expirada) aparecem como erro de rede
        if (m.type() === 'error' && !m.text().startsWith('Failed to load resource')) erros.push(m.text());
      });
      await use(erros);
      expect(erros, 'erros no console do navegador').toEqual([]);
    },
    { auto: true },
  ],
});
export { expect };

/** Clica num botão pelo nome acessível exato. */
export async function clicar(page: Page, nome: string): Promise<void> {
  await page.getByRole('button', { name: nome, exact: true }).click();
}


/** axe-core no navegador de verdade (com contraste de cores): WCAG 2.0, 2.1 e 2.2 A/AA e boas práticas. */
export async function semViolacoes(page: Page): Promise<void> {
  const resultado = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'])
    .analyze();
  const violacoes = resultado.violations.map(
    (v) => `${v.id} (${v.impact}) x${v.nodes.length}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(' | ')}`,
  );
  expect(violacoes, `violações do axe em ${page.url()}`).toEqual([]);
}
