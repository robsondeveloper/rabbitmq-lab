// Respostas GRAVADAS do backend real (lab no ar, docker compose), só o campo `dados`, tipadas com modelos.ts:
// se um DTO mudar, este arquivo deixa de compilar. Regravar: o script está descrito no README (Testes do frontend).
import {
  Alarmes,
  BindingTopologia,
  Carga,
  ConsoleResposta,
  ConsultasFrete,
  Consumidor,
  Consumo,
  Credenciais,
  Declaracao,
  EstadoDlx,
  EstadoFila,
  EstadoQuorum,
  EstadoStreams,
  Interrupcao,
  LeituraStream,
  Matriz,
  Mensagem,
  Metricas,
  Obtencao,
  Painel,
  Preparacao,
  Publicacao,
  PublicacaoMatriz,
  PublicacaoStream,
  Purga,
  Remocao,
  Roteamento,
  Saude,
  Status,
  Topologia,
  Chamada,
} from '../core/api/modelos';

export const getSistemaSaude: Saude = {
  estado: 'ATIVO',
  versao: '4.4.1',
  latenciaMs: 7.7,
  detalhe: '3 de 3 nós em execução; vhost lab com 25 filas',
};

export const getSistemaStatus: Status = {
  versao: '4.4.1',
  erlang: '29.2',
  cluster: 'rabbitmq-lab',
  armazenamentoMetadados: 'Khepri (Raft)',
  nos: [
    {
      nome: 'rabbit@rabbitmq-1',
      emExecucao: true,
      memoriaUsadaBytes: 138227712,
      memoriaLimiteBytes: 483183820,
      alarmeMemoria: false,
      discoLivreBytes: 428729028608,
      discoLimiteBytes: 1000000000,
      alarmeDisco: false,
      uptimeSegundos: 2940,
      processosErlang: 516,
    },
    {
      nome: 'rabbit@rabbitmq-2',
      emExecucao: true,
      memoriaUsadaBytes: 129945600,
      memoriaLimiteBytes: 483183820,
      alarmeMemoria: false,
      discoLivreBytes: 428729028608,
      discoLimiteBytes: 1000000000,
      alarmeDisco: false,
      uptimeSegundos: 4640,
      processosErlang: 473,
    },
    {
      nome: 'rabbit@rabbitmq-3',
      emExecucao: true,
      memoriaUsadaBytes: 128827392,
      memoriaLimiteBytes: 483183820,
      alarmeMemoria: false,
      discoLivreBytes: 428729028608,
      discoLimiteBytes: 1000000000,
      alarmeDisco: false,
      uptimeSegundos: 1694,
      processosErlang: 486,
    },
  ],
  totais: {
    filas: 25,
    exchanges: 7,
    conexoes: 6,
    canais: 1,
    consumidores: 0,
    mensagens: 772,
    prontas: 772,
    naoConfirmadas: 0,
  },
  filas: [
    {
      nome: 'lab.auditoria',
      tipo: 'classic',
      duravel: true,
      mensagens: 6,
      prontas: 6,
      naoConfirmadas: 0,
      consumidores: 0,
      no: 'rabbit@rabbitmq-1',
      membros: [],
      politica: null,
      argumentos: {
        'x-queue-type': 'classic',
      },
    },
    {
      nome: 'lab.demo.duravel-persistente',
      tipo: 'classic',
      duravel: true,
      mensagens: 3,
      prontas: 3,
      naoConfirmadas: 0,
      consumidores: 0,
      no: 'rabbit@rabbitmq-1',
      membros: [],
      politica: null,
      argumentos: {
        'x-queue-type': 'classic',
      },
    },
    {
      nome: 'lab.demo.duravel-transiente',
      tipo: 'classic',
      duravel: true,
      mensagens: 13,
      prontas: 13,
      naoConfirmadas: 0,
      consumidores: 0,
      no: 'rabbit@rabbitmq-1',
      membros: [],
      politica: null,
      argumentos: {
        'x-queue-type': 'classic',
      },
    },
    {
      nome: 'lab.demo.transiente-persistente',
      tipo: 'classic',
      duravel: false,
      mensagens: 13,
      prontas: 13,
      naoConfirmadas: 0,
      consumidores: 0,
      no: 'rabbit@rabbitmq-1',
      membros: [],
      politica: null,
      argumentos: {
        'x-queue-type': 'classic',
      },
    },
    {
      nome: 'lab.demo.transiente-transiente',
      tipo: 'classic',
      duravel: false,
      mensagens: 13,
      prontas: 13,
      naoConfirmadas: 0,
      consumidores: 0,
      no: 'rabbit@rabbitmq-1',
      membros: [],
      politica: null,
      argumentos: {
        'x-queue-type': 'classic',
      },
    },
    {
      nome: 'lab.dlq.pagamentos',
      tipo: 'classic',
      duravel: true,
      mensagens: 3,
      prontas: 3,
      naoConfirmadas: 0,
      consumidores: 0,
      no: 'rabbit@rabbitmq-1',
      membros: [],
      politica: null,
      argumentos: {
        'x-queue-type': 'classic',
      },
    },
    {
      nome: 'lab.dlq.tarefas',
      tipo: 'classic',
      duravel: true,
      mensagens: 2,
      prontas: 2,
      naoConfirmadas: 0,
      consumidores: 0,
      no: 'rabbit@rabbitmq-1',
      membros: [],
      politica: null,
      argumentos: {
        'x-queue-type': 'classic',
      },
    },
    {
      nome: 'lab.eventos',
      tipo: 'stream',
      duravel: true,
      mensagens: 91,
      prontas: 91,
      naoConfirmadas: 0,
      consumidores: 0,
      no: 'rabbit@rabbitmq-2',
      membros: ['rabbit@rabbitmq-1', 'rabbit@rabbitmq-2', 'rabbit@rabbitmq-3'],
      politica: null,
      argumentos: {
        'x-max-age': '7D',
        'x-max-length-bytes': 100000000,
        'x-queue-leader-locator': 'client-local',
        'x-queue-type': 'stream',
        'x-stream-max-segment-size-bytes': 5000000,
      },
    },
  ],
  exchanges: [
    {
      nome: 'lab.alternativo',
      tipo: 'fanout',
      duravel: true,
      argumentos: {},
    },
    {
      nome: 'lab.cabecalhos',
      tipo: 'headers',
      duravel: true,
      argumentos: {},
    },
    {
      nome: 'lab.direto',
      tipo: 'direct',
      duravel: true,
      argumentos: {},
    },
    {
      nome: 'lab.dlx',
      tipo: 'direct',
      duravel: true,
      argumentos: {},
    },
    {
      nome: 'lab.eventos-particionados',
      tipo: 'direct',
      duravel: true,
      argumentos: {
        'x-super-stream': true,
      },
    },
    {
      nome: 'lab.notificacoes',
      tipo: 'fanout',
      duravel: true,
      argumentos: {},
    },
    {
      nome: 'lab.pedidos',
      tipo: 'topic',
      duravel: true,
      argumentos: {
        'alternate-exchange': 'lab.alternativo',
      },
    },
  ],
  conexoes: [
    {
      nome: '172.19.0.6:38804 -> 172.19.0.2:5672',
      usuario: 'lab_app',
      cliente: 'rabbitmq-lab-backend (teste de fluxo)',
      no: 'rabbit@rabbitmq-3',
      canais: 0,
    },
    {
      nome: '172.19.0.6:39256 -> 172.19.0.4:5552',
      usuario: 'lab_app',
      cliente: 'rabbitmq-lab-backend-locator-1',
      no: 'rabbit@rabbitmq-2',
      canais: 0,
    },
    {
      nome: '172.19.0.6:48106 -> 172.19.0.2:5552',
      usuario: 'lab_app',
      cliente: 'rabbitmq-lab-backend-locator-2',
      no: 'rabbit@rabbitmq-3',
      canais: 0,
    },
    {
      nome: '172.19.0.6:51842 -> 172.19.0.3:5672',
      usuario: 'lab_app',
      cliente: 'rabbitmq-lab-backend (requisições)',
      no: 'rabbit@rabbitmq-1',
      canais: 0,
    },
    {
      nome: '172.19.0.6:56364 -> 172.19.0.2:5672',
      usuario: 'lab_app',
      cliente: 'rabbitmq-lab-backend (consumidores simulados)',
      no: 'rabbit@rabbitmq-3',
      canais: 1,
    },
    {
      nome: '172.19.0.6:57836 -> 172.19.0.3:5552',
      usuario: 'lab_app',
      cliente: 'rabbitmq-lab-backend-locator-0',
      no: 'rabbit@rabbitmq-1',
      canais: 0,
    },
  ],
  alarmes: [],
};

