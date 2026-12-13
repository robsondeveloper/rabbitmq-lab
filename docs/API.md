# RabbitMQ Lab — contrato da API REST

Backend Quarkus em `http://localhost:28880`. Todos os recursos ficam sob **`/v1`**: `/v1/filas` é o backend
(porta 28880). O `caminho` de cada `Chamada` mostrada no terminal é o endereço **no RabbitMQ**:
`lab/lab.pedidos/pedido.criado.sp` (exchange + routing key no vhost `lab`), `lab/lab.tarefas.emails` (fila),
`/api/queues/lab/lab.pedidos.quorum` (API HTTP de gerenciamento) ou `/metrics/per-object` (Prometheus).
Swagger e health check do backend ficam em `http://localhost:28880/q/...`.

O backend fala com o RabbitMQ por três clientes, cada um com um **ponto único de instrumentação**:

| Cliente | Para quê | Instrumentação |
|---|---|---|
| `com.rabbitmq:amqp-client` 5.38 (AMQP 0-9-1) | declarar, publicar, consumir, confirmar | `CanalInstrumentado` (envolve o `Channel`) |
| `com.rabbitmq:stream-client` 1.13 (protocolo stream) | producer, consumer por offset, super stream | `StreamInstrumentado` (envolve o `Environment`) |
| `java.net.http.HttpClient` | API de gerenciamento (`/api/...`) e métricas Prometheus | `HttpInstrumentado` |

Usuários: `lab_admin` prepara o lab pela API de gerenciamento; `lab_app` publica e consome por AMQP e stream;
`lab_leitor` só lê (usado no console para ver o `ACCESS_REFUSED`).

## Envelope didático

Toda resposta de sucesso vem embrulhada em `Resultado<T>`:

```jsonc
{
  "dados": { /* T */ },
  "chamadas": [ /* Chamada[] — na ordem em que aconteceram */ ],
  "duracaoMs": 14.7            // duração total da requisição no backend
}
```

```jsonc
// AMQP 0-9-1: um método do protocolo
{
  "alvo": "AMQP",
  "cli": "docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --exchange lab.pedidos --routing-key pedido.criado.sp --payload '{\"pedido\":1001}' --properties '{\"delivery_mode\":2,\"content_type\":\"application/json\"}'",
  "metodo": "basic.publish",
  "caminho": "lab/lab.pedidos/pedido.criado.sp",   // vhost/exchange/routing key ("" = default exchange: lab//lab.tarefas.emails)
  "status": 200,                 // reply code do AMQP: 200 ok, 312 NO_ROUTE, 403 ACCESS_REFUSED, 404 NOT_FOUND, 406 PRECONDITION_FAILED
  "duracaoMs": 0.4,
  "identidade": "usuário lab_app",
  "cabecalhos": ["mandatory: true", "delivery_mode: 2 (persistente)", "content_type: application/json"],
  "corpo": "{\"pedido\":1001}",
  "resposta": null,              // basic.publish não tem resposta; queue.declare-ok traz mensagens/consumidores
  "erro": null
}
// Método sem equivalente direto na CLI: o campo cli explica
{ "alvo": "AMQP", "metodo": "basic.qos", "caminho": "lab/lab.tarefas.emails", "status": 200,
  "cli": "# sem equivalente na CLI: basic.qos limita a 10 as entregas sem ack por consumidor neste canal (prefetch)", ... }
// Protocolo stream
{ "alvo": "STREAM", "metodo": "subscribe", "caminho": "lab/lab.eventos", "status": 1,
  "identidade": "usuário lab_app", "cabecalhos": ["offset: first"],
  "cli": "# sem equivalente na CLI: subscribe abre um consumidor no protocolo stream; para ver os consumidores ativos: docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-streams list_stream_consumers --vhost lab", ... }
// API de gerenciamento (HTTP)
{ "alvo": "GERENCIAMENTO", "metodo": "PUT", "caminho": "/api/queues/lab/lab.pedidos.quorum", "status": 201,
  "identidade": "usuário lab_admin", "cabecalhos": ["Authorization: Basic bGFi••••", "Content-Type: application/json"],
  "cli": "curl -s -u lab_admin -X PUT 'http://localhost:21672/api/queues/lab/lab.pedidos.quorum' -H 'Content-Type: application/json' --data-binary '{\"durable\":true,\"arguments\":{\"x-queue-type\":\"quorum\"}}'",
  "corpo": "{\"durable\":true,\"arguments\":{\"x-queue-type\":\"quorum\"}}", ... }
// Prometheus (endpoint interno, não publicado no host)
{ "alvo": "PROMETHEUS", "metodo": "GET", "caminho": "/metrics/per-object", "status": 200, "identidade": "anônimo",
  "cli": "docker exec -it rabbitmq-lab-rabbitmq-1 wget -qO- 'http://localhost:15692/metrics/per-object'", ... }
// Entrega a um consumidor simulado (só no fluxo SSE, nunca no envelope)
{ "alvo": "AMQP", "metodo": "EVENTO", "caminho": "lab/lab.tarefas.emails", "status": null,
  "identidade": "consumer consumidor-A", "cabecalhos": ["delivery_tag: 7", "redelivered: false"],
  "cli": "# sem equivalente na CLI: basic.deliver é empurrado pelo broker ao consumidor", ... }
```

