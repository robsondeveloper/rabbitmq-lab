import { Component, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  Celula,
  Interrupcao,
  Matriz,
  ModoInterrupcao,
  Publicacao,
  PublicacaoMatriz,
} from '../../../core/api/modelos';
import { mensagemDeErro } from '../../../core/util/erros';
import { marcadoDe, numeroDe } from '../../../core/util/eventos-dom';
import { formatarSegundos } from '../../../core/util/formatos';
import { BotaoCopiar } from '../../../shared/ui/botao-copiar/botao-copiar';
import { PaginaCabecalho } from '../../../shared/ui/pagina-cabecalho/pagina-cabecalho';
import { EndpointDoc, TabelaEndpoints } from '../../../shared/ui/tabela-endpoints/tabela-endpoints';
import { ConfiabilidadeApi } from '../confiabilidade-api';

export const COMANDO_REINICIO = 'docker compose restart rabbitmq-1';

type Combinacao = Pick<Celula, 'filaDuravel' | 'mensagemPersistente'>;

/** "fila durável × mensagem persistente". */
export function rotuloCelula(celula: Combinacao): string {
  return `fila ${celula.filaDuravel ? 'durável' : 'transiente'} × mensagem ${
    celula.mensagemPersistente ? 'persistente' : 'transiente'
  }`;
}

/** O que sobra de cada combinação depois de reiniciar o nó que hospeda a fila. */
export type DestinoAposReinicio = 'mensagens-sobrevivem' | 'fila-vazia' | 'fila-some';

export function destinoAposReinicio(celula: Combinacao): DestinoAposReinicio {
  if (!celula.filaDuravel) return 'fila-some';
  return celula.mensagemPersistente ? 'mensagens-sobrevivem' : 'fila-vazia';
}

/** Frase que o aluno lê na célula: o que se espera dela após o restart. */
export function esperadoAposReinicio(celula: Combinacao): string {
  switch (destinoAposReinicio(celula)) {
    case 'mensagens-sobrevivem':
      return 'A fila e as mensagens sobrevivem ao reinício.';
    case 'fila-vazia':
      return 'A fila volta, mas vazia: mensagem transiente fica só na memória.';
    case 'fila-some':
      return 'A fila deixa de existir (e as mensagens com ela), mesmo as persistentes.';
  }
}

/**
 * Confere uma célula depois do restart, comparando com a leitura de antes: true quando o resultado é o
 * esperado (durável+persistente mantém as mensagens; durável+transiente fica vazia; transiente some).
 */
export function conferirAposReinicio(antes: Celula, depois: Celula): boolean {
  switch (destinoAposReinicio(depois)) {
    case 'mensagens-sobrevivem':
      return depois.existe && depois.mensagens === antes.mensagens;
    case 'fila-vazia':
      return depois.existe && depois.mensagens === 0;
    case 'fila-some':
      return !depois.existe;
  }
}

/** O nó reiniciou se o uptime atual é menor que o lido antes. */
export function reinicioDetectado(
  uptimeAntes: number | null | undefined,
  uptimeAgora: number | null | undefined,
): boolean {
  if (uptimeAntes === null || uptimeAntes === undefined) return false;
  if (uptimeAgora === null || uptimeAgora === undefined) return false;
  return uptimeAgora < uptimeAntes;
}

/** Soma das publicações das 4 filas. */
export function totalPublicacoes(publicacoes: readonly Publicacao[]): {
  publicadas: number;
  confirmadas: number;
  nacks: number;
} {
  return publicacoes.reduce(
    (t, p) => ({
      publicadas: t.publicadas + p.publicadas,
      confirmadas: t.confirmadas + p.confirmadas,
      nacks: t.nacks + p.nacks,
    }),
    { publicadas: 0, confirmadas: 0, nacks: 0 },
  );
}

/** "lab//lab.demo.duravel-persistente" → "lab.demo.duravel-persistente". */
export function nomeDaFila(destino: string): string {
  const partes = destino.split('/');
  return partes[partes.length - 1] || destino;
}

/** Explica o resultado de uma interrupção do consumidor em uma frase. */
export function explicarInterrupcao(i: Interrupcao): string {
  if (i.entregues === 0) return 'A fila estava vazia: publique antes de interromper.';
  if (i.modo === 'AUTO_ACK') {
    return `Com auto-ack, o broker apagou as ${i.entregues} mensagens ao entregá-las: ${i.processadas} foram processadas e ${i.perdidas} se perderam com a queda do consumidor.`;
  }
  return `Com ack manual, só as ${i.processadas} confirmadas saíram da fila; as ${i.devolvidas} entregues e não confirmadas voltaram para a fila quando o canal caiu.`;
}

/** As 4 combinações na ordem da matriz (linhas: fila; colunas: mensagem). */
const LINHAS = [true, false] as const;
const COLUNAS = [true, false] as const;

@Component({
  selector: 'app-confiabilidade-page',
  imports: [PaginaCabecalho, TabelaEndpoints, BotaoCopiar],
  templateUrl: './confiabilidade-page.html',
  styleUrl: './confiabilidade-page.scss',
  host: { class: 'pagina', 'data-tipo': 'confiabilidade' },
})
export class ConfiabilidadePage {
  private readonly api = inject(ConfiabilidadeApi);

