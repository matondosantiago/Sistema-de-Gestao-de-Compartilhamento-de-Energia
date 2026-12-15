# Arquitectura

## Componentes

```mermaid
flowchart LR
  UI[Angular + Nginx] -- REST --> C[Coordinator]
  UI -- REST --> N[Consumer Nodes 1..n]
  UI -- REST --> P[Production & Reserve Central]
  N -- eventos --> K[(Apache Kafka)]
  C <--> K
  P <--> K
  K -- inbox próprio --> N
  N --- DB[(MongoDB: uma base por serviço)]
  C --- DB
  P --- DB
```

Entre serviços **só há Kafka**. O REST serve apenas a interface.

## Implantação

```mermaid
flowchart TB
  subgraph Ubuntu 22.04 / rede Docker
    frontend[frontend :4200]
    coordinator[coordinator :8080]
    central[central :8081]
    casa[node-casa]
    escola[node-escola]
    saude[node-saude]
    kafka[kafka :9092]
    mongo[mongo :27017]
  end
```

## Modelo de domínio

```mermaid
classDiagram
  NodeState "1" *-- "*" Device
  Device : type CONSUMER|PRODUCER|STORAGE
  Device : status ACTIVE|INACTIVE|UNAVAILABLE
  NodeState : lastCycle
  NodeSnapshot "1" *-- "*" Load
  NodeSnapshot "1" *-- "*" BatteryState
  Participant --> NodeSnapshot
  Participant --> CentralSnapshot
  Result "1" *-- "*" NodeAllocation
  Result "1" *-- "0..1" CentralOrder
  Result "1" *-- "*" Transfer
```

## Sequência: alteração de um dispositivo e ciclo de alocação

```mermaid
sequenceDiagram
  participant U as Interface
  participant N as Nó
  participant C as Coordinator
  participant P as Central
  U->>N: POST /api/devices
  N->>N: grava no MongoDB e recalcula o balanço
  N->>C: CONSUMPTION_UPDATED, DEFICIT_DETECTED, REQUEST_CREATED
  C->>C: reavalia (previsão)
  Note over C: a cada 5 s
  C->>N: ALLOCATION_PROPOSED
  C->>P: REQUEST_CREATED, ALLOCATION_PROPOSED
  N->>C: ALLOCATION_CONFIRMED, STORAGE_UPDATED
  P->>C: ALLOCATION_CONFIRMED, STORAGE_UPDATED
```

## Sequência: falha e recuperação

```mermaid
sequenceDiagram
  participant N as Nó
  participant C as Coordinator
  participant O as Outros participantes
  N->>C: NODE_HEARTBEAT (2 s)
  Note over N: o processo pára
  C->>C: 8 s sem sinal: indisponível, excluído da alocação
  C->>O: NODE_UNAVAILABLE
  Note over N: reinicia e lê o estado do MongoDB
  N->>C: NODE_HEARTBEAT
  C->>C: recuperado, reavalia
```

## Regras de negócio (`Allocator`)

Cada ciclo de 5 s reais representa 15 min simulados (`kWh = kW × 0,25 h`).

1. Cada nó usa a sua produção e depois a bateria **acima da reserva mínima**, respeitando o limite de descarga.
2. Com excedente, repõe primeiro a própria reserva; o resto é oferta.
3. Os défices são servidos globalmente por prioridade (1 primeiro): excedentes de outros nós, depois produção central, depois reserva central, até ao limite de fornecimento.
4. Sobras carregam as baterias do próprio nó (limite de carga) e depois a central. O que não couber perde-se.
5. O que ficar por servir é registado como energia não satisfeita, por dispositivo.

Consumo efectivo = `potência × factor de utilização`, só se o dispositivo estiver activo e dentro do horário.

## Decisões

| Decisão | Razão |
|---|---|
| Um tópico de entrada por destinatário | cada mensagem chega a um único componente |
| Estado completo (snapshot) nos eventos de actualização | um evento perdido é corrigido pelo seguinte |
| Um documento MongoDB por nó | bateria e `lastCycle` mudam atomicamente |
| `synchronized` no nó e na central, `ConcurrentHashMap` no coordenador | simples e sem actualizações perdidas |
| Coordenador calcula, cada dono aplica | só o dono altera o seu estado |
| Previsão separada do ciclo | alterar um dispositivo reavalia logo sem gastar bateria |

## Limitações assumidas

- Um só coordenador e um só broker (pontos únicos de falha). Se o coordenador reiniciar, recupera os participantes do MongoDB.
- Consistência eventual: a alocação usa o último estado recebido; o dono limita os valores ao aplicar.
- Uma proposta perdida não é reenviada: o ciclo seguinte recalcula.
- Sem autenticação; a transferência de energia é lógica.
