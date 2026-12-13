// Critérios de aceite específicos do rabbitmq-lab (labs-spec/07-rabbitmq-lab.md, seção 10), um por teste,
// mais o preparar idempotente e o bloqueio do console. Alguns testes param e religam nós do cluster com
// `docker compose` (o backend não controla containers): rode com o lab no ar, a partir de e2e/.
import { execFileSync } from 'node:child_process';
import { resolve } from 'node:path';
import type { APIRequestContext, Page } from '@playwright/test';
import { clicar, expect, semViolacoes, test } from './apoio';

const RAIZ = resolve(import.meta.dirname, '../..');
const GERENCIAMENTO = 'http://localhost:21672';
const ADMIN = { Authorization: 'Basic ' + Buffer.from('lab_admin:lab_admin_senha').toString('base64') };

function compose(...args: string[]): string {
  return execFileSync('docker', ['compose', ...args], { cwd: RAIZ, encoding: 'utf8', timeout: 240_000 });
}

/** As CLIs que o terminal mostra (o botão "copiar" de cada chamada tem a CLI no nome acessível). */
async function clis(page: Page): Promise<string[]> {
  const rotulos = await page
    .locator('app-terminal-dock button.copiar')
    .evaluateAll((botoes) => botoes.map((b) => b.getAttribute('aria-label') ?? ''));
  return rotulos.map((r) => r.replace(/^Copiar a CLI: /, ''));
}

/** Roda uma linha `docker exec -it ...` do terminal (sem TTY: -i no lugar de -it). */
function rodar(cli: string): string {
  expect(cli).toMatch(/^docker exec -it rabbitmq-lab-/);
  return execFileSync('sh', ['-c', cli.replace(/^docker exec -it /, 'docker exec -i ') + ' 2>&1'], {
    encoding: 'utf8',
    timeout: 60_000,
  });
}

async function fila(request: APIRequestContext, nome: string): Promise<{ messages?: number; consumers?: number } | null> {
  const resposta = await request.get(`${GERENCIAMENTO}/api/queues/lab/${encodeURIComponent(nome)}`, { headers: ADMIN });
  return resposta.ok() ? ((await resposta.json()) as { messages?: number; consumers?: number }) : null;
}

/**
 * Quantas mensagens a fila tem AGORA (até 100): lê com POST /api/queues/.../get e devolve todas (ack_requeue_true).
 * Os números de GET /api/queues atrasam até 5 s (collect_statistics_interval) e enganariam os testes.
 */
async function contar(request: APIRequestContext, nome: string): Promise<number> {
  const resposta = await request.post(`${GERENCIAMENTO}/api/queues/lab/${encodeURIComponent(nome)}/get`, {
    headers: ADMIN,
    data: { count: 100, ackmode: 'ack_requeue_true', encoding: 'auto' },
  });
  return resposta.ok() ? ((await resposta.json()) as unknown[]).length : -1;
}

async function purgar(request: APIRequestContext, nome: string): Promise<void> {
  await request.post('/v1/filas/purgar', { data: { fila: nome } });
}

/** Espera os três nós de pé e o lab ATIVO (depois de parar ou reiniciar nós). */
async function aguardarClusterInteiro(request: APIRequestContext): Promise<void> {
  await expect
    .poll(
      async () => {
        const saude = await request.get('/v1/sistema/saude').catch(() => null);
        return saude?.ok() ? ((await saude.json()) as { dados: { estado: string } }).dados.estado : 'sem resposta';
      },
      { timeout: 180_000, intervals: [2_000] },
    )
    .toBe('ATIVO');
}

test('o cluster de 3 nós se forma sozinho e o Início mostra os três running', async ({ page }) => {
  await page.goto('/');
  const nos = page.locator('table tbody tr').filter({ hasText: /rabbit@rabbitmq-\d/ });
  await expect(nos).toHaveCount(3);
  for (const n of [1, 2, 3]) {
    await expect(nos.filter({ hasText: `rabbit@rabbitmq-${n}` })).toContainText('running');
  }
  await expect(page.getByText('Khepri', { exact: false }).first()).toBeVisible();
  await semViolacoes(page);
});

test('o preparar é idempotente: a segunda execução diz "já existia" em todos os passos', async ({ page }) => {
  await page.goto('/');
  await clicar(page, 'Preparar dados');
  const resumo = page.locator('.passos-preparacao');
  await expect(resumo).toContainText('52 passos');
  await expect(resumo).toContainText('0 criados, 0 atualizados, 52 já');
  await semViolacoes(page);
});