  protected readonly numeroDe = numeroDe;
  protected readonly marcadoDe = marcadoDe;
  protected readonly formatarSegundos = formatarSegundos;
  protected readonly rotuloCelula = rotuloCelula;
  protected readonly esperadoAposReinicio = esperadoAposReinicio;
  protected readonly nomeDaFila = nomeDaFila;
  protected readonly explicarInterrupcao = explicarInterrupcao;
  protected readonly comandoReinicio = COMANDO_REINICIO;
  protected readonly linhas = LINHAS;
  protected readonly colunas = COLUNAS;

  protected readonly matriz = signal<Matriz | null>(null);
  /**
   * Leitura de referência ("antes do restart"): a primeira da tela e a de depois de cada publicação ou
   * interrupção. Recarregar não a substitui, então dá para recarregar várias vezes depois do restart.
   */
  protected readonly anterior = signal<Matriz | null>(null);
  protected readonly quantidade = signal(5);
  protected readonly confirmacoes = signal(true);
  protected readonly publicacao = signal<PublicacaoMatriz | null>(null);
  protected readonly processar = signal(2);
  protected readonly interrupcoes = signal<Partial<Record<ModoInterrupcao, Interrupcao>>>({});
  protected readonly ultimaInterrupcao = signal<Interrupcao | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected readonly reiniciou = computed(() =>
    reinicioDetectado(this.anterior()?.uptimeNo1Segundos, this.matriz()?.uptimeNo1Segundos),
  );
  protected readonly totais = computed(() =>
    totalPublicacoes(this.publicacao()?.publicacoes ?? []),
  );
  protected readonly listaInterrupcoes = computed(() => {
    const mapa = this.interrupcoes();
    return (['AUTO_ACK', 'ACK_MANUAL'] as const)
      .map((m) => mapa[m])
      .filter((i): i is Interrupcao => !!i);
  });

  protected readonly endpoints: EndpointDoc[] = [
    {
      endpoint: 'queue.declare (passive)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl list_queues -p lab name durable messages',
      descricao:
        'Conta as mensagens de cada fila lab.demo.*; 404 NOT_FOUND = a fila não existe mais.',
    },
    {
      endpoint: 'GET /api/nodes/rabbit@rabbitmq-1',
      cli: "curl -s -u lab_admin 'http://localhost:21672/api/nodes/rabbit@rabbitmq-1?columns=name,running,uptime'",
      descricao: 'Uptime do nó 1 (em ms na API): cai para perto de zero depois do restart.',
    },
    {
      endpoint: 'confirm.select',
      cli: '# sem equivalente na CLI: liga os publisher confirms no canal',
      descricao: 'Depois dele, o broker responde basic.ack (ou basic.nack) a cada publicação.',
    },
    {
      endpoint: 'basic.publish (delivery_mode 1/2)',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --routing-key lab.demo.duravel-persistente --payload persistente-1 --properties \'{"delivery_mode":2}\'',
      descricao: 'delivery_mode 2 = persistente (gravada em disco); 1 = transiente (só memória).',
    },
    {
      endpoint: 'basic.consume (no_ack) + basic.ack',
      cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin get messages --queue lab.demo.duravel-persistente --count 2 --ack-mode ack_requeue_false',
      descricao: 'Auto-ack apaga ao entregar; ack manual só apaga depois do basic.ack.',
    },
    {
      endpoint: 'docker compose restart rabbitmq-1',
      cli: 'docker compose restart rabbitmq-1',
      descricao: 'Reinicia o nó que hospeda as quatro filas clássicas da matriz.',
    },
  ];

  constructor() {
    void this.recarregar();
  }

  /** A célula de uma combinação (linha = fila durável?, coluna = mensagem persistente?). */
  protected celula(filaDuravel: boolean, mensagemPersistente: boolean): Celula | null {
    return (
      this.matriz()?.celulas.find(
        (c) => c.filaDuravel === filaDuravel && c.mensagemPersistente === mensagemPersistente,
      ) ?? null
    );
  }

  protected celulaAnterior(fila: string): Celula | null {
    return this.anterior()?.celulas.find((c) => c.fila === fila) ?? null;
  }

  protected conferir(celula: Celula): boolean | null {
    const antes = this.celulaAnterior(celula.fila);
    return antes && this.reiniciou() ? conferirAposReinicio(antes, celula) : null;
  }

  protected async recarregar(): Promise<void> {
    await this.executar(async () => {
      const r = await firstValueFrom(this.api.matriz());
      if (!this.anterior()) this.anterior.set(r.dados);
      this.matriz.set(r.dados);
    });
  }

  protected async publicar(): Promise<void> {
    await this.executar(async () => {
      const r = await firstValueFrom(this.api.publicar(this.quantidade(), this.confirmacoes()));
      this.publicacao.set(r.dados);
      // Nova rodada: a referência "antes do restart" passa a ser a leitura de depois da publicação.
      const m = await firstValueFrom(this.api.matriz());
      this.anterior.set(m.dados);
      this.matriz.set(m.dados);
    });
  }

  protected async interromper(modo: ModoInterrupcao): Promise<void> {
    await this.executar(async () => {
      const r = await firstValueFrom(this.api.interromper(modo, this.processar()));
      this.interrupcoes.update((mapa) => ({ ...mapa, [modo]: r.dados }));
      this.ultimaInterrupcao.set(r.dados);
      const m = await firstValueFrom(this.api.matriz());
      this.anterior.set(m.dados);
      this.matriz.set(m.dados);
    });
  }

  private async executar(acao: () => Promise<void>): Promise<void> {
    this.ocupado.set(true);
    this.erro.set(null);
    try {
      await acao();
    } catch (e) {
      this.erro.set(mensagemDeErro(e));
    } finally {
      this.ocupado.set(false);
    }
  }
}
