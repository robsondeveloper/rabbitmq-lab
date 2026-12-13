// Cada tela no estado inicial passa no axe-core no navegador de verdade, com contraste de cores
// (o teste do frontend roda no jsdom, que não calcula cores). Os estados com dados são conferidos
// nos testes de criterios.spec.ts.
import { expect, semViolacoes, test } from './apoio';

const ROTAS = [
  '/',
  '/filas',
  '/roteamento',
  '/rpc',
  '/confiabilidade',
  '/dlx',
  '/quorum',
  '/streams',
  '/fluxo',
  '/observabilidade',
  '/console',
];

for (const rota of ROTAS) {
  test(`${rota} passa no axe (WCAG 2.x A/AA, com contraste)`, async ({ page }) => {
    await page.goto(rota);
    await expect(page.locator('main h1')).toBeVisible();
    // Espera as telas carregarem (as que fazem polling nunca ficam ociosas: o limite de 5 s resolve).
    await page.waitForLoadState('networkidle', { timeout: 5_000 }).catch(() => undefined);
    await semViolacoes(page);
  });
}