test('a CLI do terminal (rabbitmqadmin v2) reproduz a declaração e a publicação', async ({ page, request }) => {
  const nome = `teste.e2e-cli-${Date.now() % 100000}`;
  await page.goto('/filas');
  await page.getByLabel('Nome da fila').fill(nome);
  await clicar(page, 'Declarar fila');
  await expect(page.locator('main')).toContainText(nome);
  await expect
    .poll(async () => (await clis(page)).some((c) => c.includes(`declare queue --name ${nome}`)))
    .toBe(true);
  const declarar = (await clis(page)).find((c) => c.includes(`declare queue --name ${nome}`));

  // Apaga a fila e recria só com a CLI copiada do terminal
  await request.delete(`/v1/filas/${nome}`);
  expect(await fila(request, nome)).toBeNull();
  rodar(declarar!);
  expect(await fila(request, nome)).not.toBeNull();
  await request.delete(`/v1/filas/${nome}`);

  // Publicação: a mesma routing key pela CLI chega na mesma fila
  await purgar(request, 'lab.pedidos.sp');
  await page.goto('/roteamento');
  await page.getByLabel('Routing key', { exact: true }).fill('pedido.criado.sp');
  await clicar(page, 'Publicar mensagem');
  await expect(page.locator('main')).toContainText('lab.pedidos.sp');
  const ehPublicacao = (c: string) => c.includes('publish message') && c.includes('pedido.criado.sp');
  await expect.poll(async () => (await clis(page)).some(ehPublicacao)).toBe(true);
  const publicar = (await clis(page)).find(ehPublicacao);
  await expect.poll(() => contar(request, 'lab.pedidos.sp'), { timeout: 15_000 }).toBe(1);
  rodar(publicar!);
  await expect.poll(() => contar(request, 'lab.pedidos.sp'), { timeout: 15_000 }).toBe(2);
  await purgar(request, 'lab.pedidos.sp');
  await purgar(request, 'lab.auditoria');
});

test('consumidores simulados entregam por SSE sem travar e param ao sair da tela', async ({ page, request }) => {
  await purgar(request, 'lab.tarefas.emails');
  await page.goto('/filas');
  await page.getByLabel('Prefetch').fill('1');
  await clicar(page, 'Ligar consumidores A e B');
  await expect.poll(async () => (await fila(request, 'lab.tarefas.emails'))?.consumers, { timeout: 15_000 }).toBe(2);
  await clicar(page, 'Publicar tarefas');
  // Os eventos chegam pelo SSE e vão para o terminal como entradas "SSE"
  await expect(page.locator('app-terminal-dock').getByText('SSE').first()).toBeVisible();
  // Enquanto consome, o backend continua respondendo
  const inicio = Date.now();
  expect((await request.get('/v1/sistema/saude')).ok()).toBe(true);
  expect(Date.now() - inicio).toBeLessThan(5_000);
  await semViolacoes(page);

  // Sair da tela encerra a sessão: o broker fica sem consumidores na fila
  await page.getByRole('link', { name: /Início e visão geral/ }).click();
  await expect(page.locator('main h1')).toBeVisible();
  await expect.poll(async () => (await fila(request, 'lab.tarefas.emails'))?.consumers, { timeout: 30_000 }).toBe(0);
  await purgar(request, 'lab.tarefas.emails');
});

test('a DLQ recebe por TTL, por rejeição e por delivery-limit, com o x-death legível', async ({ page, request }) => {
  // A fila de espera também: uma sobra dela voltaria para lab.pagamentos no meio do teste
  for (const nome of ['lab.pagamentos', 'lab.pagamentos.espera', 'lab.dlq.pagamentos']) await purgar(request, nome);
  await page.goto('/dlx');

  // 1) TTL por mensagem: sem consumidor, a mensagem expira e vai para a DLQ
  await page.getByLabel('Expiração (ms)').fill('500');
  await clicar(page, 'Publicar com TTL');
  await expect.poll(() => contar(request, 'lab.dlq.pagamentos'), { timeout: 30_000 }).toBe(1);

  // 2) Retentar até o limite e então rejeitar: passa pela fila de espera (TTL 5 s) e morre por "rejected"
  await page.getByLabel('Modo').selectOption('RETENTAR');
  await page.getByLabel('Máx. tentativas').fill('1');
  await page.getByLabel('Atraso (ms)').fill('0');
  await clicar(page, 'Iniciar consumidor');
  await clicar(page, 'Publicar mensagem venenosa');
  await expect.poll(() => contar(request, 'lab.dlq.pagamentos'), { timeout: 30_000 }).toBe(2);
  await clicar(page, 'Parar consumidor');

  // 3) Rejeitar com requeue até passar do delivery-limit (5) da quorum queue
  await page.getByLabel('Modo').selectOption('REJECT_REQUEUE');
  await clicar(page, 'Iniciar consumidor');
  await clicar(page, 'Publicar mensagem venenosa');
  await expect.poll(() => contar(request, 'lab.dlq.pagamentos'), { timeout: 30_000 }).toBe(3);
  await clicar(page, 'Parar consumidor');

  await page.locator('select').filter({ has: page.locator('option[value="lab.dlq.tarefas"]') }).selectOption('lab.dlq.pagamentos');
  await clicar(page, 'Listar mensagens da DLQ');
  const resumos = page.locator('.dlq__resumo');
  await expect(resumos).toHaveCount(3);
  await expect(resumos.filter({ hasText: 'expired' })).toHaveCount(2); // a 1ª e a retentada (que passou pela espera)
  await expect(resumos.filter({ hasText: 'rejected' })).toHaveCount(1);
  await expect(resumos.filter({ hasText: 'delivery_limit' })).toHaveCount(1);
  await semViolacoes(page);
  await purgar(request, 'lab.dlq.pagamentos');
});

