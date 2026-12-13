import { HttpClient, HttpContext, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { SILENCIOSO, temEnvelope, terminalInterceptor } from './terminal-interceptor';
import { TerminalStore } from './terminal-store';

describe('temEnvelope', () => {
  it('reconhece o envelope do backend pelas chamadas', () => {
    expect(temEnvelope({ dados: 1, chamadas: [] })).toBe(true);
    expect(temEnvelope({ mensagem: 'erro', chamadas: [{ alvo: 'AMQP' }] })).toBe(true);
    expect(temEnvelope({ dados: 1 })).toBe(false);
    expect(temEnvelope(null)).toBe(false);
    expect(temEnvelope('texto')).toBe(false);
  });
});

describe('terminalInterceptor', () => {
  let http: HttpClient;
  let controle: HttpTestingController;
  let terminal: TerminalStore;
  const chamada = {
    alvo: 'AMQP',
    cli: 'aws s3api list-buckets --endpoint-url http://localhost:28333 --profile lab-admin',
    metodo: 'GET',
    caminho: '/',
    status: 200,
    duracaoMs: 4,
    identidade: null,
    cabecalhos: [],
    corpo: null,
    resposta: null,
    erro: null,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([terminalInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controle = TestBed.inject(HttpTestingController);
    terminal = TestBed.inject(TerminalStore);
    terminal.limpar();
  });

  afterEach(() => controle.verify());

  it('registra a resposta de sucesso com as chamadas e a duração do envelope', () => {
    http.get('/v1/clients').subscribe();
    controle.expectOne('/v1/clients').flush({ dados: [], chamadas: [chamada], duracaoMs: 12.5 });
    const [entrada] = terminal.entradas();
    expect(entrada.metodo).toBe('GET');
    expect(entrada.status).toBe(200);
    expect(entrada.chamadas[0].cli).toContain('aws s3api list-buckets');
    expect(entrada.duracaoMs).toBe(12.5);
  });

  it('registra o erro com a mensagem do backend e as chamadas até o erro', () => {
    http.post('/v1/fluxos/codigo/abc/repetir', null).subscribe({ error: () => undefined });
    controle
      .expectOne('/v1/fluxos/codigo/abc/repetir')
      .flush(
        { status: 400, mensagem: 'O Keycloak recusou: invalid_grant', chamadas: [chamada] },
        { status: 400, statusText: 'Bad Request' },
      );
    const [entrada] = terminal.entradas();
    expect(entrada.status).toBe(400);
    expect(entrada.erro).toContain('invalid_grant');
    expect(entrada.chamadas.length).toBe(1);
  });

  it('ignora requisições silenciosas e fora de /v1', () => {
    http.get('/v1/sistema/saude', { context: new HttpContext().set(SILENCIOSO, true) }).subscribe();
    http.get('/favicon.svg', { responseType: 'text' }).subscribe();
    controle.expectOne('/v1/sistema/saude').flush({ dados: {}, chamadas: [chamada] });
    controle.expectOne('/favicon.svg').flush('<svg/>');
    expect(terminal.entradas().length).toBe(0);
  });
});
