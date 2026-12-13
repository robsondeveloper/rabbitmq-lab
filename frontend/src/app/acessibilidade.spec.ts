import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import axe from 'axe-core';
import { App } from './app';
import { routes } from './app.routes';
import { terminalInterceptor } from './core/terminal/terminal-interceptor';
import { CHAMADA_EXEMPLO, RESPOSTAS } from './testes/respostas-api';

// Regras WCAG 2.0, 2.1 e 2.2 (A e AA) e boas práticas do axe. O jsdom não calcula layout nem cores, então
// o contraste fica de fora aqui (o e2e confere no navegador de verdade); a paleta de src/styles/_tokens.scss
// foi escolhida com ≥ 4,5:1.
const OPCOES: axe.RunOptions = {
  runOnly: {
    type: 'tag',
    values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'],
  },
  rules: { 'color-contrast': { enabled: false } },
};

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

/** Para cada tela, os botões (texto ou aria-label) que levam aos resultados: tabelas, entregas, x-death, ordem. */
const INTERACOES: [string, string[]][] = [
  ['/', ['Preparar dados']],
  [
    '/filas',
    ['Publicar tarefas', 'Obter uma mensagem', 'Ligar consumidores A e B', 'Declarar fila'],
  ],
  ['/roteamento', ['Publicar mensagem', 'Criar binding']],
  ['/rpc', ['Ligar servidor de frete', 'Consultar frete']],
  ['/confiabilidade', ['Publicar em cada combinação', 'Interromper com ack manual']],
  ['/dlx', ['Publicar 5 em lab.tarefas.notas', 'Listar mensagens da DLQ']],
  ['/quorum', ['Publicar pedidos', 'Consumir pedidos']],
  ['/streams', ['Publicar no super stream', 'Ler do stream']],
  ['/fluxo', ['Publicar normais e VIP', 'Consumir e ver a ordem', 'Tentar publicar']],
  ['/observabilidade', ['Ler o Prometheus']],
  ['/console', ['GET /api/queues/lab', 'Enviar']],
];

describe('Acessibilidade (axe-core)', () => {
  let fixture: ComponentFixture<App>;
  let controle: HttpTestingController;
  let router: Router;
  let semResposta: string[];

  beforeEach(() => {
    // O axe tenta usar canvas para detectar ícones; o jsdom não tem e só avisaria no console.
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null);
    sessionStorage.clear();
    semResposta = [];
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes, withComponentInputBinding()),
        provideHttpClient(withInterceptors([terminalInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    fixture = TestBed.createComponent(App);
    controle = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  });

  afterEach(() => fixture.destroy());

  /** Responde cada requisição pendente com o `dados` gravado em RESPOSTAS, até a tela parar de pedir. */
  async function responder(): Promise<void> {
    for (let rodada = 0; rodada < 8; rodada++) {
      await new Promise((pronto) => setTimeout(pronto, 0));
      for (const req of controle.match(() => true)) {
        const chave = `${req.request.method} ${req.request.url.split('?')[0]}`;
        if (chave in RESPOSTAS) {
          req.flush({ dados: RESPOSTAS[chave], chamadas: [CHAMADA_EXEMPLO], duracaoMs: 12.5 });
        } else {
          semResposta.push(chave);
          req.flush(
            { status: 404, mensagem: `sem resposta de teste para ${chave}`, chamadas: [] },
            { status: 404, statusText: 'Not Found' },
          );
        }
      }
    }
    await fixture.whenStable();
  }

  async function abrir(rota: string): Promise<void> {
    await router.navigateByUrl(rota);
    await responder();
  }

  async function clicar(texto: string): Promise<void> {
    const botao = [
      ...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('main button'),
    ].find(
      (b) =>
        (b.textContent?.trim() === texto || b.getAttribute('aria-label') === texto) && !b.disabled,
    );
    expect(botao, `botão "${texto}"`).toBeTruthy();
    botao?.click();
    await responder();
  }

  async function violacoes(): Promise<string[]> {
    const resultado = await axe.run(fixture.nativeElement as HTMLElement, OPCOES);
    return resultado.violations.flatMap((v) =>
      v.nodes.map((n) => `${v.id} (${v.impact}) em ${n.target.join(' ')}: ${v.help}`),
    );
  }

  it.each(ROTAS)('%s não tem violações', { timeout: 30_000 }, async (rota) => {
    await abrir(rota);
    expect(
      (fixture.nativeElement as HTMLElement).querySelector('main h1')?.textContent,
    ).toBeTruthy();
    expect(await violacoes()).toEqual([]);
    expect(semResposta).toEqual([]);
  });

  it.each(INTERACOES)(
    '%s com os resultados na tela não tem violações',
    { timeout: 30_000 },
    async (rota, botoes) => {
      await abrir(rota);
      for (const texto of botoes) await clicar(texto);
      const tela = fixture.nativeElement as HTMLElement;
      expect(tela.querySelector('main .resultado, main .painel + .painel')).toBeTruthy();
      expect(tela.querySelector('main .erro-msg')).toBeNull();
      expect(await violacoes()).toEqual([]);
      expect(semResposta).toEqual([]);
    },
  );
});
