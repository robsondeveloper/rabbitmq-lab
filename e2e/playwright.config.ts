import { defineConfig, devices } from '@playwright/test';

// Critérios de aceite do rabbitmq-lab conferidos pela interface, num Chromium de verdade.
// O lab precisa estar no ar e preparado: docker compose up -d --build, na raiz.
export default defineConfig({
  testDir: './tests',
  // Os testes mexem nas mesmas filas e alguns param e religam nós do cluster: um de cada vez.
  workers: 1,
  fullyParallel: false,
  timeout: 240_000,
  expect: { timeout: 30_000 },
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env.LAB_URL ?? 'http://localhost:25000',
    locale: 'pt-BR',
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 } } }],
});
