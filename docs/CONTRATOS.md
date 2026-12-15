# Contratos de comunicação

## Tópicos (um consumidor cada)

| Tópico | Consumidor | Partições |
|---|---|---|
| `energy.inbox.coordinator` | coordinator | 3 |
| `energy.inbox.central` | central | 1 |
| `energy.inbox.<nodeId>` | apenas esse nó | 1 |

**Chave de partição:** id da origem (preserva a ordem por origem).

## Envelope

```json
{"eventId":"uuid","type":"ENERGY_ALLOCATION_PROPOSED","source":"coordinator","target":"node-casa",
 "sequence":1765630000123,"timestamp":"2026-12-13T12:00:00Z","payload":{}}
```

## Eventos

| Evento | De → Para | Payload |
|---|---|---|
| ENERGY_PRODUCTION_UPDATED / CONSUMPTION / STORAGE | nó ou central → coordinator | `NodeSnapshot` ou `CentralSnapshot` |
| NODE_HEARTBEAT (2 s) | nó ou central → coordinator | idem |
| ENERGY_SURPLUS_DETECTED / DEFICIT_DETECTED | nó → coordinator | `EnergyAmount` |
| ENERGY_OFFER_CREATED / REQUEST_CREATED | nó → coordinator | `EnergyAmount` |
| ENERGY_REQUEST_CREATED | coordinator → central | `EnergyAmount` |
| ENERGY_ALLOCATION_PROPOSED | coordinator → nó | `NodeAllocation` |
| ENERGY_ALLOCATION_PROPOSED | coordinator → central | `CentralOrder` |
| ENERGY_ALLOCATION_CONFIRMED | nó ou central → coordinator | `Confirmation` |
| ENERGY_NODE_UNAVAILABLE | coordinator → cada participante disponível | `NodeUnavailable` |

Os payloads estão em `common/.../Messages.java`. SURPLUS, DEFICIT, OFFER e REQUEST ficam registados;
o cálculo usa o snapshot, que é a fonte de verdade.

## Regras de processamento

| Problema | Tratamento |
|---|---|
| Duplicado | `eventId` em `processed_events` (expira em 1 h) |
| Fora de ordem | snapshot com `sequence` menor ou igual é ignorado |
| Alocação repetida | `cycle <= lastCycle` não altera baterias |
| Atrasado | nó/central ignoram > 15 s; coordinator ignora > 30 s |
| Indisponibilidade | 8 s sem heartbeat |
| Entrega | pelo menos uma vez, com processamento idempotente |

## REST (usado pela interface)

| Serviço | Endpoint |
|---|---|
| nó | `GET /api/node`, `POST /api/devices`, `PUT /api/devices/{id}`, `PATCH /api/devices/{id}/status`, `DELETE /api/devices/{id}` |
| central | `GET /api/central`, `PUT /api/central` |
| coordinator | `GET /api/network`, `DELETE /api/network/participants/{id}` |