test('a matriz de durabilidade mostra a perda esperada após docker compose restart rabbitmq-1', async ({ page, request }) => {
  await page.goto('/confiabilidade');
  await page.getByLabel('Mensagens por combinação').fill('5');
  await clicar(page, 'Publicar em cada combinação');
  const celulas = page.locator('.celula');
  await expect(celulas).toHaveCount(4);
  await expect(celulas.filter({ hasText: 'lab.demo.duravel-persistente' })).toContainText(/\d+ mensagem/);

  compose('restart', 'rabbitmq-1');
  await aguardarClusterInteiro(request);

  await clicar(page, 'Recarregar matriz');
  await expect(page.getByText('reiniciou', { exact: true })).toBeVisible();
  await expect(page.getByText('como esperado', { exact: true })).toHaveCount(4);
  await expect(celulas.filter({ hasText: 'lab.demo.transiente-persistente' })).toContainText('fila não existe');
  await expect(celulas.filter({ hasText: 'lab.demo.transiente-transiente' })).toContainText('fila não existe');
  await expect(celulas.filter({ hasText: 'lab.demo.duravel-transiente' })).toContainText('0 mensagem');
  await semViolacoes(page);

  // Devolve as filas transientes (o preparar recria o que sumiu)
  await request.post('/v1/sistema/preparar', { data: {} });
});

test('a quorum queue aceita publicações com um nó parado e para sem quórum', async ({ page, request }) => {
  await purgar(request, 'lab.pedidos.quorum');
  const estado = (await (await request.get('/v1/quorum/estado')).json()) as { dados: { lider: string } };
  const lider = estado.dados.lider.replace('rabbit@', '');
  const outros = ['rabbitmq-1', 'rabbitmq-2', 'rabbitmq-3'].filter((n) => n !== lider);
  // O segundo nó parado nunca é o 1 (o backend do compose alcança os três, mas a tela e o terminal ficam mais claros)
  const segundo = outros.find((n) => n !== 'rabbitmq-1') ?? outros[0];
  try {
    compose('stop', lider);
    await page.goto('/quorum');
    await expect(page.locator('main')).toContainText('2 de 3');
    await page.getByLabel('Pedidos a publicar').fill('10');
    await clicar(page, 'Publicar pedidos');
    await expect(page.locator('main')).toContainText(/10 confirmad/);
    await expect(page.locator('main .erro-msg')).toHaveCount(0);

    compose('stop', segundo);
    await expect(page.locator('main')).toContainText('1 de 3', { timeout: 60_000 });
    await clicar(page, 'Publicar pedidos');
    await expect(page.locator('main .erro-msg')).toContainText(/quórum/i, { timeout: 60_000 });
  } finally {
    compose('start', lider, segundo);
    await aguardarClusterInteiro(request);
  }
  await expect.poll(() => contar(request, 'lab.pedidos.quorum'), { timeout: 60_000 }).toBeGreaterThanOrEqual(10);
  await purgar(request, 'lab.pedidos.quorum');
  // Se o nó 1 foi um dos parados, as filas transientes da matriz (que vivem nele) sumiram: o preparar as recria
  await request.post('/v1/sistema/preparar', { data: {} });
});

test('o console bloqueia apagar o vhost padrão e o lab_leitor não publica', async ({ page }) => {
  await page.goto('/console');
  await clicar(page, 'DELETE /api/vhosts/%2F');
  await clicar(page, 'Enviar');
  await expect(page.locator('main')).toContainText('Bloqueado pelo lab (403)');
  await clicar(page, 'AMQP (publicar/obter)');
  await clicar(page, 'lab_leitor tenta publicar');
  await clicar(page, 'Executar');
  await expect(page.locator('main')).toContainText('ACCESS_REFUSED');
  await semViolacoes(page);
});
