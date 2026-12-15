#!/usr/bin/env bash
# Carga e concorrência: 200 pedidos, 20 em paralelo, sobre o mesmo nó.
set -euo pipefail
B=http://localhost:4200/api/node/node-casa
contar() { curl -fsS "$B/node" | jq '.devices|length'; }
antes=$(contar)
inicio=$(date +%s)
seq 200 | xargs -P 20 -I{} curl -fsS -o /dev/null -H 'Content-Type: application/json' \
  -d '{"name":"carga-{}","type":"CONSUMER","powerKw":0.01}' "$B/devices"
echo "200 pedidos em $(( $(date +%s) - inicio )) s"
depois=$(contar)
echo "dispositivos: $antes -> $depois"
curl -fsS "$B/node" | jq -r '.devices[]|select(.name|startswith("carga-"))|.id' |
  xargs -P 20 -I{} curl -fsS -o /dev/null -X DELETE "$B/devices/{}"
[[ $depois -eq $((antes + 200)) && $(contar) -eq $antes ]] && echo "OK: nenhuma actualização perdida" || { echo FALHA; exit 1; }
