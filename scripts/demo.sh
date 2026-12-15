#!/usr/bin/env bash
# Executa as 10 demonstrações obrigatórias. Requer: curl, jq e o sistema a correr.
set -euo pipefail
cd "$(dirname "$0")/.."
B=http://localhost:4200/api
FALHAS=0
net()   { curl -fsS "$B/coordinator/network"; }
casa()  { curl -fsS "$B/node/node-casa/node"; }
post()  { curl -fsS -H 'Content-Type: application/json' -d "$2" "$B/node/$1/devices"; }
status(){ curl -fsS -X PATCH -H 'Content-Type: application/json' -d "{\"status\":\"$3\"}" "$B/node/$1/devices/$2/status" >/dev/null; }
del()   { curl -fsS -X DELETE "$B/node/node-casa/devices/$1" >/dev/null; }
central(){ curl -fsS -X PUT -H 'Content-Type: application/json' -d "$1" "$B/central" >/dev/null; }
passo() { echo; echo "== $*"; [[ -n "${PAUSA:-}" ]] && read -rp "(Enter)" || true; }
verifica() { if eval "$2"; then echo "  OK    $1"; else echo "  FALHA $1"; FALHAS=$((FALHAS+1)); fi; }
ciclo() { sleep 7; }

NORMAL='{"productionCapacityKw":10,"productionKw":6,"storageCapacityKwh":50,"storedKwh":30,"minReserveKwh":10,"supplyLimitKw":12}'
restaurar() {
  central "$NORMAL" || true
  status node-casa solar ACTIVE || true
  status node-escola solar ACTIVE || true
  docker compose start node-escola >/dev/null 2>&1 || true
}
trap restaurar EXIT
restaurar; ciclo

passo "1. Rede com nós, coordenador e central"
net | jq -r '.participants[] | "  \(.id) disponível=\(.available)"'
verifica "pelo menos 2 nós e a central" '[[ $(net | jq "[.participants[]|select(.available)]|length") -ge 3 ]]'

passo "2. Adicionar consumo (ar condicionado 1,5 kW)"
antes=$(casa | jq .consumptionKw)
ac=$(post node-casa '{"name":"Ar condicionado","type":"CONSUMER","powerKw":1.5,"priority":4}' | jq -r '.devices[-1].id')
depois=$(casa | jq .consumptionKw); echo "  consumo: $antes -> $depois kW"
verifica "o consumo subiu" 'jq -en "$depois > $antes" >/dev/null'

passo "3. Adicionar produção (gerador 3 kW)"
antes=$(casa | jq .productionKw)
gen=$(post node-casa '{"name":"Gerador","type":"PRODUCER","powerKw":3}' | jq -r '.devices[-1].id')
depois=$(casa | jq .productionKw); echo "  produção: $antes -> $depois kW"
verifica "a oferta subiu" 'jq -en "$depois > $antes" >/dev/null'

passo "4. Adicionar bateria (4 kWh)"
antes=$(casa | jq .capacityKwh)
bat=$(post node-casa '{"name":"Bateria 2","type":"STORAGE","capacityKwh":4,"storedKwh":1,"minReserveKwh":0.5,"maxChargeKw":2,"maxDischargeKw":2}' | jq -r '.devices[-1].id')
depois=$(casa | jq .capacityKwh); echo "  capacidade: $antes -> $depois kWh"
verifica "a capacidade subiu" 'jq -en "$depois > $antes" >/dev/null'

passo "5. Desactivar e remover dispositivos"
antes=$(casa | jq .consumptionKw); status node-casa "$ac" INACTIVE; depois=$(casa | jq .consumptionKw)
verifica "o balanço foi reavaliado ($antes -> $depois kW)" 'jq -en "$depois < $antes" >/dev/null'
del "$ac"; del "$gen"; del "$bat"; ciclo

passo "6. Excedentes e défices"
net | jq -r '.lastCycle.nodes[] | "  \(.name): produz \(.productionKwh) consome \(.consumptionKwh) kWh"'
verifica "há excedente e défice" 'net | jq -e ".lastCycle.surplusKwh > 0 and .lastCycle.deficitKwh > 0" >/dev/null'

passo "7. Partilha entre participantes"
net | jq -r '.lastCycle.transfers[] | "  \(.from) -> \(.to): \(.kwh) kWh"'
verifica "houve transferências" 'net | jq -e ".lastCycle.transfers|length > 0" >/dev/null'

passo "8. Recorrer à central (painéis da casa e da escola desligados)"
status node-casa solar INACTIVE; status node-escola solar INACTIVE; ciclo
net | jq '.lastCycle.central'
verifica "a central forneceu energia" 'net | jq -e "[.lastCycle.nodes[].fromCentralKwh]|add > 0" >/dev/null'

passo "9. Insuficiência e prioridades (central sem produção, limite de 1 kW)"
central '{"productionCapacityKw":10,"productionKw":0,"storageCapacityKwh":50,"storedKwh":30,"minReserveKwh":10,"supplyLimitKw":1}'; ciclo
net | jq -r '.lastCycle.nodes[] | .name as $n | .unmet[] | "  \($n): \(.name) prioridade \(.priority), faltam \(.kwh) kWh"'
verifica "há energia não satisfeita" 'net | jq -e ".lastCycle.unmetKwh > 0" >/dev/null'
central "$NORMAL"; status node-casa solar ACTIVE; status node-escola solar ACTIVE

passo "10. Falha e recuperação de um nó"
disp() { net | jq -r '.participants[]|select(.id=="node-escola")|.available'; }
docker compose stop node-escola; sleep 14
verifica "falha detectada" '[[ $(disp) == false ]]'
docker compose start node-escola
for _ in $(seq 45); do [[ $(disp) == true ]] && break; sleep 2; done
verifica "nó recuperado" '[[ $(disp) == true ]]'

echo; echo "Demonstrações terminadas. Falhas: $FALHAS"
exit $((FALHAS > 0))