| Alvo | `metodo` | `caminho` | `status` | `cli` |
|---|---|---|---|---|
| `AMQP` | `queue.declare`, `exchange.declare`, `queue.bind`, `queue.unbind`, `queue.purge`, `queue.delete`, `exchange.delete`, `basic.publish`, `basic.get`, `basic.consume`, `basic.cancel`, `basic.ack`, `basic.nack`, `basic.reject`, `basic.qos`, `confirm.select`, `basic.return`, `EVENTO` | `lab/<exchange>/<routing key>` ou `lab/<fila>` | reply code do AMQP (200 no sucesso) | `docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin ...` (v2), `docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl ...` ou `# sem equivalente na CLI: ...` / `# aproximado: ...` |
| `STREAM` | `declare`, `publish`, `subscribe`, `store_offset`, `query_offset` | `lab/<stream>` | código de resposta do protocolo stream (1 = OK) | `docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-streams ...` quando houver equivalente |
| `GERENCIAMENTO` | verbo HTTP | `/api/...` (path + query) | status HTTP | `curl -s -u lab_admin ... 'http://localhost:21672/api/...'` (o curl pede a senha: `lab_admin_senha`) |
| `PROMETHEUS` | `GET` | `/metrics` ou `/metrics/per-object` | status HTTP | `docker exec -it rabbitmq-lab-rabbitmq-1 wget -qO- 'http://localhost:15692/...'` |

- O container `rabbitmq-cli` traz o `rabbitmqadmin` **v2** (2.35.0) já configurado para `rabbitmq-1:15672`,
  vhost `lab`, usuário `lab_admin`: por isso os comandos não repetem `--vhost` nem credenciais.
- O `rabbitmqadmin` fala com a API HTTP: `publish message` e `get messages` produzem o mesmo efeito que
  `basic.publish` e `basic.get` (é o mesmo caminho da interface web), mas não são o mesmo protocolo.
- Em laços (publicar 20 mensagens), o terminal mostra as 8 primeiras chamadas iguais e uma linha-resumo
  `… mais N chamadas basic.publish iguais` (`metodo` igual ao da chamada repetida, `cli` = `null`).

### Mascaramento

- Senhas de usuários (`password`, `senha`, `password_hash` nos corpos JSON), `Authorization: Basic` (4 primeiros
  caracteres + `••••`) e o cookie Erlang.
- Regra: os 4 primeiros caracteres + `••••`; valores com menos de 8 caracteres viram `••••`.
- `corpo` e `resposta` truncados em 4.000 caracteres, com o sufixo `… (+N caracteres)`.
- A CLI `curl -u lab_admin` não leva a senha: o curl pergunta. A tela Início (credenciais) mostra as senhas de estudo.

### Erros

```jsonc
{ "status": 406, "mensagem": "O RabbitMQ recusou (406 PRECONDITION_FAILED): inequivalent arg 'x-max-priority' for queue 'lab.pedidos.prioridade' ...", "chamadas": [ /* até o erro */ ] }
```

| Situação | Status |
|---|---|
| Validação (Bean Validation) | 400 — formato padrão do Quarkus (`violations[]`), sem `chamadas` |
| O RabbitMQ recusou (`406 PRECONDITION_FAILED`: argumentos diferentes na redeclaração, fila exclusiva de outra conexão) | 409 |
| Requisição inválida para o RabbitMQ (API HTTP 400, `COMMAND_INVALID`) | 400 |
| Negado (`403 ACCESS_REFUSED`, HTTP 401/403) | 403 |
| Fila, exchange ou binding não existe (`404 NOT_FOUND`) | 404 |
| Bloqueio do console | 403, com a explicação e a alternativa |
| RabbitMQ fora do ar, sem quórum, publicadores bloqueados por alarme | 503, com mensagem que orienta o aluno |
| Timeout (confirmação que não chega, RPC sem resposta do broker) | 504 |

