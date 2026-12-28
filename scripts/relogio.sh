#!/usr/bin/env bash
# Instala o APK no relógio e envia a configuração por ADB.
# Uso: scripts/relogio.sh [caminho-do-apk]   (sem APK, só reconfigura)
set -euo pipefail
cd "$(dirname "$0")/.."
[ -f .env ] || { echo "Copie .env.example para .env e preencha."; exit 1; }
set -a
# shellcheck source=/dev/null
. ./.env
set +a
: "${API_URL:?falta API_URL}" "${WRITE_TOKEN:?falta WRITE_TOKEN}"
[ "$(adb devices | grep -cw device)" -eq 1 ] || { echo "Conecte só o relógio (adb devices). Veja docs/03-relogio.md."; exit 1; }
if [ $# -gt 0 ]; then
  adb install -r "$1"
  adb shell am start -n br.vambora.watch/.MainActivity >/dev/null
  read -rp "Aceite as permissões no relógio e aperte Enter. "
fi
args=(--es url "$API_URL" --es token "$WRITE_TOKEN")
[ -n "${HEIGHT_CM:-}" ] && args+=(--ef height "$HEIGHT_CM")
[ -n "${BIRTH_YEAR:-}" ] && args+=(--ei birth "$BIRTH_YEAR")
[ -n "${GENDER:-}" ] && args+=(--ei gender "$GENDER")
out=$(adb shell am broadcast -n br.vambora.watch/.ConfigReceiver "${args[@]}")
case "$out" in *Configurado*) echo "Relógio configurado." ;; *) echo "$out"; exit 1 ;; esac
