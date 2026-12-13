# RabbitMQ Lab

Laboratório didático para aprender **mensageria** na prática com o **[RabbitMQ](https://www.rabbitmq.com/)**:
a loja virtual publica pedidos, pagamentos, tarefas e consultas de frete num cluster de **três nós**, e cada tela
exercita um recurso e **mostra o que aconteceu no protocolo**: cada método AMQP (`queue.declare`,
`basic.publish`, `basic.return`, `basic.ack` do publisher confirm…), cada comando do protocolo stream e cada
chamada à API de gerenciamento, com a **linha de comando equivalente** (`rabbitmqadmin` v2, `rabbitmqctl`,
`rabbitmq-queues`, `curl`), o usuário usado e quanto tempo levou.

| Camada | Tecnologia |
|---|---|
| Broker | RabbitMQ 4.4.1 (`rabbitmq:4.4.1-management-alpine`, Erlang 29.2), cluster de 3 nós, metadados no Khepri (Raft) |
| CLI | `rabbitmqadmin` v2 2.35.0 (binário oficial, container `rabbitmq-cli`) + `rabbitmqctl`/`rabbitmq-queues`/`rabbitmq-streams` dos nós |
| Backend | Java 25 + Quarkus 4.0.2 + `amqp-client` 5.38.0 + `stream-client` 1.13.2; API de gerenciamento com o `HttpClient` do JDK |
| Frontend | Angular 22 (standalone, signals, zoneless) servido por nginx, eventos dos consumidores por SSE |
| Infra | Docker Compose |

## O que é o RabbitMQ?

O RabbitMQ é o **broker de mensagens** clássico do mercado: as aplicações publicam mensagens em *exchanges*,
que as roteiam para *filas* segundo regras (*bindings*), e os consumidores recebem as mensagens das filas e
confirmam o processamento (*ack*). É o modelo "broker esperto, consumidor simples": quem decide para onde vai
cada mensagem é o servidor. Escrito em Erlang, com licença **MPL 2.0**, nasceu em 2007 (Rabbit Technologies,
depois SpringSource/VMware) e hoje é mantido pela equipe RabbitMQ da Broadcom (VMware Tanzu), com a
comunidade no GitHub (`rabbitmq/rabbitmq-server`). A linha 4.x removeu o espelhamento de filas clássicas
(a replicação agora é feita por *quorum queues* e *streams*), tornou o **Khepri** (Raft) o armazenamento de
metadados padrão e consolidou o AMQP 1.0 como protocolo central, sem abandonar o AMQP 0-9-1 usado aqui.

Ideias centrais que o laboratório explora:

- **Exchange → binding → fila** → o produtor nunca publica direto numa fila; direct, fanout, topic e headers
  definem o roteamento (e a *default exchange* explica por que "publicar na fila" parece funcionar).
- **Ack é o contrato** → a mensagem só sai da fila quando o consumidor confirma; sem ack, ela volta. O
  *prefetch* controla quantas mensagens cada consumidor segura.
- **Confiabilidade é uma combinação** → fila durável + mensagem persistente + publisher confirms + ack manual.
  Tirar qualquer peça abre uma janela de perda, e a matriz mostra qual.
- **Mensagens problemáticas têm destino** → TTL, limite de tamanho e *dead letter exchange* transformam
  falhas em filas observáveis, com o histórico no cabeçalho `x-death`.
- **Replicação por consenso** → quorum queues usam Raft (o mesmo algoritmo do armazenamento do OpenBao).
- **Streams** → um log persistente dentro do RabbitMQ, lido por offset sem apagar (prévia do Kafka).

## Estrutura

```
rabbitmq-lab/
├── backend/                   # Quarkus 4 (Java 25) + amqp-client + stream-client
├── frontend/                  # Angular 22
├── e2e/                       # Playwright: critérios de aceite e acessibilidade no navegador
├── rabbitmq/
│   ├── rabbitmq.conf          # cluster classic_config, usuário inicial, portas, alarmes (comentado linha a linha)
│   ├── enabled_plugins        # management, prometheus, stream, stream_management
│   ├── erlang.cookie          # o mesmo cookie nos três nós (copiado com permissão 400 no entrypoint)
│   └── cli/                   # Dockerfile do rabbitmqadmin v2 (versão e sha256 fixos) + rabbitmqadmin.conf
├── docs/API.md                # contrato da API REST do backend
└── docker-compose.yml
```

## Como rodar

Pré-requisito: Docker com Compose e ~2,5 GB de memória livre (três nós de 768 MB). Não é preciso ter Java,
Maven, Node nem as CLIs do RabbitMQ instalados: o build acontece dentro dos containers.

```bash
docker compose up -d --build
```

| Serviço | Endereço | Porta padrão evitada |
|---|---|---|
| Frontend (interface de estudo) | http://localhost:25000 | 80 / 4200 |
| Backend (API didática + Swagger) | http://localhost:28880/q/swagger-ui | 8080 |
| Interface de gerenciamento do RabbitMQ (nó 1) | http://localhost:21672 (`lab_admin` / `lab_admin_senha`) | 15672 |
| AMQP 0-9-1 (nó 1) | `amqp://localhost:35672/lab` | 5672 |
| Protocolo stream (nó 1) | `rabbitmq-stream://localhost:25552/lab` | 5552 |

Todas as portas são publicadas só em `127.0.0.1`. Os nós 2 e 3 e as métricas Prometheus (15692) ficam só na
rede interna do compose.

### O que acontece na primeira subida

1. Os três nós sobem ao mesmo tempo com `hostname` fixo (`rabbit@rabbitmq-1..3`) e o mesmo cookie Erlang;
   com `classic_config`, o primeiro que fica pronto forma o cluster e os outros entram. O healthcheck é
   `rabbitmq-diagnostics -q ping` (no nó 1, também `check_port_connectivity`).
2. O backend espera os três `healthy` e prepara o lab de forma **idempotente** (52 passos): vhost `lab`,
   usuários `lab_app` e `lab_leitor` com permissões por regex, a policy `lab-dlx`, 6 exchanges, 25 filas
   (clássicas, quorum e o stream `lab.eventos`), 15 bindings e o super stream `lab.eventos-particionados`.
   A tela inicial tem **Preparar dados** (de novo, tudo volta como "já existia") e **Recriar do zero**.

### CLI no container

O mesmo comando que aparece no terminal do lab roda nos containers:

```bash
# rabbitmqadmin v2 (API HTTP): já configurado para rabbitmq-1:15672, vhost lab, lab_admin
docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list queues
docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin publish message --exchange lab.pedidos \
  --routing-key pedido.criado.sp --payload '{"pedido":1}'
docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin --node no2 list nodes   # pela API do nó 2

# CLIs do próprio nó (falam Erlang com o cluster, autenticadas pelo cookie)
docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmqctl cluster_status
docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-queues quorum_status lab.pedidos.quorum --vhost lab
docker exec -it rabbitmq-lab-rabbitmq-1 rabbitmq-streams stream_status lab.eventos --vhost lab
```

O `curl` do terminal usa `-u lab_admin` **sem a senha** (para não deixá-la no histórico): ele pergunta a
senha (`lab_admin_senha`). As métricas Prometheus só existem na rede interna:
`docker exec -it rabbitmq-lab-rabbitmq-1 wget -qO- 'http://localhost:15692/metrics'`.

### Parar

```bash
docker compose down        # para e remove os containers; os dados ficam nos volumes rabbitmq-N-dados
docker compose down -v     # remove também os dados: a próxima subida forma o cluster e recria o lab do zero
```

## Roteiro de estudo

| # | Módulo | Recurso | Cenário | Operações principais |
|---|---|---|---|---|
| 1 | Início e visão geral | cluster, vhost `lab` | Estado dos três nós e do que o lab declarou | `/api/overview`, `/api/nodes`, `/api/feature-flags` (`khepri_db`), `rabbitmqctl cluster_status` |
| 2 | Filas e consumo | `lab.tarefas.emails` | Fila de tarefas com consumidores lento e rápido | `queue.declare` (durable, exclusive, auto-delete), default exchange, `basic.get` × `basic.consume`, `basic.qos`, `ack`/`nack`/`reject` |
| 3 | Exchanges e roteamento | `lab.pedidos` (topic) e cia. | Pedidos e pagamentos roteados por UF, tipo e para auditoria | `exchange.declare`, `queue.bind` com `*` e `#`, `mandatory` + `basic.return`, `alternate-exchange`, headers `x-match` |
| 4 | Confirmações e durabilidade | `lab.demo.*` | Matriz durável/transiente × persistente/transiente no nó 1 | `confirm.select`, `delivery_mode` 1/2, ack manual × automático, `docker compose restart rabbitmq-1` |
| 5 | TTL, DLX e retentativas | `lab.pagamentos`, `lab.dlx` | Pagamentos com falha temporária e mensagem venenosa | `expiration`, `x-message-ttl`, `x-max-length` + `x-overflow`, DLX por argumento e por policy, `x-death`, `x-delivery-limit` |
| 6 | Quorum queues e cluster | `lab.pedidos.quorum` | Fila replicada nos três nós; derrubar o líder | `x-queue-type=quorum`, `leader`/`members`/`online`, `rabbitmq-queues quorum_status` |
| 7 | Streams | `lab.eventos`, super stream | Histórico de eventos relido por consumidores diferentes | `x-stream-offset` (AMQP), protocolo stream: `first`/`last`/`next`/`offset`/`timestamp`, `store_offset`/`query_offset`, partições |
| 8 | Request/Reply | `lab.frete.consultas` | Consulta síncrona de frete por mensageria | `reply_to` + `correlation_id`, fila exclusiva × Direct Reply-To, timeout |
| 9 | Prioridades e controle de fluxo | `lab.pedidos.prioridade*`, `lab.pedidos.sac` | VIP furando a fila; alarme de memória | `x-max-priority`, prioridade em quorum, `x-priority`, single active consumer, `connection.blocked` |
| 10 | Observabilidade | `/api/queues/lab`, `:15692` | Painel de saúde durante uma carga | `message_stats`, `messages_ready`/`unacknowledged`, `consumer_utilisation`, `/metrics` e `/metrics/per-object` |
| 11 | Console | tudo | Qualquer chamada à API de gerenciamento e publicar/obter | verbo + caminho livres sob `/api/`, `basic.publish`/`basic.get` como `lab_app` ou `lab_leitor`, lista de bloqueio |

Objetos criados pelo lab:

| Objeto | Para quê |
|---|---|
| vhost `lab`; usuários `lab_app` (configure/write/read em `lab.*`) e `lab_leitor` (só read) | Isolamento e `ACCESS_REFUSED` no console |
| Exchanges `lab.pedidos` (topic, AE `lab.alternativo`), `lab.notificacoes` (fanout), `lab.direto` (direct), `lab.cabecalhos` (headers), `lab.alternativo` (fanout), `lab.dlx` (direct) | Roteamento, alternate exchange e dead letter |
| Filas `lab.tarefas.emails`, `lab.pedidos.sp`, `lab.pedidos.rj`, `lab.pedidos.cancelados`, `lab.auditoria`, `lab.nao-roteadas` | Consumo e roteamento |
| Filas `lab.tarefas.relatorios` (max 3, drop-head), `lab.tarefas.notas` (max 3, reject-publish), `lab.dlq.tarefas` | Limite de tamanho e DLX por policy |
| Filas `lab.demo.{duravel,transiente}-{persistente,transiente}` (clássicas, no nó 1) | Matriz de durabilidade |
| Filas `lab.pagamentos` (quorum, delivery-limit 5), `lab.pagamentos.espera` (TTL 5 s), `lab.dlq.pagamentos` | TTL, retentativa e DLQ |
| Quorum queue `lab.pedidos.quorum` | Replicação e eleição |
| Stream `lab.eventos` (7 dias / 100 MB) e super stream `lab.eventos-particionados` (3 partições) | Replay por offset e particionamento |
| Fila `lab.frete.consultas` | Request/reply |
| Filas `lab.pedidos.prioridade` (x-max-priority 10), `lab.pedidos.prioridade-quorum`, `lab.pedidos.sac` (single active consumer) | Prioridades e concorrência |
| Policy `lab-dlx` (`^lab\.tarefas\.` → `lab.dlx`, rk `dlq.tarefas`) | DLX aplicada por policy, e não por argumento |

Os testes criam filas com prefixo `teste.` e as removem no fim.

### Sugestões para observar

- No terminal, o `basic.ack` que chega do broker depois de cada `basic.publish` (publisher confirm) e, com
  `mandatory`, o `basic.return 312 NO_ROUTE` chegando **antes** dele.
- Um `nack` com requeue: a próxima entrega da mesma mensagem vem com `redelivered: true`.
- O `x-death` de uma mensagem que foi para a fila de espera e voltou: `rejected ×2 em lab.pagamentos;
  expired ×2 em lab.pagamentos.espera`.
- A matriz de durabilidade depois de `docker compose restart rabbitmq-1`: só a célula durável + persistente
  mantém as mensagens; as filas transientes nem existem mais.
- Com `rabbitmqctl set_vm_memory_high_watermark 0.0001`, o evento `connection.blocked` no terminal e o 503
  explicando que o broker parou **todos** os publicadores (restaure com `0.6`).
- Na interface de gerenciamento (http://localhost:21672), as mesmas filas e conexões: ela é cliente da mesma
  API que o console do lab usa.

### Exercícios propostos

1. **Shovel entre vhosts**: crie o vhost `lab-copia` e um shovel dinâmico movendo `lab.auditoria` para lá
   (`rabbitmq-plugins enable rabbitmq_shovel rabbitmq_shovel_management` nos três nós).
2. **Federation (leitura e desenho)**: explique quando usar federation × shovel × cluster e desenhe a topologia.
3. **AMQP 1.0**: publique e consuma em `lab.tarefas.emails` com o cliente AMQP 1.0 do RabbitMQ (endereços
   `/queues/lab.tarefas.emails`).
4. **MQTT**: habilite `rabbitmq_mqtt`, publique de um cliente MQTT e veja a mensagem chegar na exchange topic
   `amq.topic`.
5. **Operator policies**: imponha `max-length` em todas as filas do vhost `lab` e veja a policy do usuário perder.
6. **TLS**: gere certificados (pode usar a PKI do openbao-lab) e ligue AMQPS na porta 5671.

## Desenvolvimento local (sem Docker para as aplicações)

Suba só o cluster e rode backend e frontend na máquina:

```bash
docker compose up -d rabbitmq-1 rabbitmq-2 rabbitmq-3 rabbitmq-cli
```

**Backend** (JDK 25):

```bash
cd backend
./mvnw quarkus:dev        # http://localhost:28880 — AMQP em localhost:35672, gerenciamento em 21672, stream em 25552
```

> Em `quarkus:dev` o backend só alcança o nó 1. O cliente stream conecta sempre em `localhost:25552`
> (`rabbitmq.stream-endereco-fixo=true`), e o **producer precisa do líder** do stream: se o líder de
> `lab.eventos` estiver no nó 2 ou 3 (por exemplo, depois de reiniciar o nó 1), a publicação devolve 503 com
> a explicação. As **métricas Prometheus** (15692) também não são alcançáveis. Para essas telas, use o backend
> do compose.

**Testes** do backend (`@QuarkusTest`, sem mocks, contra o cluster real; filas com prefixo `teste.`).
Inteiramente em container, na **rede do compose** (perfil `compose`, os três nós pelo nome), sem Maven local:

```bash
docker compose up -d --build
docker run --rm --network rabbitmq-lab_default -v "$PWD/backend:/src:ro" \
  maven:3.9-eclipse-temurin-25 \
  sh -c 'cp -r /src /work && cd /work && mvn -B test -Dquarkus.test.profile=compose'
```

O teste **destrutivo** (quórum com um nó parado) fica fora da execução padrão (`@Tag("destrutivo")`):

```bash
docker compose stop rabbitmq-3
docker run --rm --network rabbitmq-lab_default -v "$PWD/backend:/src:ro" maven:3.9-eclipse-temurin-25 \
  sh -c 'cp -r /src /work && cd /work && mvn -B test -Dquarkus.test.profile=compose -Dgrupos.excluidos=nenhum \
         -Dtest=QuorumNoParadoTest -Dlab.no-parado=rabbit@rabbitmq-3'
docker compose start rabbitmq-3
```

**Frontend** (Node 22.22+ ou 24.15+):

```bash
cd frontend
npm install
npm start                 # http://localhost:25001 — /v1 é encaminhado para localhost:28880
npm test                  # Vitest: lógica das telas, terminal e axe em todas as rotas
npm run format:check      # Prettier
```

### Testes do frontend

As respostas usadas nos testes (`src/app/testes/respostas-api.ts`) foram **gravadas do backend real**
com o lab no ar e são tipadas com `core/api/modelos.ts`: se um DTO mudar, o arquivo deixa de compilar.
O teste de acessibilidade abre cada rota com essas respostas e roda o axe-core (WCAG 2.0, 2.1 e 2.2 A/AA).
O jsdom não calcula cores, então o contraste fica para o `e2e/`; a paleta de `src/styles/_tokens.scss`
(papel cor de areia, tinta marrom-terra e uma cor por área) foi conferida por script: todas as cores de tipo
têm contraste ≥ 4,5:1 sobre branco, sobre o fundo, sobre `--superficie-2` e sobre o próprio tom claro (até 18%).

### Testes de ponta a ponta (`e2e/`)

Playwright contra o compose no ar (http://localhost:25000), um teste por critério de aceite e o axe
**com** contraste em todas as telas:

```bash
cd e2e
npm install
npx playwright install chromium
npx playwright test
```

## Configuração do RabbitMQ

**`rabbitmq/rabbitmq.conf`** (o mesmo nos três nós, montado em `conf.d/20-lab.conf`), cada chave comentada:

- `cluster_formation.peer_discovery_backend = classic_config` com os três `rabbit@rabbitmq-N`: o cluster se
  forma sozinho no `up`.
- `default_user = lab_admin` (tag administrator); `default_vhost` continua `/` — o vhost `lab` é criado pelo
  backend, para a criação aparecer no terminal.
- `total_memory_available_override_value = 768MiB` e `vm_memory_high_watermark.relative = 0.6`: o 4.4 lê a
  memória da VM do Docker, não o limite do container, então o limite do compose é repetido aqui.
- `management.rates_mode = basic` e `collect_statistics_interval = 5000`: as estatísticas da API atrasam até 5 s.
- `deprecated_features.permit.transient_nonexcl_queues = true`: filas clássicas não duráveis e não exclusivas
  estão obsoletas desde o 4.0; a matriz de durabilidade precisa delas.
- `stream.advertised_host` fica comentado de propósito (ver armadilhas).

**`docker-compose.yml`**: âncora comum dos nós, `hostname` fixo, cookie copiado de `/config/erlang.cookie`
com dono `rabbitmq` e permissão 400 antes do entrypoint oficial, `mem_limit: 768m`, só o nó 1 publica portas.

**Armadilhas desta versão (4.4.1) que o lab encontrou e documenta:**

- **Cookie Erlang**: montar o arquivo direto em `/var/lib/rabbitmq` falha por permissão (bind mount do macOS);
  `RABBITMQ_ERLANG_COOKIE` está obsoleta. Solução: copiar no entrypoint.
- **Nome do nó** = `rabbit@<hostname>`: sem `hostname:` fixo, cada recriação vira um nó novo. Volume antigo
  de outro cluster: `docker compose down -v`.
- **Stream e endereço anunciado**: o cliente stream conecta no endereço que o líder anuncia (`rabbitmq-N:5552`),
  que só existe na rede do compose. No host, o backend usa um `AddressResolver` fixo em `localhost:25552`,
  e por isso só publica quando o líder está no nó 1. `rabbitmq-streams transfer_leadership` e
  `restart_stream --preferred-leader-node` **não** devolveram a liderança ao nó 1 nos testes; o backend do
  compose não tem esse problema.
- **`delivery-limit`**: no 4.x a quorum queue tem limite padrão (20). Desde o 4.3, `basic.nack` com requeue
  **não** conta para ele; só `basic.reject` com requeue conta. Por isso o consumidor "venenoso" usa
  `REJECT_REQUEUE`: com limite 5, são 6 entregas e o `x-death` traz `delivery_limit ×1`.
- **Prioridade em quorum queue**: desde o 4.3 a quorum queue tem prioridade **estrita** com 32 níveis (0–31),
  sempre ligada e sem argumento (mensagem sem `priority` vale 4); antes eram 2 "baldes" (normal/alta) na
  proporção 2:1. A clássica só tem prioridade com `x-max-priority` (sem `priority`, vale 0).
- **Alarme de memória**: a conexão bloqueada trava também o `channel.close`; o backend fecha canais de
  conexões bloqueadas numa thread virtual e responde 503 explicando o `connection.blocked`.
- **`rabbitmqadmin` v1 × v2**: a v1 (Python, do plugin de management) está obsoleta; a v2 é outro binário,
  com outra sintaxe e o arquivo de configuração TOML com `virtual_host` (não `vhost`). O lab só usa a v2.
- **Default exchange**: publicar com routing key = nome da fila funciona sem binding explícito; a tela de
  filas explica para não parecer mágica.
- **Filas clássicas não são replicadas no 4.x**: as *mirrored queues* foram removidas no 4.0; replicação é
  quorum queue ou stream.

## Observações de segurança

Este laboratório é **apenas para estudo**:

- Senhas fixas (`lab_admin_senha`, `lab_app_senha`, `lab_leitor_senha`) no repositório e o **cookie Erlang
  versionado**. Em produção, o cookie é segredo de cluster e as credenciais vêm de um cofre (o OpenBao tem a
  engine `rabbitmq` para credenciais dinâmicas). O backend mascara `Authorization: Basic` e senhas no
  terminal; a tela de credenciais mostra as senhas de propósito.
- AMQP, stream e gerenciamento sem TLS; as portas só escutam em `127.0.0.1`. O backend não acessa o Docker
  (sem `docker.sock`): parar e reiniciar nós é com você, pelo terminal.
- O backend usa `lab_admin` só para preparar o lab e ler a API, e `lab_app` para publicar e consumir. Em
  produção, cada aplicação tem seu usuário com permissões por regex de recurso (como `lab_app` e `lab_leitor`).
- O console bloqueia o que derrubaria o lab: apagar o vhost `/`, excluir ou alterar `lab_admin`/`lab_app`/
  `lab_leitor` e suas permissões, policies no vhost `/`, operator policies, `POST /api/definitions`,
  remover nós e caminhos fora de `/api/`; no AMQP, só exchanges e filas `lab.*`/`teste.*`.