Datas em ISO-8601 (`2026-12-13T15:04:05Z`). Durações de configuração em milissegundos quando o RabbitMQ usa
milissegundos (`expiracaoMs`, `atrasoMs`, `x-message-ttl`); demais em segundos inteiros.

---

## Tipos comuns

```ts
type SituacaoPasso = 'CRIADO' | 'JA_EXISTIA' | 'ATUALIZADO';
type AcaoEntrega = 'ACK' | 'NACK_REQUEUE' | 'REJECT' | 'REJECT_REQUEUE';

interface Propriedades {
  contentType: string | null; deliveryMode: number | null; priority: number | null; expiration: string | null;
  messageId: string | null; correlationId: string | null; replyTo: string | null; timestamp: string | null;
  headers: Record<string, unknown>;          // x-death aparece também, já interpretado, em Mensagem.mortes
}
interface Morte {                             // uma entrada do cabeçalho x-death
  fila: string; motivo: 'rejected' | 'expired' | 'maxlen' | 'delivery_limit' | string; contagem: number;
  exchange: string; routingKeys: string[]; hora: string | null;
}
interface Mensagem {
  corpo: string; exchange: string; routingKey: string; redelivered: boolean; deliveryTag: number | null;
  offset: number | null;                      // só em streams
  propriedades: Propriedades; mortes: Morte[];
  resumoMortes: string | null;                // "expired ×1 em lab.pagamentos"
}
interface Publicacao { destino: string; publicadas: number; confirmadas: number; nacks: number; devolvidas: number; }
interface Remocao { nome: string; removido: boolean; }
```

---

## Sistema — `/v1/sistema` (módulo 1)

### `GET /v1/sistema/saude` → `Resultado<Saude>`

Badge de status (o frontend chama em silêncio a cada 15 s). **Nunca falha**. `GET /api/overview` e `GET /api/nodes`.

```jsonc
{ "estado": "ATIVO",          // ATIVO (3 nós running, vhost lab preparado) | DEGRADADO (nó parado, alarme, lab não preparado) | INDISPONIVEL
  "versao": "4.4.1", "latenciaMs": 3.1,
  "detalhe": "3 de 3 nós em execução; vhost lab com 24 filas" }
```

### `GET /v1/sistema/status` → `Resultado<Status>`

Cluster e vhost `lab`: `/api/overview`, `/api/nodes`, `/api/feature-flags`, `/api/queues/lab`, `/api/exchanges/lab`,
`/api/connections`. CLI: `docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl cluster_status`.

```jsonc
{ "versao": "4.4.1", "erlang": "29.2", "cluster": "rabbitmq-lab",
  "armazenamentoMetadados": "Khepri (Raft)",     // feature flag khepri_db habilitada
  "nos": [ { "nome": "rabbit@rabbitmq-1", "emExecucao": true, "memoriaUsadaBytes": 119250944, "memoriaLimiteBytes": 483183820,
             "alarmeMemoria": false, "discoLivreBytes": 52000000000, "discoLimiteBytes": 1000000000, "alarmeDisco": false,
             "uptimeSegundos": 3600, "processosErlang": 612 } ],
  "totais": { "filas": 24, "exchanges": 7, "conexoes": 3, "canais": 2, "consumidores": 0, "mensagens": 12, "prontas": 12, "naoConfirmadas": 0 },
  "filas": [ { "nome": "lab.pedidos.quorum", "tipo": "quorum", "duravel": true, "mensagens": 0, "prontas": 0, "naoConfirmadas": 0,
               "consumidores": 0, "no": "rabbit@rabbitmq-1", "membros": ["rabbit@rabbitmq-1", "rabbit@rabbitmq-2", "rabbit@rabbitmq-3"],
               "politica": null, "argumentos": { "x-queue-type": "quorum" } } ],
  "exchanges": [ { "nome": "lab.pedidos", "tipo": "topic", "duravel": true, "argumentos": { "alternate-exchange": "lab.alternativo" } } ],
  "conexoes": [ { "nome": "172.18.0.6:41234 -> 172.18.0.2:5672", "usuario": "lab_app", "cliente": "rabbitmq-lab-backend (requisições)", "no": "rabbit@rabbitmq-1", "canais": 0 } ],
  "alarmes": [] }
```

### `POST /v1/sistema/preparar` → `Resultado<Preparacao>`

