// Lógica pura das telas, conferida com as respostas gravadas do backend real (testes/respostas-api.ts).
import { Celula, Chamada, Morte } from './core/api/modelos';
import {
  conferirAposReinicio,
  destinoAposReinicio,
  reinicioDetectado,
  totalPublicacoes,
} from './features/confiabilidade/confiabilidade-page/confiabilidade-page';
import {
  montarPedidoAmqp,
  separarCaminho,
  validarCaminho,
} from './features/console/console-page/console-page';
import { formatarMorte, resumirMortes, totalMortes } from './features/dlx/dlx-page/dlx-page';
import {
  analisarOrdem,
  ordemVipEsperada,
  usoMemoria,
} from './features/fluxo/fluxo-page/fluxo-page';
import { descreverObtencao, validarNomeFila } from './features/filas/filas-page/filas-page';
import {
  percentualUso,
  resumirNos,
  resumirPassos,
} from './features/inicio/inicio-page/inicio-page';
import {
  compararMetrica,
  filtrarLinhas,
  tendencia,
} from './features/observabilidade/observabilidade-page/observabilidade-page';
import { maioria, resumoQuorum, situacaoQuorum } from './features/quorum/quorum-page/quorum-page';
import {
  filasQueReceberam,
  lerCabecalhos,
  resumirRoteamento,
} from './features/roteamento/roteamento-page/roteamento-page';
import { cepValido, contarMetodos, resumirConsultas } from './features/rpc/rpc-page/rpc-page';
import {
  agruparPorParticao,
  distribuicaoParticoes,
  montarLeitura,
  offsetConsumidor,
  offsetExigeValor,
} from './features/streams/streams-page/streams-page';
import {
  getConfiabilidadeMatriz,
  getDlxMensagens,
  getObservabilidadePrometheus,
  getSistemaStatus,
  postConfiabilidadePublicar,
  postFilasObter,
  postFluxoPrioridadeConsumir,
  postRoteamentoPublicar,
  postRpcConsultar,
  postSistemaPreparar,
  postStreamsPublicar,
} from './testes/respostas-api';

describe('Início', () => {
  it('resume os passos da preparação gravada (a segunda execução: tudo já existia)', () => {
    const resumo = resumirPassos(postSistemaPreparar);
    expect(resumo.CRIADO + resumo.ATUALIZADO + resumo.JA_EXISTIA).toBe(52);
    expect(resumo.JA_EXISTIA).toBe(52);
  });

  it('conta os nós em execução e o uso de memória', () => {
    expect(resumirNos(getSistemaStatus.nos)).toBe('3 de 3');
    expect(percentualUso(50, 200)).toBe(25);
  });
});

describe('Filas', () => {
  it('aceita só filas lab.* e teste.*', () => {
    expect(validarNomeFila('teste.minha-fila')).toBeNull();
    expect(validarNomeFila('lab.tarefas.emails')).toBeNull();
    expect(validarNomeFila('amq.gen-x')).not.toBeNull();
    expect(validarNomeFila('')).not.toBeNull();
  });

  it('descreve o nack com requeue da mensagem obtida', () => {
    const obtencao = postFilasObter;
    expect(descreverObtencao(obtencao)).toContain('email-1');
  });
});

describe('Roteamento', () => {
  it('lê os cabeçalhos chave=valor e recusa linhas sem "="', () => {
    expect(lerCabecalhos('tipo=pedido\nuf=sp')).toEqual({ valor: { tipo: 'pedido', uf: 'sp' } });
    expect('erro' in lerCabecalhos('sem-igual')).toBe(true);
  });

  it('lista as filas que receberam o pedido.criado.sp', () => {
    expect(filasQueReceberam(postRoteamentoPublicar).sort()).toEqual([
      'lab.auditoria',
      'lab.pedidos.sp',
    ]);
    expect(resumirRoteamento(postRoteamentoPublicar)).toContain('lab.pedidos.sp');
  });
});

describe('Confirmações e durabilidade', () => {
  const celula = (
    filaDuravel: boolean,
    mensagemPersistente: boolean,
  ): Pick<Celula, 'filaDuravel' | 'mensagemPersistente'> => ({
    filaDuravel,
    mensagemPersistente,
  });

  it('só fila durável + mensagem persistente mantém as mensagens no reinício', () => {
    expect(destinoAposReinicio(celula(true, true))).toBe('mensagens-sobrevivem');
    expect(destinoAposReinicio(celula(true, false))).toBe('fila-vazia');
    expect(destinoAposReinicio(celula(false, true))).toBe('fila-some');
    expect(destinoAposReinicio(celula(false, false))).toBe('fila-some');
  });

  it('confere a matriz depois do restart e detecta o reinício pelo uptime', () => {
    const antes = getConfiabilidadeMatriz.celulas.find(
      (c) => c.filaDuravel && !c.mensagemPersistente,
    )!;
    expect(conferirAposReinicio(antes, { ...antes, mensagens: 0 })).toBe(true);
    expect(conferirAposReinicio(antes, { ...antes, mensagens: antes.mensagens })).toBe(
      antes.mensagens === 0,
    );
    expect(reinicioDetectado(5000, 12)).toBe(true);
    expect(reinicioDetectado(5000, 5010)).toBe(false);
  });

  it('soma as publicações confirmadas das quatro células', () => {
    expect(totalPublicacoes(postConfiabilidadePublicar.publicacoes)).toEqual({
      publicadas: 8,
      confirmadas: 8,
      nacks: 0,
    });
  });
});

