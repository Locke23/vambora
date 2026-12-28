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
# O mesmo relógio pode aparecer duas vezes (IP e mDNS), e pode haver um celular junto: usa o primeiro que for relógio.
ANDROID_SERIAL=""
for d in $(adb devices | awk '$2 == "device" {print $1}'); do
  case "$(adb -s "$d" shell getprop ro.build.characteristics </dev/null)" in *watch*) ANDROID_SERIAL="$d"; break ;; esac
done
[ -n "$ANDROID_SERIAL" ] || { echo "Nenhum relógio conectado (adb devices). Veja docs/03-relogio.md."; exit 1; }
export ANDROID_SERIAL
echo "Relógio: $ANDROID_SERIAL"
if [ $# -gt 0 ]; then
  adb install -r "$1"
  adb shell am start -n br.vambora.watch/.MainActivity >/dev/null
  read -rp "Aceite as permissões no relógio e aperte Enter. "
fi
args=(--es url "$API_URL" --es token "$WRITE_TOKEN")
[ -n "${HEIGHT_CM:-}" ] && args+=(--ef height "$HEIGHT_CM")
[ -n "${BIRTH_YEAR:-}" ] && args+=(--ei birth "$BIRTH_YEAR")
[ -n "${GENDER:-}" ] && args+=(--ei gender "$GENDER")
[ -n "${MAX_HR:-}" ] && args+=(--ei maxhr "$MAX_HR")
out=$(adb shell am broadcast -n br.vambora.watch/.ConfigReceiver "${args[@]}")
case "$out" in *Configurado*) echo "Relógio configurado." ;; *) echo "$out"; exit 1 ;; esac