Cria de forma **idempotente**, pela API de gerenciamento (`lab_admin`): vhost `lab`, usuários `lab_app` e
`lab_leitor` com permissões, exchanges, filas, bindings, policy `lab-dlx`, stream `lab.eventos` e o super stream
`lab.eventos-particionados` (este pelo protocolo stream). Na segunda execução todos os passos dizem `JA_EXISTIA`.

```jsonc
{ "passos": [ { "descricao": "Cluster com 3 nós em execução", "situacao": "JA_EXISTIA" },
              { "descricao": "Vhost lab", "situacao": "CRIADO" },
              { "descricao": "Fila lab.pedidos.quorum (quorum)", "situacao": "CRIADO" } ] }
```

### `POST /v1/sistema/recriar` → `Resultado<Preparacao>`

Apaga filas, streams, exchanges e a policy do lab (prefixos `lab.` e `teste.` no vhost `lab`) e roda o preparar.

### `GET /v1/sistema/credenciais` → `Resultado<Credenciais>`

```jsonc
{ "enderecos": [ { "nome": "Interface de gerenciamento", "url": "http://localhost:21672" }, { "nome": "AMQP", "url": "amqp://localhost:35672/lab" } ],
  "usuarios": [ { "nome": "lab_app", "senha": "lab_app_senha", "papel": "Aplicação: publica e consome",
                  "configure": "^(lab|teste)\\..*|^amq\\.gen-.*", "write": "...", "read": "..." } ],
  "observacao": "Senhas fixas de estudo ...",
  "comandos": [ "docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl cluster_status", "..." ] }
```

---

## Filas e consumo — `/v1/filas` (módulo 2)

### `GET /v1/filas/estado?fila=lab.tarefas.emails` → `Resultado<EstadoFila>`

`GET /api/queues/lab/<fila>` (números com até 5 s de atraso: intervalo de coleta das estatísticas).

```jsonc
{ "nome": "lab.tarefas.emails", "tipo": "classic", "duravel": true, "exclusiva": false, "autoDelete": false,
  "argumentos": {}, "politica": "lab-dlx", "mensagens": 20, "prontas": 12, "naoConfirmadas": 8, "lider": "rabbit@rabbitmq-1",
  "membros": [],                   // quorum/stream: os nós com réplica
  "online": [],                    // quorum: os membros que estão de pé
  "consumidorAtivo": null,         // single active consumer: tag do consumidor ativo
  "consumidores": [ { "tag": "consumidor-A", "prefetch": 10, "ackManual": true, "ativo": true, "prioridade": 0 } ] }
```

### `POST /v1/filas/declarar` → `Resultado<Declaracao>`

`queue.declare` com as flags. Fila exclusiva: declarada numa conexão temporária que é fechada no fim, para mostrar
que ela some (o backend confere com `GET /api/queues/lab/<fila>`).

```jsonc
// request
{ "nome": "lab.demo.minha-fila", "duravel": true, "exclusiva": false, "autoDelete": false }
// dados
{ "nome": "lab.demo.minha-fila", "mensagens": 0, "consumidores": 0, "existeAposFecharConexao": true }
```

### `POST /v1/filas/publicar` → `Resultado<Publicacao>`

`basic.publish` pela **default exchange** (`""`) com routing key = nome da fila, `quantidade` vezes, com confirmação.

```jsonc
{ "fila": "lab.tarefas.emails", "quantidade": 20, "prefixo": "email" }
```

### `POST /v1/filas/obter` → `Resultado<Obtencao>`

`basic.get` + `basic.ack` / `basic.nack(requeue=true)` / `basic.reject(requeue=false)` / `basic.reject(requeue=true)`.

```jsonc
// request
{ "fila": "lab.tarefas.emails", "acao": "NACK_REQUEUE" }
// dados
{ "vazia": false, "restantes": 19, "acao": "NACK_REQUEUE", "mensagem": { /* Mensagem */ } }
```

### `POST /v1/filas/purgar` → `Resultado<Purga>`

`queue.purge`. `{ "fila": "lab.tarefas.emails" }` → `{ "fila": "...", "removidas": 19 }`.

### `DELETE /v1/filas/{nome}` → `Resultado<Remocao>`

`queue.delete` (só `lab.*` e `teste.*`; o preparar recria as do lab).

---

## Consumidores simulados — `/v1/consumidores` (módulos 2, 4, 5, 6, 7, 8, 9, 10)

Consumidores que rodam **no backend**, em threads próprias, cada um com seu canal. Pertencem a uma **sessão**
(um id gerado por tela no navegador) e param quando a tela fecha o fluxo SSE ou chama `DELETE`.

