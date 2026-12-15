#!/usr/bin/env bash
# Uso: ./scripts/add-node.sh node-loja "Loja" [casa|escola|saude|empty]
set -euo pipefail
cd "$(dirname "$0")/.."
[[ "${1:-}" =~ ^node-[a-z0-9-]+$ ]] || { echo 'O id tem de ser node-<letras/números>'; exit 1; }
docker compose run -d --no-deps --name "$1" \
  -e NODE_ID="$1" -e NODE_NAME="${2:-$1}" -e NODE_PROFILE="${3:-casa}" \
  -e MONGO_URI="mongodb://mongo:27017/energy_$1" node-escola
echo "Para parar/remover: docker rm -f $1"
