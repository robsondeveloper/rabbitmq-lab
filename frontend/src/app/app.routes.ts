import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    title: 'RabbitMQ Lab',
    loadComponent: () =>
      import('./features/inicio/inicio-page/inicio-page').then((m) => m.InicioPage),
  },
  {
    path: 'filas',
    title: 'Filas e consumo · RabbitMQ Lab',
    loadComponent: () => import('./features/filas/filas-page/filas-page').then((m) => m.FilasPage),
  },
  {
    path: 'roteamento',
    title: 'Exchanges e roteamento · RabbitMQ Lab',
    loadComponent: () =>
      import('./features/roteamento/roteamento-page/roteamento-page').then((m) => m.RoteamentoPage),
  },
  {
    path: 'rpc',
    title: 'Request/Reply · RabbitMQ Lab',
    loadComponent: () => import('./features/rpc/rpc-page/rpc-page').then((m) => m.RpcPage),
  },
  {
    path: 'confiabilidade',
    title: 'Confirmações e durabilidade · RabbitMQ Lab',
    loadComponent: () =>
      import('./features/confiabilidade/confiabilidade-page/confiabilidade-page').then(
        (m) => m.ConfiabilidadePage,
      ),
  },
  {
    path: 'dlx',
    title: 'TTL, DLX e retentativas · RabbitMQ Lab',
    loadComponent: () => import('./features/dlx/dlx-page/dlx-page').then((m) => m.DlxPage),
  },
  {
    path: 'quorum',
    title: 'Quorum queues e cluster · RabbitMQ Lab',
    loadComponent: () =>
      import('./features/quorum/quorum-page/quorum-page').then((m) => m.QuorumPage),
  },
  {
    path: 'streams',
    title: 'Streams · RabbitMQ Lab',
    loadComponent: () =>
      import('./features/streams/streams-page/streams-page').then((m) => m.StreamsPage),
  },
  {
    path: 'fluxo',
    title: 'Prioridades e controle de fluxo · RabbitMQ Lab',
    loadComponent: () => import('./features/fluxo/fluxo-page/fluxo-page').then((m) => m.FluxoPage),
  },
  {
    path: 'observabilidade',
    title: 'Observabilidade · RabbitMQ Lab',
    loadComponent: () =>
      import('./features/observabilidade/observabilidade-page/observabilidade-page').then(
        (m) => m.ObservabilidadePage,
      ),
  },
  {
    path: 'console',
    title: 'Console · RabbitMQ Lab',
    loadComponent: () =>
      import('./features/console/console-page/console-page').then((m) => m.ConsolePage),
  },
  { path: '**', redirectTo: '' },
];