### `GET /v1/consumidores/eventos?sessao=<id>` → `text/event-stream` de `EventoConsumidor`

```jsonc
{ "tipo": "ENTREGA",   // INICIADO | ENTREGA | ACK | NACK | REJEICAO | RESPOSTA | REPUBLICADA | PARADO | CANCELADO_PELO_BROKER
                       // | BLOQUEADO | DESBLOQUEADO | CARGA | ERRO
  "consumidor": "consumidor-A", "fila": "lab.tarefas.emails", "hora": "2026-12-13T15:04:05.120Z",
  "mensagem": { /* Mensagem, nas entregas */ }, "detalhe": "processada em 800 ms",
  "chamada": { /* Chamada com metodo EVENTO (entrega) ou basic.ack/nack/reject */ } }
```

### `POST /v1/consumidores` → `Resultado<Consumidor>`

`basic.qos` + `basic.consume` (ou `subscribe` do protocolo stream no modo `STREAM`).

```jsonc
// request
{ "sessao": "c1f0...", "nome": "consumidor-A", "fila": "lab.tarefas.emails", "prefetch": 10, "atrasoMs": 1000,
  "modo": "ACK",       // ACK | NACK_REQUEUE | REJECT | REJECT_REQUEUE | AUTO_ACK | RETENTAR | FRETE | STREAM
  "prioridade": null,  // x-priority do consumidor
  "offset": null,      // modo STREAM: first | last | next | offset:<n> | timestamp:<ISO>
  "maxTentativas": 3 } // modo RETENTAR: voltas pela fila de espera antes da DLQ
// dados
{ "nome": "consumidor-A", "fila": "lab.tarefas.emails", "modo": "ACK", "prefetch": 10, "atrasoMs": 1000, "prioridade": null,
  "tag": "consumidor-A-c1f0", "recebidas": 0, "confirmadas": 0, "rejeitadas": 0, "pendentes": 0 }
```

Modos: `ACK` (processa e confirma), `NACK_REQUEUE` (`basic.nack requeue=true`), `REJECT` (`basic.reject requeue=false`:
vai para a DLX, se houver), `REJECT_REQUEUE` (`basic.reject requeue=true`: conta para o `delivery-limit` da quorum queue),
`AUTO_ACK` (sem ack: o broker considera entregue ao enviar), `RETENTAR` (falha sempre: republica na fila de espera até
`maxTentativas` voltas e então rejeita para a DLQ), `FRETE` (servidor RPC: responde em `reply_to` com o
`correlation_id`) e `STREAM` (consumidor do protocolo stream a partir de `offset`).

### `GET /v1/consumidores?sessao=<id>` → `Resultado<Consumidor[]>`

### `DELETE /v1/consumidores/{nome}?sessao=<id>&abrupto=false` → `Resultado<Remocao>`

`basic.cancel` (ou, com `abrupto=true`, fecha o canal sem processar o que o cliente já recebeu: simula uma queda).

### `DELETE /v1/consumidores?sessao=<id>` → `Resultado<Remocao[]>`

Para todos os consumidores e o gerador de carga da sessão.

---

## Exchanges e roteamento — `/v1/roteamento` (módulo 3)

### `GET /v1/roteamento/topologia` → `Resultado<Topologia>`

`GET /api/exchanges/lab` e `GET /api/bindings/lab`.

```jsonc
{ "exchanges": [ { "nome": "lab.pedidos", "tipo": "topic", "argumentos": { "alternate-exchange": "lab.alternativo" },
                   "bindings": [ { "destino": "lab.pedidos.sp", "tipoDestino": "queue", "routingKey": "*.*.sp", "argumentos": {}, "propertiesKey": "%2A.%2A.sp" } ] } ],
  "filas": [ { "nome": "lab.pedidos.sp", "mensagens": 3 } ] }
```

### `POST /v1/roteamento/publicar` → `Resultado<Roteamento>`

`confirm.select` + `basic.publish` (com `mandatory`), `basic.return` quando não roteada. As filas candidatas (ligadas à
exchange e à alternate exchange) são contadas antes e depois com `queue.declare` passivo.

