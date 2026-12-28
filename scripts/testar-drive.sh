#!/usr/bin/env bash
# Confere a implantação do Apps Script com os tokens do .env. Não grava nada.
set -euo pipefail
cd "$(dirname "$0")/.."
set -a
# shellcheck source=/dev/null
. ./.env
set +a
: "${API_URL:?falta API_URL}" "${WRITE_TOKEN:?falta WRITE_TOKEN}" "${READ_TOKEN:?falta READ_TOKEN}"
# O corpo vai pela entrada padrão pra o token não aparecer na lista de processos.
post() { curl -sSL --data-binary @- -H 'Content-Type: text/plain' "$API_URL"; }
hoje=$(date +%F)
echo "Leitura:"; printf '{"op":"read","token":"%s","from":"%s","to":"%s"}' "$READ_TOKEN" "$hoje" "$hoje" | post; echo
echo "Escrita (lista vazia):"; printf '{"op":"write","token":"%s","days":[]}' "$WRITE_TOKEN" | post; echo
echo "Token errado, precisa ser recusado:"; printf '{"op":"read","token":"x"}' | post; echo
