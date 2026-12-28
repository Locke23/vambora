#!/usr/bin/env bash
# Testa e compila o APK do relógio. Resultado: vambora-watch.apk na raiz.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p watch/build
exec > >(tee watch/build/build.log) 2>&1
if [ -z "${ANDROID_HOME:-}" ]; then
  for d in "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
    if [ -d "$d" ]; then export ANDROID_HOME="$d"; break; fi
  done
fi
[ -n "${ANDROID_HOME:-}" ] || { echo "Android SDK não encontrado. Instale o Android Studio ou defina ANDROID_HOME."; exit 1; }
# O Gradle 8.11 roda com JDK 17 a 23. O do Android Studio pode ser mais novo.
v=""
for h in "${JAVA_HOME:-}" "$(/usr/libexec/java_home -v 17 2>/dev/null || true)" "$(/usr/libexec/java_home -v 21 2>/dev/null || true)" \
  "$HOME"/.jdks/*/Contents/Home "$HOME"/.jdks/* "/Applications/Android Studio.app/Contents/jbr/Contents/Home" "$HOME/Applications/Android Studio.app/Contents/jbr/Contents/Home"; do
  [ -x "$h/bin/java" ] || continue
  v=$("$h/bin/java" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1)
  if [ "${v:-0}" -ge 17 ] && [ "${v:-0}" -le 23 ]; then export JAVA_HOME="$h"; break; fi
  v=""
done
[ -n "$v" ] || { echo "Preciso de um JDK entre 17 e 23. No Mac: brew install --cask temurin@17"; exit 1; }
echo "JDK $v, SDK em $ANDROID_HOME"
if compgen -G "watch/app/libs/samsung-health-sensor-api*.aar" >/dev/null; then echo "Com os sensores da Samsung"; else echo "Sem o SDK da Samsung"; fi
./watch/gradlew -p watch :app:testDebugUnitTest :app:assembleDebug "$@"
cp watch/app/build/outputs/apk/debug/app-debug.apk vambora-watch.apk
ls -lh vambora-watch.apk