```jsonc
// request
{ "exchange": "lab.pedidos", "routingKey": "pedido.criado.sp", "corpo": "{\"pedido\":1001}", "mandatory": true,
  "cabecalhos": {} }   // usados pela exchange headers (lab.cabecalhos)
// dados
{ "exchange": "lab.pedidos", "routingKey": "pedido.criado.sp", "confirmada": true,
  "devolvida": null,   // { "codigo": 312, "texto": "NO_ROUTE" } quando mandatory e sem rota
  "entregas": [ { "fila": "lab.pedidos.sp", "antes": 0, "depois": 1, "recebeu": true },
                { "fila": "lab.auditoria", "antes": 4, "depois": 5, "recebeu": true } ],
  "viaAlternateExchange": false }
```

### `POST /v1/roteamento/bindings` → `Resultado<BindingTopologia>` · `POST /v1/roteamento/bindings/remover` → `Resultado<Remocao>`

`queue.bind` / `queue.unbind`. `{ "exchange": "lab.pedidos", "fila": "lab.pedidos.rj", "routingKey": "pedido.*.rj", "argumentos": {} }`.
A resposta do bind é o binding como aparece na topologia (`destino`, `tipoDestino`, `routingKey`, `argumentos`, `propertiesKey`).

### `POST /v1/roteamento/exchanges` → `Resultado<ExchangeTopologia>` · `DELETE /v1/roteamento/exchanges/{nome}` → `Resultado<Remocao>`

`exchange.declare` / `exchange.delete`. `{ "nome": "teste.ex", "tipo": "topic", "alternateExchange": null }`.
A resposta é a exchange como aparece na topologia (com `bindings: []`).

---

## Confirmações e durabilidade — `/v1/confiabilidade` (módulo 4)

### `GET /v1/confiabilidade/matriz` → `Resultado<Matriz>`

As 4 filas `lab.demo.{duravel,transiente}-{persistente,transiente}` contadas com `queue.declare` passivo (404 = a fila
não existe mais), o nó de cada uma e o uptime do nó 1 (`GET /api/nodes/rabbit@rabbitmq-1`).

```jsonc
{ "celulas": [ { "fila": "lab.demo.duravel-persistente", "filaDuravel": true, "mensagemPersistente": true,
                 "existe": true, "mensagens": 5, "no": "rabbit@rabbitmq-1" } ],
  "uptimeNo1Segundos": 42 }
```

### `POST /v1/confiabilidade/publicar` → `Resultado<PublicacaoMatriz>`

Recria (pela API do nó 1) as filas que sumiram, depois `confirm.select` e `quantidade` × `basic.publish` com
`delivery_mode` 1 ou 2 em cada fila, esperando os acks do broker (`ConfirmListener`).

```jsonc
// request
{ "quantidade": 5, "confirmacoes": true }
// dados
{ "recriadas": ["lab.demo.transiente-persistente"], "publicacoes": [ { /* Publicacao */ } ] }
```

### `POST /v1/confiabilidade/interromper` → `Resultado<Interrupcao>`

Consome de `lab.demo.duravel-persistente` com auto-ack ou ack manual (prefetch 10), processa `processar` mensagens e
fecha o canal de repente (simula a queda do consumidor).

```jsonc
// request
{ "modo": "AUTO_ACK", "processar": 2 }   // AUTO_ACK | ACK_MANUAL
// dados
{ "modo": "AUTO_ACK", "antes": 5, "entregues": 5, "processadas": 2, "perdidas": 3, "devolvidas": 0, "depois": 0 }
```

---

## TTL, DLX e retentativas — `/v1/dlx` (módulo 5)

### `GET /v1/dlx/estado` → `Resultado<EstadoDlx>`

```jsonc
{ "filas": [ { "nome": "lab.pagamentos", "papel": "Principal (quorum, DLX por argumento, delivery-limit 5)", "tipo": "quorum",
               "argumentos": { "x-dead-letter-exchange": "lab.dlx", "x-dead-letter-routing-key": "dlq", "x-delivery-limit": 5 },
               "politica": null, "prontas": 0, "naoConfirmadas": 0, "deliveryLimit": 5 } ] }
```

### `POST /v1/dlx/publicar` → `Resultado<Publicacao>`

`basic.publish` (default exchange) com `expiration` opcional. `{ "fila": "lab.pagamentos", "quantidade": 1, "expiracaoMs": 5000, "corpo": "..." }`.

### `GET /v1/dlx/mensagens?fila=lab.dlq.pagamentos&quantidade=10` → `Resultado<Mensagem[]>`

Espia sem consumir: `POST /api/queues/lab/<fila>/get` com `ackmode: ack_requeue_true` (o `rabbitmqadmin get messages
--ack-mode ack_requeue_true`). Cada mensagem traz `mortes` (o `x-death` interpretado).

---

## Quorum queues e cluster — `/v1/quorum` (módulo 6)