describe('TTL, DLX e retentativas', () => {
  it('mostra o x-death da mensagem expirada gravada', () => {
    const mortes = getDlxMensagens[0].mortes;
    expect(mortes[0].motivo).toBe('expired');
    expect(resumirMortes(mortes)).toContain('lab.pagamentos');
    expect(totalMortes(mortes)).toBe(1);
  });

  it('formata uma morte por rejeição', () => {
    const morte: Morte = {
      fila: 'lab.pagamentos',
      motivo: 'rejected',
      contagem: 2,
      exchange: '',
      routingKeys: ['lab.pagamentos'],
      hora: null,
    };
    expect(formatarMorte(morte)).toContain('lab.pagamentos');
    expect(formatarMorte(morte)).toContain('2');
  });
});

describe('Quorum', () => {
  it('maioria de 3 é 2: com 2 a fila continua, com 1 para', () => {
    expect(maioria(3)).toBe(2);
    expect(situacaoQuorum(3, 3)).toBe('saudavel');
    expect(situacaoQuorum(2, 3)).toBe('degradado');
    expect(situacaoQuorum(1, 3)).toBe('sem-quorum');
    expect(resumoQuorum([{ online: true }, { online: true }, { online: false }])).toContain(
      '2 de 3',
    );
  });
});

describe('Streams', () => {
  it('monta o pedido de leitura conforme o tipo de offset', () => {
    expect(offsetExigeValor('OFFSET')).toBe(true);
    expect(offsetExigeValor('FIRST')).toBe(false);
    const pedido = montarLeitura({
      offset: 'ARMAZENADO',
      valor: '7',
      maximo: 5,
      protocolo: 'STREAM',
      consumidor: ' relatorios ',
      armazenar: false,
      superStream: false,
    });
    expect(pedido).toMatchObject({ valor: null, consumidor: 'relatorios', armazenar: true });
    expect(offsetConsumidor('OFFSET', '10')).toBe('offset:10');
  });

  it('distribui a publicação gravada pelas três partições', () => {
    const fatias = distribuicaoParticoes(postStreamsPublicar.particoes);
    expect(fatias.reduce((soma, f) => soma + f.quantidade, 0)).toBe(6);
    expect(
      agruparPorParticao([{ offset: 0, hora: null, corpo: 'a', particao: null }])[0].particao,
    ).toBe('lab.eventos');
  });
});

describe('Request/Reply', () => {
  it('resume as consultas respondidas pelo servidor de frete', () => {
    expect(resumirConsultas(postRpcConsultar.consultas)).toMatchObject({
      total: 2,
      respondidas: 2,
      timeouts: 0,
    });
    expect(cepValido('78000-000')).toBe(true);
    expect(cepValido('780')).toBe(false);
  });

  it('conta os métodos AMQP de uma consulta', () => {
    const chamada = (metodo: string) => ({ metodo }) as Chamada;
    expect(
      contarMetodos([chamada('basic.publish'), chamada('basic.publish'), chamada('basic.consume')]),
    ).toEqual([
      { metodo: 'basic.publish', vezes: 2 },
      { metodo: 'basic.consume', vezes: 1 },
    ]);
  });
});

describe('Prioridades e controle de fluxo', () => {
  it('os VIP saem primeiro na ordem gravada', () => {
    expect(ordemVipEsperada(3, 2).slice(0, 2)).toEqual(['vip-1', 'vip-2']);
    expect(postFluxoPrioridadeConsumir.corpos.slice(0, 2)).toEqual(['vip-1', 'vip-2']);
    expect(analisarOrdem(postFluxoPrioridadeConsumir).vipsPrimeiro).toBe(true);
  });

  it('calcula o uso de memória do nó', () => {
    expect(usoMemoria({ memoriaUsadaBytes: 100, memoriaLimiteBytes: 400 })).toBe(25);
  });
});

describe('Observabilidade', () => {
  it('filtra as linhas do Prometheus e compara com a API', () => {
    const linhas = filtrarLinhas(getObservabilidadePrometheus.linhas, 'messages_ready', true);
    expect(linhas.every((l) => l.includes('messages_ready') && !l.startsWith('#'))).toBe(true);
    expect(compararMetrica({ prometheus: 4, api: 4 })).toBe('igual');
  });

  it('percebe a fila crescendo', () => {
    expect(
      tendencia([
        { em: 0, prontas: 10, naoConfirmadas: 2 },
        { em: 3000, prontas: 70, naoConfirmadas: 10 },
      ]),
    ).toBe('crescendo');
  });
});

describe('Console', () => {
  it('separa a query e só aceita caminhos sob /api/', () => {
    expect(separarCaminho('/api/queues/lab?columns=name')).toEqual({
      caminho: '/api/queues/lab',
      query: 'columns=name',
    });
    expect(validarCaminho('/api/overview')).toBeNull();
    expect(validarCaminho('/q/health')).not.toBeNull();
  });

  it('monta o pedido AMQP só com os campos da operação', () => {
    const pedido = montarPedidoAmqp('OBTER', 'lab_leitor', {
      exchange: 'lab.pedidos',
      routingKey: 'x',
      fila: 'lab.auditoria',
      corpo: 'y',
    });
    expect(pedido).toMatchObject({
      operacao: 'OBTER',
      usuario: 'lab_leitor',
      fila: 'lab.auditoria',
    });
  });
});
