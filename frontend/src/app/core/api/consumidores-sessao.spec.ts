import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TerminalStore } from '../terminal/terminal-store';
import { ConsumidoresSessao, contarEventos, novaSessao } from './consumidores-sessao';
import { Chamada, Consumidor, EventoConsumidor } from './modelos';

const CHAMADA: Chamada = {
  alvo: 'AMQP',
  cli: '# sem equivalente na CLI: basic.deliver',
  metodo: 'basic.deliver',
  caminho: 'lab//lab.tarefas.emails',
  status: 200,
  duracaoMs: 0,
  identidade: 'usuário lab_app',
  cabecalhos: [],
  corpo: 'tarefa-1',
  resposta: null,
  erro: null,
};

function evento(
  tipo: EventoConsumidor['tipo'],
  consumidor = 'A',
  comChamada = true,
): EventoConsumidor {
  return {
    tipo,
    consumidor,
    fila: 'lab.tarefas.emails',
    hora: '2026-12-13T21:00:00Z',
    mensagem: null,
    detalhe: null,
    chamada: comChamada ? CHAMADA : null,
  };
}

const CONSUMIDOR: Consumidor = {
  nome: 'A',
  fila: 'lab.tarefas.emails',
  modo: 'ACK',
  prefetch: 2,
  atrasoMs: 0,
  prioridade: null,
  tag: 'A-1',
  recebidas: 0,
  confirmadas: 0,
  rejeitadas: 0,
  pendentes: 0,
};

describe('ConsumidoresSessao', () => {
  let sessao: ConsumidoresSessao;
  let terminal: TerminalStore;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [ConsumidoresSessao, provideHttpClient(), provideHttpClientTesting()],
    });
    sessao = TestBed.inject(ConsumidoresSessao);
    terminal = TestBed.inject(TerminalStore);
    http = TestBed.inject(HttpTestingController);
  });

  it('gera ids de sessão aceitos pelo backend', () => {
    const id = novaSessao();
    expect(id).toMatch(/^[A-Za-z0-9-]{8,64}$/);
    expect(novaSessao()).not.toBe(id);
  });

  it('manda cada evento com chamada ao terminal e ignora o PING', () => {
    sessao.receber(evento('PING', 'A', false));
    sessao.receber(evento('ENTREGA'));
    sessao.receber(evento('INICIADO', 'A', false));
    expect(sessao.eventos().map((e) => e.tipo)).toEqual(['ENTREGA', 'INICIADO']);
    expect(terminal.entradas()).toHaveLength(1);
    expect(terminal.entradas()[0].metodo).toBe('SSE');
    expect(terminal.entradas()[0].url).toBe('ENTREGA · A');
  });

  it('acompanha connection.blocked até o desbloqueio', () => {
    sessao.receber({
      ...evento('BLOQUEADO', 'A', false),
      consumidor: null,
      detalhe: 'low on memory',
    });
    expect(sessao.bloqueado()).toBe('low on memory');
    sessao.receber({ ...evento('DESBLOQUEADO', 'A', false), consumidor: null });
    expect(sessao.bloqueado()).toBeNull();
  });

  it('atualiza os contadores do consumidor iniciado e o remove quando para', () => {
    sessao
      .iniciar({ nome: 'A', fila: 'lab.tarefas.emails', prefetch: 2, atrasoMs: 0, modo: 'ACK' })
      .subscribe();
    const req = http.expectOne('/v1/consumidores');
    expect(req.request.body.sessao).toBe(sessao.sessao);
    req.flush({ dados: CONSUMIDOR, chamadas: [], duracaoMs: 1 });

    sessao.receber(evento('ENTREGA'));
    sessao.receber(evento('ENTREGA'));
    sessao.receber(evento('ACK'));
    expect(sessao.consumidores()[0]).toMatchObject({ recebidas: 2, confirmadas: 1, pendentes: 1 });
    expect(sessao.contagem()).toEqual({ A: { ENTREGA: 2, ACK: 1 } });

    sessao.receber(evento('PARADO', 'A', false));
    expect(sessao.consumidores()).toEqual([]);
  });

  it('conta eventos por consumidor e tipo', () => {
    expect(
      contarEventos([evento('ENTREGA', 'A'), evento('ENTREGA', 'B'), evento('NACK', 'A')]),
    ).toEqual({
      A: { ENTREGA: 1, NACK: 1 },
      B: { ENTREGA: 1 },
    });
  });
});