### `GET /v1/quorum/estado` → `Resultado<EstadoQuorum>`

`GET /api/queues/lab/lab.pedidos.quorum` e `GET /api/nodes`. CLI: `rabbitmq-queues quorum_status`.

```jsonc
{ "fila": "lab.pedidos.quorum", "lider": "rabbit@rabbitmq-2", "mensagens": 100, "temQuorum": true, "estado": "running",
  "membros": [ { "no": "rabbit@rabbitmq-1", "online": true, "lider": false } ],
  "nos": [ { "nome": "rabbit@rabbitmq-1", "emExecucao": true } ] }
```

### `POST /v1/quorum/publicar` → `Resultado<Publicacao>`

`confirm.select` + `quantidade` × `basic.publish` persistente, esperando confirmações por até 5 s. Sem quórum, a
confirmação não chega: **503** com as chamadas até ali.

### `POST /v1/quorum/consumir` → `Resultado<Consumo>`

`basic.get` + `basic.ack` até `quantidade`. → `{ "obtidas": 10, "restantes": 90, "corpos": ["pedido-001", "..."] }`.

---

## Streams — `/v1/streams` (módulo 7)

### `GET /v1/streams/estado` → `Resultado<EstadoStreams>`

```jsonc
{ "stream": { "nome": "lab.eventos", "mensagens": 55, "lider": "rabbit@rabbitmq-1", "membros": ["..."],
              "argumentos": { "x-queue-type": "stream", "x-max-age": "7D", "x-max-length-bytes": 100000000 } },
  "particoes": [ { "nome": "lab.eventos-particionados-0", "mensagens": 4 } ] }
```

### `POST /v1/streams/publicar` → `Resultado<PublicacaoStream>`

Producer do protocolo stream (`publish` com confirmação). Com `superStream=true`, o producer do super stream roteia
pelo hash do id do pedido.

```jsonc
// request
{ "quantidade": 50, "superStream": false }
// dados
{ "destino": "lab.eventos", "publicadas": 50, "confirmadas": 50, "particoes": {} }   // super stream: { "lab.eventos-particionados-0": 17, ... }
```

### `POST /v1/streams/ler` → `Resultado<LeituraStream>`

Lê até `maximo` mensagens (ou até 1,5 s sem novas) e fecha o consumidor. Ler **não apaga**.

```jsonc
// request
{ "offset": "FIRST",      // FIRST | LAST | NEXT | OFFSET | TIMESTAMP | ARMAZENADO (só STREAM)
  "valor": null,          // offset: número; timestamp: ISO-8601
  "maximo": 50, "protocolo": "STREAM",   // STREAM | AMQP (basic.consume com x-stream-offset)
  "consumidor": "relatorios", "armazenar": true,    // nome do consumidor: query_offset/store_offset
  "superStream": false }   // true: lê as 3 partições de lab.eventos-particionados (campo "particao" preenchido)
// dados
{ "mensagens": [ { "offset": 0, "hora": "2026-12-13T15:04:05Z", "corpo": "evento-001 pedido 1001 criado", "particao": null } ],
  "offsetArmazenado": 49, "offsetInicial": 0, "offsetFinal": 49 }
```

---

## Request/Reply — `/v1/rpc` (módulo 8)

### `POST /v1/rpc/consultar` → `Resultado<ConsultasFrete>`

`FILA_PROPRIA`: `queue.declare` (nome gerado pelo broker, exclusiva) + `basic.consume` + `basic.publish` com `reply_to`
e `correlation_id`. `DIRECT_REPLY_TO`: `basic.consume` em `amq.rabbitmq.reply-to` (no-ack, mesmo canal) + `basic.publish`.
O servidor de frete é um consumidor simulado no modo `FRETE` em `lab.frete.consultas`.

```jsonc
// request
{ "cep": "78000-000", "pesoKg": 2.5, "modo": "DIRECT_REPLY_TO", "quantidade": 5, "timeoutMs": 3000 }
// dados
{ "modo": "DIRECT_REPLY_TO", "consultas": [ { "correlationId": "frete-1a2b", "replyTo": "amq.rabbitmq.reply-to.g1h2...",
  "cep": "78000-000", "valor": 23.9, "prazoDias": 3, "duracaoMs": 12.4, "timeout": false } ] }
```

---

## Prioridades e controle de fluxo — `/v1/fluxo` (módulo 9)

### `POST /v1/fluxo/prioridade/publicar` → `Resultado<Publicacao>`

`{ "fila": "lab.pedidos.prioridade", "normais": 20, "vip": 3 }` (VIP com `priority` 9).