export const postSistemaPreparar: Preparacao = {
  passos: [
    {
      descricao: 'Cluster com 3 de 3 nós em execução',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Vhost lab',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Usuário lab_app (Aplicação do lab: publica e consome)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Usuário lab_leitor (Somente leitura)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Permissões de lab_admin no vhost lab',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Permissões de lab_app no vhost lab',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Permissões de lab_leitor no vhost lab',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Policy lab-dlx (DLX para ^lab\\.tarefas\\.)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.pedidos (topic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.notificacoes (fanout)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.direto (direct)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.cabecalhos (headers)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.alternativo (fanout)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.dlx (direct)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.tarefas.emails (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.tarefas.relatorios (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.tarefas.notas (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.dlq.tarefas (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.sp (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.rj (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.cancelados (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.auditoria (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.nao-roteadas (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.demo.duravel-persistente (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.demo.duravel-transiente (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.demo.transiente-persistente (classic, transiente)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.demo.transiente-transiente (classic, transiente)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pagamentos (quorum)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pagamentos.espera (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.dlq.pagamentos (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.quorum (quorum)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Stream lab.eventos (stream)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.frete.consultas (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.prioridade (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.prioridade-quorum (quorum)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.sac (quorum)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.pedidos → lab.pedidos.sp (*.*.sp)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.pedidos → lab.pedidos.cancelados (pedido.cancelado.*)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.pedidos → lab.auditoria (pedido.#)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.pedidos → lab.auditoria (pagamento.#)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.notificacoes → lab.tarefas.emails',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.notificacoes → lab.auditoria',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.direto → lab.pedidos.sp (sp)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.direto → lab.pedidos.rj (rj)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao:
        'Binding lab.cabecalhos → lab.pedidos.sp ({"x-match":"all","tipo":"pedido","uf":"sp"})',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao:
        'Binding lab.cabecalhos → lab.auditoria ({"x-match":"any","prioridade":"alta","vip":"sim"})',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.alternativo → lab.nao-roteadas',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.dlx → lab.dlq.pagamentos (dlq)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.dlx → lab.pagamentos.espera (espera)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.dlx → lab.pagamentos (pagamentos)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.dlx → lab.dlq.tarefas (tarefas)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Super stream lab.eventos-particionados (3 partições)',
      situacao: 'JA_EXISTIA',
    },
  ],
};

export const postSistemaRecriar: Preparacao = {
  passos: [
    {
      descricao: 'Cluster com 3 de 3 nós em execução',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Vhost lab',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Usuário lab_app (Aplicação do lab: publica e consome)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Usuário lab_leitor (Somente leitura)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Permissões de lab_admin no vhost lab',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Permissões de lab_app no vhost lab',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Permissões de lab_leitor no vhost lab',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Policy lab-dlx (DLX para ^lab\\.tarefas\\.)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.pedidos (topic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.notificacoes (fanout)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.direto (direct)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.cabecalhos (headers)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.alternativo (fanout)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Exchange lab.dlx (direct)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.tarefas.emails (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.tarefas.relatorios (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.tarefas.notas (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.dlq.tarefas (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.sp (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.rj (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.cancelados (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.auditoria (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.nao-roteadas (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.demo.duravel-persistente (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.demo.duravel-transiente (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.demo.transiente-persistente (classic, transiente)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.demo.transiente-transiente (classic, transiente)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pagamentos (quorum)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pagamentos.espera (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.dlq.pagamentos (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.quorum (quorum)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Stream lab.eventos (stream)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.frete.consultas (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.prioridade (classic)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.prioridade-quorum (quorum)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Fila lab.pedidos.sac (quorum)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.pedidos → lab.pedidos.sp (*.*.sp)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.pedidos → lab.pedidos.cancelados (pedido.cancelado.*)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.pedidos → lab.auditoria (pedido.#)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.pedidos → lab.auditoria (pagamento.#)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.notificacoes → lab.tarefas.emails',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.notificacoes → lab.auditoria',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.direto → lab.pedidos.sp (sp)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.direto → lab.pedidos.rj (rj)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao:
        'Binding lab.cabecalhos → lab.pedidos.sp ({"x-match":"all","tipo":"pedido","uf":"sp"})',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao:
        'Binding lab.cabecalhos → lab.auditoria ({"x-match":"any","prioridade":"alta","vip":"sim"})',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.alternativo → lab.nao-roteadas',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.dlx → lab.dlq.pagamentos (dlq)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.dlx → lab.pagamentos.espera (espera)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.dlx → lab.pagamentos (pagamentos)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Binding lab.dlx → lab.dlq.tarefas (tarefas)',
      situacao: 'JA_EXISTIA',
    },
    {
      descricao: 'Super stream lab.eventos-particionados (3 partições)',
      situacao: 'JA_EXISTIA',
    },
  ],
};

export const getSistemaCredenciais: Credenciais = {
  enderecos: [
    {
      nome: 'Interface de gerenciamento (lab_admin / lab_admin_senha)',
      url: 'http://localhost:21672',
    },
    {
      nome: 'AMQP 0-9-1 (vhost lab)',
      url: 'amqp://localhost:35672/lab',
    },
    {
      nome: 'Protocolo stream (vhost lab)',
      url: 'rabbitmq-stream://localhost:25552/lab',
    },
    {
      nome: 'Swagger do backend',
      url: 'http://localhost:28880/q/swagger-ui',
    },
    {
      nome: 'Frontend',
      url: 'http://localhost:25000',
    },
  ],
  usuarios: [
    {
      nome: 'lab_admin',
      senha: 'lab_admin_senha',
      papel: 'Administrador (tag administrator): prepara o lab pela API de gerenciamento',
      configure: '.*',
      write: '.*',
      read: '.*',
    },
    {
      nome: 'lab_app',
      senha: 'lab_app_senha',
      papel: 'Aplicação: publica e consome por AMQP e stream',
      configure: '^(lab|teste)\\..*|^amq\\.gen-.*',
      write: '^(lab|teste)\\..*|^amq\\.gen-.*|^amq\\.default$',
      read: '^(lab|teste)\\..*|^amq\\.gen-.*|^amq\\.rabbitmq\\.reply-to.*',
    },
    {
      nome: 'lab_leitor',
      senha: 'lab_leitor_senha',
      papel: 'Somente leitura: consome de lab.*, não publica nem declara',
      configure: '',
      write: '',
      read: '^(lab|teste)\\..*',
    },
  ],
  observacao:
    'Senhas fixas de ESTUDO (rabbitmq/rabbitmq.conf e application.properties): nunca use em produção. O curl -u lab_admin pede a senha; o rabbitmqadmin do container rabbitmq-cli já está configurado.',
  comandos: [
    'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl cluster_status',
    'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list queues',
    'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list exchanges',
    'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list bindings',
    'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-queues quorum_status lab.pedidos.quorum --vhost lab',
    'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-streams stream_status lab.eventos --vhost lab',
    'docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl list_permissions -p lab',
    "curl -s -u lab_admin 'http://localhost:21672/api/overview'",
  ],
};

export const postFilasPublicar: Publicacao = {
  destino: 'lab//lab.tarefas.emails',
  publicadas: 3,
  confirmadas: 3,
  nacks: 0,
  devolvidas: 0,
};

export const getFilasEstado: EstadoFila = {
  nome: 'lab.tarefas.emails',
  tipo: 'classic',
  duravel: true,
  exclusiva: false,
  autoDelete: false,
  argumentos: {
    'x-queue-type': 'classic',
  },
  politica: 'lab-dlx',
  mensagens: 333,
  prontas: 333,
  naoConfirmadas: 0,
  lider: 'rabbit@rabbitmq-1',
  membros: [],
  online: [],
  consumidorAtivo: null,
  consumidores: [],
};

export const postFilasObter: Obtencao = {
  vazia: false,
  restantes: 3,
  acao: 'NACK_REQUEUE',
  mensagem: {
    corpo: 'email-1',
    exchange: '',
    routingKey: 'lab.tarefas.emails',
    redelivered: false,
    deliveryTag: 1,
    offset: null,
    propriedades: {
      contentType: 'text/plain',
      deliveryMode: 2,
      priority: null,
      expiration: null,
      messageId: null,
      correlationId: null,
      replyTo: null,
      timestamp: null,
      headers: {},
    },
    mortes: [],
    resumoMortes: null,
  },
};

export const postFilasPurgar: Purga = {
  fila: 'lab.tarefas.emails',
  removidas: 3,
};

export const postFilasDeclarar: Declaracao = {
  nome: 'teste.minha-fila',
  mensagens: 0,
  consumidores: 0,
  existeAposFecharConexao: true,
};

export const deleteFilasTeste: Remocao = {
  nome: 'teste.minha-fila',
  removido: true,
};

export const postConsumidores: Consumidor = {
  nome: 'A',
  fila: 'lab.tarefas.emails',
  modo: 'ACK',
  prefetch: 10,
  atrasoMs: 1500,
  prioridade: null,
  tag: 'A-sess',
  recebidas: 0,
  confirmadas: 0,
  rejeitadas: 0,
  pendentes: 0,
};

export const getConsumidores: Consumidor[] = [
  {
    nome: 'A',
    fila: 'lab.tarefas.emails',
    modo: 'ACK',
    prefetch: 10,
    atrasoMs: 1500,
    prioridade: null,
    tag: 'A-sess',
    recebidas: 0,
    confirmadas: 0,
    rejeitadas: 0,
    pendentes: 0,
  },
];

export const deleteConsumidor: Remocao = {
  nome: 'A',
  removido: true,
};

export const deleteConsumidores: Remocao[] = [];

export const getRoteamentoTopologia: Topologia = {
  exchanges: [
    {
      nome: 'lab.alternativo',
      tipo: 'fanout',
      argumentos: {},
      bindings: [
        {
          destino: 'lab.nao-roteadas',
          tipoDestino: 'queue',
          routingKey: '',
          argumentos: {},
          propertiesKey: '~',
        },
      ],
    },
    {
      nome: 'lab.cabecalhos',
      tipo: 'headers',
      argumentos: {},
      bindings: [
        {
          destino: 'lab.auditoria',
          tipoDestino: 'queue',
          routingKey: '',
          argumentos: {
            prioridade: 'alta',
            vip: 'sim',
            'x-match': 'any',
          },
          propertiesKey: '~1K8xTw',
        },
        {
          destino: 'lab.pedidos.sp',
          tipoDestino: 'queue',
          routingKey: '',
          argumentos: {
            tipo: 'pedido',
            uf: 'sp',
            'x-match': 'all',
          },
          propertiesKey: '~cygW9A',
        },
      ],
    },
    {
      nome: 'lab.direto',
      tipo: 'direct',
      argumentos: {},
      bindings: [
        {
          destino: 'lab.pedidos.rj',
          tipoDestino: 'queue',
          routingKey: 'rj',
          argumentos: {},
          propertiesKey: 'rj',
        },
        {
          destino: 'lab.pedidos.sp',
          tipoDestino: 'queue',
          routingKey: 'sp',
          argumentos: {},
          propertiesKey: 'sp',
        },
      ],
    },
    {
      nome: 'lab.dlx',
      tipo: 'direct',
      argumentos: {},
      bindings: [
        {
          destino: 'lab.dlq.pagamentos',
          tipoDestino: 'queue',
          routingKey: 'dlq',
          argumentos: {},
          propertiesKey: 'dlq',
        },
        {
          destino: 'lab.dlq.tarefas',
          tipoDestino: 'queue',
          routingKey: 'tarefas',
          argumentos: {},
          propertiesKey: 'tarefas',
        },
        {
          destino: 'lab.pagamentos',
          tipoDestino: 'queue',
          routingKey: 'pagamentos',
          argumentos: {},
          propertiesKey: 'pagamentos',
        },
        {
          destino: 'lab.pagamentos.espera',
          tipoDestino: 'queue',
          routingKey: 'espera',
          argumentos: {},
          propertiesKey: 'espera',
        },
      ],
    },
    {
      nome: 'lab.eventos-particionados',
      tipo: 'direct',
      argumentos: {
        'x-super-stream': true,
      },
      bindings: [
        {
          destino: 'lab.eventos-particionados-0',
          tipoDestino: 'queue',
          routingKey: '0',
          argumentos: {
            'x-stream-partition-order': 0,
          },
          propertiesKey: '0~iKEaZQ',
        },
        {
          destino: 'lab.eventos-particionados-1',
          tipoDestino: 'queue',
          routingKey: '1',
          argumentos: {
            'x-stream-partition-order': 1,
          },
          propertiesKey: '1~1jlUUQ',
        },
        {
          destino: 'lab.eventos-particionados-2',
          tipoDestino: 'queue',
          routingKey: '2',
          argumentos: {
            'x-stream-partition-order': 2,
          },
          propertiesKey: '2~eQ_kzA',
        },
      ],
    },
    {
      nome: 'lab.notificacoes',
      tipo: 'fanout',
      argumentos: {},
      bindings: [
        {
          destino: 'lab.auditoria',
          tipoDestino: 'queue',
          routingKey: '',
          argumentos: {},
          propertiesKey: '~',
        },
        {
          destino: 'lab.tarefas.emails',
          tipoDestino: 'queue',
          routingKey: '',
          argumentos: {},
          propertiesKey: '~',
        },
      ],
    },
    {
      nome: 'lab.pedidos',
      tipo: 'topic',
      argumentos: {
        'alternate-exchange': 'lab.alternativo',
      },
      bindings: [
        {
          destino: 'lab.auditoria',
          tipoDestino: 'queue',
          routingKey: 'pagamento.#',
          argumentos: {},
          propertiesKey: 'pagamento.%23',
        },
        {
          destino: 'lab.auditoria',
          tipoDestino: 'queue',
          routingKey: 'pedido.#',
          argumentos: {},
          propertiesKey: 'pedido.%23',
        },
        {
          destino: 'lab.pedidos.cancelados',
          tipoDestino: 'queue',
          routingKey: 'pedido.cancelado.*',
          argumentos: {},
          propertiesKey: 'pedido.cancelado.%2A',
        },
        {
          destino: 'lab.pedidos.sp',
          tipoDestino: 'queue',
          routingKey: '*.*.sp',
          argumentos: {},
          propertiesKey: '%2A.%2A.sp',
        },
      ],
    },
  ],
  filas: [
    {
      nome: 'lab.auditoria',
      mensagens: 6,
    },
    {
      nome: 'lab.demo.duravel-persistente',
      mensagens: 3,
    },
    {
      nome: 'lab.demo.duravel-transiente',
      mensagens: 13,
    },
    {
      nome: 'lab.demo.transiente-persistente',
      mensagens: 13,
    },
    {
      nome: 'lab.demo.transiente-transiente',
      mensagens: 13,
    },
    {
      nome: 'lab.dlq.pagamentos',
      mensagens: 3,
    },
    {
      nome: 'lab.dlq.tarefas',
      mensagens: 2,
    },
    {
      nome: 'lab.frete.consultas',
      mensagens: 0,
    },
    {
      nome: 'lab.nao-roteadas',
      mensagens: 1,
    },
    {
      nome: 'lab.pagamentos',
      mensagens: 0,
    },
    {
      nome: 'lab.pagamentos.espera',
      mensagens: 0,
    },
    {
      nome: 'lab.pedidos.cancelados',
      mensagens: 1,
    },
    {
      nome: 'lab.pedidos.prioridade',
      mensagens: 0,
    },
    {
      nome: 'lab.pedidos.prioridade-quorum',
      mensagens: 0,
    },
    {
      nome: 'lab.pedidos.quorum',
      mensagens: 0,
    },
    {
      nome: 'lab.pedidos.rj',
      mensagens: 1,
    },
    {
      nome: 'lab.pedidos.sac',
      mensagens: 0,
    },
    {
      nome: 'lab.pedidos.sp',
      mensagens: 10,
    },
    {
      nome: 'lab.tarefas.emails',
      mensagens: 333,
    },
    {
      nome: 'lab.tarefas.notas',
      mensagens: 3,
    },
    {
      nome: 'lab.tarefas.relatorios',
      mensagens: 3,
    },
  ],
};

export const postRoteamentoPublicar: Roteamento = {
  exchange: 'lab.pedidos',
  routingKey: 'pedido.criado.sp',
  confirmada: true,
  devolvida: null,
  entregas: [
    {
      fila: 'lab.auditoria',
      antes: 6,
      depois: 7,
      recebeu: true,
    },
    {
      fila: 'lab.pedidos.cancelados',
      antes: 1,
      depois: 1,
      recebeu: false,
    },
    {
      fila: 'lab.pedidos.sp',
      antes: 10,
      depois: 11,
      recebeu: true,
    },
    {
      fila: 'lab.nao-roteadas',
      antes: 1,
      depois: 1,
      recebeu: false,
    },
  ],
  viaAlternateExchange: false,
};

export const postRoteamentoBindings: BindingTopologia = {
  destino: 'lab.pedidos.rj',
  tipoDestino: 'queue',
  routingKey: 'pedido.*.rj',
  argumentos: {},
  propertiesKey: null,
};

export const postRoteamentoBindingsRemover: Remocao = {
  nome: 'lab.pedidos → lab.pedidos.rj (pedido.*.rj)',
  removido: true,
};

export const postConsoleHttp: ConsoleResposta = {
  status: 200,
  resposta:
    '[ {\n  "name" : "/",\n  "description" : "Default virtual host",\n  "metadata" : {\n    "description" : "Default virtual host",\n    "tags" : [ ],\n    "default_queue_type" : "classic"\n  },\n  "tags" : [ ],\n  "default_queue_type" : "classic",\n  "protected_from_deletion" : false,\n  "tracing" : false,\n  "cluster_state" : {\n    "rabbit@rabbitmq-1" : "running",\n    "rabbit@rabbitmq-2" : "running",\n    "rabbit@rabbitmq-3" : "running"\n  }\n}, {\n  "messages" : 772,\n  "name" : "lab",\n  "recv_oct" : 107621,\n  "send_oct" : 155046,\n  "description" : "Laboratório de estudo do RabbitMQ",\n  "metadata" : {\n    "description" : "Laboratório de estudo do RabbitMQ",\n    "tags" : [ ],\n    "default_queue_type" : "classic"\n  },\n  "tags" : [ ],\n  "default_queue_type" : "classic",\n  "messages_ready" : 772,\n  "messages_unacknowledged" : 0,\n  "protected_from_deletion" : false,\n  "tracing" : false,\n  "cluster_state" : {\n    "rabbit@rabbitmq-1" : "running",\n    "rabbit@rabbitmq-2" : "running",\n    "rabbit@rabbitmq-3" : "running"\n  },\n  "message_stats" : {\n    "ack" : 261,\n    "ack_details" : {\n      "rate" : 0.0\n    },\n    "confirm" : 204,\n    "confirm_details" : {\n      "rate" : 0.0\n    },\n    "deliver" : 254,\n    "deliver_details" : {\n      "rate" : 0.0\n    },\n    "deliver_get" : 382,\n    "deliver_get_details" : {\n      "rate" : 0.0\n    },\n    "deliver_no_ack" : 25,\n    "deliver_no_ack_details" : {\n      "rate" : 0.0\n    },\n    "drop_unroutable" : 1,\n    "drop_unroutable_details" : {\n      "rate" : 0.0\n    },\n    "get" : 103,\n    "get_details" : {\n      "rate" : 0.0\n    },\n    "get_empty" : 29,\n    "get_empty_details" : {\n      "rate" : 0.0\n    },\n    "get_no_ack" : 0,\n    "get_no_ack_details" : {\n      "rate" : 0.0\n    },\n    "publish" : 717,\n    "publish_details" : {\n      "rate" : 0.0\n    },\n    "redeliver" : 63,\n    "redeliver_details" : {\n      "rate" : 0.0\n    },\n    "return_unroutable" : 3,\n    "return_unroutable_details" : {\n      "rate" : 0.0\n    }\n  },\n  "recv_oct_details" : {\n    "rate" : 4.8\n  },\n  "send_oct_details" : {\n    "rate" : 4.8\n  },\n  "messages_details" : {\n    "rate" : 0.0\n  },\n  "messages_unacknowledged_details" : {\n    "rate" : 0.0\n  },\n  "messages_ready_details" : {\n    "rate" : 0.0\n  }\n} ]',
  tipoConteudo: 'application/json',
};

export const postConsoleAmqp: ConsoleResposta = {
  status: 403,
  resposta:
    "O RabbitMQ recusou o basic.publish (403 ACCESS_REFUSED): ACCESS_REFUSED - write access to exchange 'lab.pedidos' in vhost 'lab' refused for user 'lab_leitor'",
  tipoConteudo: 'amqp',
};

export const postConfiabilidadePublicar: PublicacaoMatriz = {
  recriadas: [],
  publicacoes: [
    {
      destino: 'lab//lab.demo.duravel-persistente',
      publicadas: 2,
      confirmadas: 2,
      nacks: 0,
      devolvidas: 0,
    },
    {
      destino: 'lab//lab.demo.duravel-transiente',
      publicadas: 2,
      confirmadas: 2,
      nacks: 0,
      devolvidas: 0,
    },
    {
      destino: 'lab//lab.demo.transiente-persistente',
      publicadas: 2,
      confirmadas: 2,
      nacks: 0,
      devolvidas: 0,
    },
    {
      destino: 'lab//lab.demo.transiente-transiente',
      publicadas: 2,
      confirmadas: 2,
      nacks: 0,
      devolvidas: 0,
    },
  ],
};

export const getConfiabilidadeMatriz: Matriz = {
  celulas: [
    {
      fila: 'lab.demo.duravel-persistente',
      filaDuravel: true,
      mensagemPersistente: true,
      existe: true,
      mensagens: 5,
      no: 'rabbit@rabbitmq-1',
    },
    {
      fila: 'lab.demo.duravel-transiente',
      filaDuravel: true,
      mensagemPersistente: false,
      existe: true,
      mensagens: 15,
      no: 'rabbit@rabbitmq-1',
    },
    {
      fila: 'lab.demo.transiente-persistente',
      filaDuravel: false,
      mensagemPersistente: true,
      existe: true,
      mensagens: 15,
      no: 'rabbit@rabbitmq-1',
    },
    {
      fila: 'lab.demo.transiente-transiente',
      filaDuravel: false,
      mensagemPersistente: false,
      existe: true,
      mensagens: 15,
      no: 'rabbit@rabbitmq-1',
    },
  ],
  uptimeNo1Segundos: 2940,
};

export const postConfiabilidadeInterromper: Interrupcao = {
  modo: 'ACK_MANUAL',
  antes: 5,
  entregues: 5,
  processadas: 1,
  perdidas: 0,
  devolvidas: 4,
  depois: 4,
};

export const getDlxEstado: EstadoDlx = {
  filas: [
    {
      nome: 'lab.pagamentos',
      papel: 'Pagamentos (quorum, DLX por argumento, delivery-limit 5)',
      tipo: 'quorum',
      argumentos: {
        'x-dead-letter-exchange': 'lab.dlx',
        'x-dead-letter-routing-key': 'dlq',
        'x-delivery-limit': 5,
        'x-queue-type': 'quorum',
      },
      politica: null,
      prontas: 0,
      naoConfirmadas: 0,
      deliveryLimit: 5,
    },
    {
      nome: 'lab.pagamentos.espera',
      papel: 'Fila de espera: TTL de 5 s e DLX de volta para lab.pagamentos',
      tipo: 'classic',
      argumentos: {
        'x-dead-letter-exchange': 'lab.dlx',
        'x-dead-letter-routing-key': 'pagamentos',
        'x-message-ttl': 5000,
        'x-queue-type': 'classic',
      },
      politica: null,
      prontas: 0,
      naoConfirmadas: 0,
      deliveryLimit: null,
    },
    {
      nome: 'lab.dlq.pagamentos',
      papel: 'DLQ dos pagamentos: expired, rejected, delivery_limit',
      tipo: 'classic',
      argumentos: {
        'x-queue-type': 'classic',
      },
      politica: null,
      prontas: 3,
      naoConfirmadas: 0,
      deliveryLimit: null,
    },
    {
      nome: 'lab.tarefas.emails',
      papel: 'Fila de tarefas da loja (DLX pela policy lab-dlx)',
      tipo: 'classic',
      argumentos: {
        'x-queue-type': 'classic',
      },
      politica: 'lab-dlx',
      prontas: 333,
      naoConfirmadas: 0,
      deliveryLimit: null,
    },
    {
      nome: 'lab.tarefas.relatorios',
      papel: 'Limite de 3 mensagens: descarta a mais antiga (drop-head → DLX pela policy)',
      tipo: 'classic',
      argumentos: {
        'x-max-length': 3,
        'x-overflow': 'drop-head',
        'x-queue-type': 'classic',
      },
      politica: 'lab-dlx',
      prontas: 3,
      naoConfirmadas: 0,
      deliveryLimit: null,
    },
    {
      nome: 'lab.tarefas.notas',
      papel: 'Limite de 3 mensagens: recusa a publicação (reject-publish → basic.nack)',
      tipo: 'classic',
      argumentos: {
        'x-max-length': 3,
        'x-overflow': 'reject-publish',
        'x-queue-type': 'classic',
      },
      politica: 'lab-dlx',
      prontas: 3,
      naoConfirmadas: 0,
      deliveryLimit: null,
    },
    {
      nome: 'lab.dlq.tarefas',
      papel: 'DLQ das filas lab.tarefas.* (via policy lab-dlx)',
      tipo: 'classic',
      argumentos: {
        'x-queue-type': 'classic',
      },
      politica: null,
      prontas: 2,
      naoConfirmadas: 0,
      deliveryLimit: null,
    },
  ],
};

export const postDlxPublicar: Publicacao = {
  destino: 'lab//lab.pagamentos',
  publicadas: 1,
  confirmadas: 1,
  nacks: 0,
  devolvidas: 0,
};

export const getDlxMensagens: Mensagem[] = [
  {
    corpo: 'pag-ttl',
    exchange: 'lab.dlx',
    routingKey: 'dlq',
    redelivered: false,
    deliveryTag: null,
    offset: null,
    propriedades: {
      contentType: 'text/plain',
      deliveryMode: 2,
      priority: null,
      expiration: null,
      messageId: 'msg-48228-1',
      correlationId: null,
      replyTo: null,
      timestamp: null,
      headers: {
        'x-death': [
          {
            count: 1,
            exchange: '',
            'original-expiration': '300',
            queue: 'lab.pagamentos',
            reason: 'expired',
            'routing-keys': ['lab.pagamentos'],
            time: 1797200748,
          },
        ],
        'x-first-death-exchange': '',
        'x-first-death-queue': 'lab.pagamentos',
        'x-first-death-reason': 'expired',
        'x-last-death-exchange': '',
        'x-last-death-queue': 'lab.pagamentos',
        'x-last-death-reason': 'expired',
      },
    },
    mortes: [
      {
        fila: 'lab.pagamentos',
        motivo: 'expired',
        contagem: 1,
        exchange: '',
        routingKeys: ['lab.pagamentos'],
        hora: '2026-12-13T22:25:48Z',
      },
    ],
    resumoMortes: 'expired ×1 em lab.pagamentos',
  },
];

export const getQuorumEstado: EstadoQuorum = {
  fila: 'lab.pedidos.quorum',
  lider: 'rabbit@rabbitmq-2',
  mensagens: 0,
  temQuorum: true,
  estado: 'running',
  membros: [
    {
      no: 'rabbit@rabbitmq-1',
      online: true,
      lider: false,
    },
    {
      no: 'rabbit@rabbitmq-2',
      online: true,
      lider: true,
    },
    {
      no: 'rabbit@rabbitmq-3',
      online: true,
      lider: false,
    },
  ],
  nos: [
    {
      nome: 'rabbit@rabbitmq-1',
      emExecucao: true,
    },
    {
      nome: 'rabbit@rabbitmq-2',
      emExecucao: true,
    },
    {
      nome: 'rabbit@rabbitmq-3',
      emExecucao: true,
    },
  ],
};

export const postQuorumPublicar: Publicacao = {
  destino: 'lab//lab.pedidos.quorum',
  publicadas: 5,
  confirmadas: 5,
  nacks: 0,
  devolvidas: 0,
};

export const postQuorumConsumir: Consumo = {
  fila: 'lab.pedidos.quorum',
  obtidas: 5,
  restantes: 0,
  corpos: [
    'pedido-751-001',
    'pedido-751-002',
    'pedido-751-003',
    'pedido-751-004',
    'pedido-751-005',
  ],
  prioridades: [null, null, null, null, null],
};

export const getStreamsEstado: EstadoStreams = {
  stream: {
    nome: 'lab.eventos',
    mensagens: 91,
    lider: 'rabbit@rabbitmq-2',
    membros: ['rabbit@rabbitmq-1', 'rabbit@rabbitmq-2', 'rabbit@rabbitmq-3'],
    argumentos: {
      'x-max-age': '7D',
      'x-max-length-bytes': 100000000,
      'x-queue-leader-locator': 'client-local',
      'x-queue-type': 'stream',
      'x-stream-max-segment-size-bytes': 5000000,
    },
  },
  particoes: [
    {
      nome: 'lab.eventos-particionados-0',
      mensagens: 55,
      lider: 'rabbit@rabbitmq-1',
      membros: ['rabbit@rabbitmq-1', 'rabbit@rabbitmq-2', 'rabbit@rabbitmq-3'],
      argumentos: {
        'x-queue-leader-locator': 'client-local',
        'x-queue-type': 'stream',
      },
    },
    {
      nome: 'lab.eventos-particionados-1',
      mensagens: 137,
      lider: 'rabbit@rabbitmq-1',
      membros: ['rabbit@rabbitmq-1', 'rabbit@rabbitmq-2', 'rabbit@rabbitmq-3'],
      argumentos: {
        'x-queue-leader-locator': 'client-local',
        'x-queue-type': 'stream',
      },
    },
    {
      nome: 'lab.eventos-particionados-2',
      mensagens: 84,
      lider: 'rabbit@rabbitmq-2',
      membros: ['rabbit@rabbitmq-1', 'rabbit@rabbitmq-2', 'rabbit@rabbitmq-3'],
      argumentos: {
        'x-queue-leader-locator': 'client-local',
        'x-queue-type': 'stream',
      },
    },
  ],
};

export const postStreamsPublicar: PublicacaoStream = {
  destino: 'lab.eventos-particionados',
  publicadas: 6,
  confirmadas: 6,
  particoes: {
    'lab.eventos-particionados-0': 1,
    'lab.eventos-particionados-1': 2,
    'lab.eventos-particionados-2': 3,
  },
};

export const postStreamsLer: LeituraStream = {
  mensagens: [
    {
      offset: 0,
      hora: '2026-12-13T21:41:31.229Z',
      corpo: 'evento-98092 pedido 1001 criado',
      particao: null,
    },
    {
      offset: 1,
      hora: '2026-12-13T21:41:31.229Z',
      corpo: 'evento-98093 pedido 1002 criado',
      particao: null,
    },
    {
      offset: 2,
      hora: '2026-12-13T21:41:31.229Z',
      corpo: 'evento-98094 pedido 1003 criado',
      particao: null,
    },
    {
      offset: 3,
      hora: '2026-12-13T21:41:31.229Z',
      corpo: 'evento-98095 pedido 1004 criado',
      particao: null,
    },
    {
      offset: 4,
      hora: '2026-12-13T21:41:31.229Z',
      corpo: 'evento-98096 pedido 1005 criado',
      particao: null,
    },
  ],
  offsetArmazenado: null,
  offsetInicial: 0,
  offsetFinal: 4,
};

export const postRpcConsultar: ConsultasFrete = {
  modo: 'DIRECT_REPLY_TO',
  consultas: [
    {
      correlationId: 'frete-e4bd4f74',
      replyTo:
        'amq.rabbitmq.reply-to.g1h2AA5yZXBseUAzMjk0NzQ3MwAAZTAAAAAAax8Nug==.BtWcuQTwQh27Zn/TjRrT1A==',
      cep: '78000-000',
      valor: 31.5,
      prazoDias: 4,
      duracaoMs: 1.1,
      timeout: false,
    },
    {
      correlationId: 'frete-cd6780c9',
      replyTo:
        'amq.rabbitmq.reply-to.g1h2AA5yZXBseUAzMjk0NzQ3MwAAZTAAAAAAax8Nug==.BtWcuQTwQh27Zn/TjRrT1A==',
      cep: '78000-000',
      valor: 31.5,
      prazoDias: 4,
      duracaoMs: 1.0,
      timeout: false,
    },
  ],
};

export const postFluxoPrioridadePublicar: Publicacao = {
  destino: 'lab//lab.pedidos.prioridade',
  publicadas: 5,
  confirmadas: 5,
  nacks: 0,
  devolvidas: 0,
};

export const postFluxoPrioridadeConsumir: Consumo = {
  fila: 'lab.pedidos.prioridade',
  obtidas: 5,
  restantes: 0,
  corpos: ['vip-1', 'vip-2', 'normal-01', 'normal-02', 'normal-03'],
  prioridades: [9, 9, null, null, null],
};

export const getFluxoAlarmes: Alarmes = {
  nos: [
    {
      nome: 'rabbit@rabbitmq-1',
      memoriaUsadaBytes: 138313728,
      memoriaLimiteBytes: 483183820,
      alarmeMemoria: false,
      alarmeDisco: false,
    },
    {
      nome: 'rabbit@rabbitmq-2',
      memoriaUsadaBytes: 129990656,
      memoriaLimiteBytes: 483183820,
      alarmeMemoria: false,
      alarmeDisco: false,
    },
    {
      nome: 'rabbit@rabbitmq-3',
      memoriaUsadaBytes: 128827392,
      memoriaLimiteBytes: 483183820,
      alarmeMemoria: false,
      alarmeDisco: false,
    },
  ],
  conexaoBloqueada: false,
  motivo: null,
  desde: null,
};

export const postFluxoPublicarTeste: Publicacao = {
  destino: 'lab//lab.tarefas.emails',
  publicadas: 1,
  confirmadas: 1,
  nacks: 0,
  devolvidas: 0,
};

export const getObservabilidadePainel: Painel = {
  taxas: {
    publicacao: 2.4,
    entrega: 1.2,
    ack: 0.2,
    redelivery: 0.6,
  },
  totais: {
    mensagens: 772,
    prontas: 772,
    naoConfirmadas: 0,
  },
  filas: [
    {
      nome: 'lab.auditoria',
      prontas: 6,
      naoConfirmadas: 0,
      consumidores: 0,
      utilizacao: 0.0,
      taxaPublicacao: 0.0,
      taxaEntrega: 0.0,
    },
    {
      nome: 'lab.demo.duravel-persistente',
      prontas: 3,
      naoConfirmadas: 0,
      consumidores: 0,
      utilizacao: 0.0,
      taxaPublicacao: 0.4,
      taxaEntrega: 1.0,
    },
    {
      nome: 'lab.demo.duravel-transiente',
      prontas: 13,
      naoConfirmadas: 0,
      consumidores: 0,
      utilizacao: 0.0,
      taxaPublicacao: 0.4,
      taxaEntrega: 0.0,
    },
    {
      nome: 'lab.demo.transiente-persistente',
      prontas: 13,
      naoConfirmadas: 0,
      consumidores: 0,
      utilizacao: 0.0,
      taxaPublicacao: 0.4,
      taxaEntrega: 0.0,
    },
    {
      nome: 'lab.demo.transiente-transiente',
      prontas: 13,
      naoConfirmadas: 0,
      consumidores: 0,
      utilizacao: 0.0,
      taxaPublicacao: 0.4,
      taxaEntrega: 0.0,
    },
    {
      nome: 'lab.dlq.pagamentos',
      prontas: 3,
      naoConfirmadas: 0,
      consumidores: 0,
      utilizacao: 0.0,
      taxaPublicacao: 0.0,
      taxaEntrega: 0.0,
    },
  ],
};

export const getObservabilidadePrometheus: Metricas = {
  caminho: '/metrics/per-object',
  totalLinhas: 2972,
  linhasFiltradas: 29,
  linhas: [
    'rabbitmq_queue_messages_ready{vhost="lab",queue="lab.tarefas.emails"} 0',
    'rabbitmq_queue_messages_unacked{vhost="lab",queue="lab.tarefas.emails"} 0',
    'rabbitmq_queue_messages{vhost="lab",queue="lab.tarefas.emails"} 0',
    'rabbitmq_queue_process_reductions_total{vhost="lab",queue="lab.tarefas.emails"} 249328',
    'rabbitmq_queue_consumers{vhost="lab",queue="lab.tarefas.emails"} 0',
    'rabbitmq_queue_consumer_capacity{vhost="lab",queue="lab.tarefas.emails"} 0',
    'rabbitmq_queue_consumer_utilisation{vhost="lab",queue="lab.tarefas.emails"} 0',
    'rabbitmq_queue_process_memory_bytes{vhost="lab",queue="lab.tarefas.emails"} 427736',
  ],
  comparacao: [
    {
      metrica: 'rabbitmq_queue_consumers',
      prometheus: 0.0,
      api: 0,
      campoApi: 'consumers',
    },
    {
      metrica: 'rabbitmq_queue_messages',
      prometheus: 0.0,
      api: 333,
      campoApi: 'messages',
    },
    {
      metrica: 'rabbitmq_queue_messages_ready',
      prometheus: 0.0,
      api: 333,
      campoApi: 'messages_ready',
    },
    {
      metrica: 'rabbitmq_queue_messages_unacked',
      prometheus: 0.0,
      api: 0,
      campoApi: 'messages_unacknowledged',
    },
  ],
  observacao:
    'A API atualiza a cada 5 s (collect_statistics_interval) e o Prometheus a cada leitura: diferenças pequenas são normais.',
};

export const postObservabilidadeCarga: Carga = {
  ligado: false,
  porSegundo: 20,
  fila: 'lab.tarefas.emails',
  publicadas: 0,
};

export const CHAMADA_EXEMPLO: Chamada = {
  alvo: 'AMQP',
  cli: 'docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --exchange lab.pedidos --routing-key pedido.criado.sp --payload x',
  metodo: 'basic.publish',
  caminho: 'lab/lab.pedidos/pedido.criado.sp',
  status: 200,
  duracaoMs: 1.2,
  identidade: 'usuário lab_app',
  cabecalhos: ['delivery_mode: 2 (persistente)'],
  corpo: 'x',
  resposta: null,
  erro: null,
};

export const RESPOSTAS: Record<string, unknown> = {
  'GET /v1/sistema/saude': getSistemaSaude,
  'GET /v1/sistema/status': getSistemaStatus,
  'POST /v1/sistema/preparar': postSistemaPreparar,
  'POST /v1/sistema/recriar': postSistemaRecriar,
  'GET /v1/sistema/credenciais': getSistemaCredenciais,
  'POST /v1/filas/publicar': postFilasPublicar,
  'GET /v1/filas/estado': getFilasEstado,
  'POST /v1/filas/obter': postFilasObter,
  'POST /v1/filas/purgar': postFilasPurgar,
  'POST /v1/filas/declarar': postFilasDeclarar,
  'DELETE /v1/filas/teste.minha-fila': deleteFilasTeste,
  'POST /v1/consumidores': postConsumidores,
  'GET /v1/consumidores': getConsumidores,
  'DELETE /v1/consumidores/A': deleteConsumidor,
  'DELETE /v1/consumidores': deleteConsumidores,
  'GET /v1/roteamento/topologia': getRoteamentoTopologia,
  'POST /v1/roteamento/publicar': postRoteamentoPublicar,
  'POST /v1/roteamento/bindings': postRoteamentoBindings,
  'POST /v1/roteamento/bindings/remover': postRoteamentoBindingsRemover,
  'POST /v1/console/http': postConsoleHttp,
  'POST /v1/console/amqp': postConsoleAmqp,
  'POST /v1/confiabilidade/publicar': postConfiabilidadePublicar,
  'GET /v1/confiabilidade/matriz': getConfiabilidadeMatriz,
  'POST /v1/confiabilidade/interromper': postConfiabilidadeInterromper,
  'GET /v1/dlx/estado': getDlxEstado,
  'POST /v1/dlx/publicar': postDlxPublicar,
  'GET /v1/dlx/mensagens': getDlxMensagens,
  'GET /v1/quorum/estado': getQuorumEstado,
  'POST /v1/quorum/publicar': postQuorumPublicar,
  'POST /v1/quorum/consumir': postQuorumConsumir,
  'GET /v1/streams/estado': getStreamsEstado,
  'POST /v1/streams/publicar': postStreamsPublicar,
  'POST /v1/streams/ler': postStreamsLer,
  'POST /v1/rpc/consultar': postRpcConsultar,
  'POST /v1/fluxo/prioridade/publicar': postFluxoPrioridadePublicar,
  'POST /v1/fluxo/prioridade/consumir': postFluxoPrioridadeConsumir,
  'GET /v1/fluxo/alarmes': getFluxoAlarmes,
  'POST /v1/fluxo/publicar-teste': postFluxoPublicarTeste,
  'GET /v1/observabilidade/painel': getObservabilidadePainel,
  'GET /v1/observabilidade/prometheus': getObservabilidadePrometheus,
  'POST /v1/observabilidade/carga': postObservabilidadeCarga,
};
