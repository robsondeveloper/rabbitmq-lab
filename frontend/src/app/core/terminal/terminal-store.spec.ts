import { TestBed } from '@angular/core/testing';
import { Chamada } from '../api/modelos';
import { TerminalStore } from './terminal-store';

function chamada(alvo: Chamada['alvo']): Chamada {
  return {
    alvo,
    cli: 'curl …',
    metodo: 'GET',
    caminho: '/',
    status: 200,
    duracaoMs: 1,
    identidade: null,
    cabecalhos: [],
    corpo: null,
    resposta: null,
    erro: null,
  };
}

describe('TerminalStore', () => {
  let store: TerminalStore;

  beforeEach(() => {
    store = TestBed.inject(TerminalStore);
    store.limpar();
  });

  it('soma as chamadas por alvo na ordem fixa e omite alvos sem chamadas', () => {
    store.registrar({
      metodo: 'POST',
      url: '/v1/a',
      status: 200,
      chamadas: [chamada('STREAM'), chamada('AMQP')],
      duracaoMs: 3,
      erro: null,
    });
    store.registrar({
      metodo: 'GET',
      url: '/v1/b',
      status: 200,
      chamadas: [chamada('GERENCIAMENTO'), chamada('AMQP'), chamada('AMQP')],
      duracaoMs: 2,
      erro: null,
    });
    expect(store.totaisPorAlvo()).toEqual([
      { alvo: 'AMQP', total: 3 },
      { alvo: 'STREAM', total: 1 },
      { alvo: 'GERENCIAMENTO', total: 1 },
    ]);
  });

  it('numera as entradas e guarda no máximo 150', () => {
    for (let i = 0; i < 160; i++) {
      store.registrar({
        metodo: 'GET',
        url: `/v1/${i}`,
        status: 200,
        chamadas: [],
        duracaoMs: null,
        erro: null,
      });
    }
    const entradas = store.entradas();
    expect(entradas.length).toBe(150);
    expect(entradas.at(-1)?.url).toBe('/v1/159');
    expect(entradas[0].id).toBeLessThan(entradas[1].id);
  });
});