### `POST /v1/fluxo/prioridade/consumir` → `Resultado<Consumo>`

`basic.get` + `basic.ack` até esvaziar (máximo 50): a ordem dos corpos mostra a prioridade.

### `GET /v1/fluxo/alarmes` → `Resultado<Alarmes>`

```jsonc
{ "nos": [ { "nome": "rabbit@rabbitmq-1", "memoriaUsadaBytes": 1, "memoriaLimiteBytes": 2, "alarmeMemoria": true, "alarmeDisco": false } ],
  "conexaoBloqueada": true, "motivo": "low on memory", "desde": "2026-12-13T15:04:05Z" }
```

### `POST /v1/fluxo/publicar-teste` → `Resultado<Publicacao>`

Um `basic.publish` com confirmação (timeout 3 s) numa conexão própria. Com o alarme ligado: **503** explicando o
`connection.blocked`.

---

## Observabilidade — `/v1/observabilidade` (módulo 10)

### `GET /v1/observabilidade/painel` → `Resultado<Painel>`

`GET /api/overview` e `GET /api/queues/lab`.

```jsonc
{ "taxas": { "publicacao": 20.0, "entrega": 2.0, "ack": 2.0, "redelivery": 0.0 },
  "totais": { "mensagens": 120, "prontas": 100, "naoConfirmadas": 20 },
  "filas": [ { "nome": "lab.tarefas.emails", "prontas": 100, "naoConfirmadas": 20, "consumidores": 1,
               "utilizacao": 0.12, "taxaPublicacao": 20.0, "taxaEntrega": 2.0 } ] }
```

### `GET /v1/observabilidade/prometheus?caminho=/metrics/per-object&filtro=lab.tarefas.emails` → `Resultado<Metricas>`

Leitura crua do endpoint interno `http://rabbitmq-1:15692`, com as linhas que contêm `filtro` e a comparação com a API.

```jsonc
{ "caminho": "/metrics/per-object", "totalLinhas": 2310, "linhasFiltradas": 22,
  "linhas": [ "rabbitmq_queue_messages_ready{vhost=\"lab\",queue=\"lab.tarefas.emails\"} 100" ],
  "comparacao": [ { "metrica": "rabbitmq_queue_messages_ready", "prometheus": 100, "api": 100, "campoApi": "messages_ready" } ],
  "observacao": "A API atualiza a cada 5 s (collect_statistics_interval) e o Prometheus a cada leitura: diferenças pequenas são normais." }
```

### `POST /v1/observabilidade/carga` → `Resultado<Carga>`

Liga/desliga o gerador de carga da sessão (para junto com a sessão). `{ "sessao": "...", "ligado": true, "porSegundo": 20, "fila": "lab.tarefas.emails" }`.

---

## Console — `/v1/console` (módulo 11)

### `POST /v1/console/http` → `Resultado<ConsoleResposta>`

Qualquer chamada à API de gerenciamento sob `/api/`. Erros do RabbitMQ voltam como resposta (não como erro).

```jsonc
// request
{ "metodo": "GET", "caminho": "/api/queues/lab", "corpo": null }
// dados
{ "status": 200, "resposta": "[{\"name\":\"lab.auditoria\", ...}]", "tipoConteudo": "application/json" }
```

### `POST /v1/console/amqp` → `Resultado<ConsoleResposta>`

`{ "operacao": "PUBLICAR", "usuario": "lab_app", "exchange": "lab.pedidos", "routingKey": "pedido.criado.sp", "fila": null, "corpo": "..." }`
ou `{ "operacao": "OBTER", "usuario": "lab_leitor", "fila": "lab.auditoria" }`. O `status` é o reply code do AMQP
(403 `ACCESS_REFUSED` para o `lab_leitor` publicando).

**Bloqueios** (403 com o motivo e a alternativa): `DELETE /api/vhosts/%2F`; excluir `lab_admin`, `lab_app` ou
`lab_leitor` (`DELETE /api/users/...`, `POST /api/users/bulk-delete`); alterar `lab_admin` (`PUT /api/users/lab_admin`,
permissões e topic permissions de `lab_admin`); `PUT`/`DELETE` em `/api/policies` e `/api/operator-policies` fora do
vhost `lab`; `DELETE /api/nodes/...`; importar definições (`POST /api/definitions`); caminhos fora de `/api/` ou com `..`.
No AMQP: só o vhost `lab`, exchanges `""`/`lab.*`/`teste.*` e filas `lab.*`/`teste.*`.
