#!/bin/bash
# Compila Zigurat Player en macOS. Ejecutar:  ./scripts/build-mac.sh   (o con "run" para abrirla)
# Resultado: dist/main/app/Zigurat Player.app
set -e
cd "$(dirname "$0")/.."

# Gradle necesita JDK 21 (con JDK 26 falla)
if ! "${JAVA_HOME:-/nonexistent}/bin/java" -version 2>&1 | grep -q '"21'; then
  JAVA_HOME="$(/usr/libexec/java_home -v 21 2>/dev/null || true)"
  if [ -z "$JAVA_HOME" ]; then
    for d in "/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
             "$HOME/Library/Java/JavaVirtualMachines"/*21*/Contents/Home; do
      [ -x "$d/bin/java" ] && JAVA_HOME="$d" && break
    done
  fi
fi
[ -n "$JAVA_HOME" ] || { echo "No se encontro JDK 21. Instala Temurin 21 o define JAVA_HOME."; exit 1; }
export JAVA_HOME
echo "Usando JAVA_HOME=$JAVA_HOME"

python3 scripts/fetch-engine.py macos || exit 1
./gradlew :composeApp:createDistributable

# Firma ad-hoc: sin firma macOS no pide (ni recuerda) el permiso de Red local
codesign --force --deep -s - "dist/main/app/Zigurat Player.app" 2>&1 | tail -2

echo
echo "Listo: dist/main/app/Zigurat Player.app"
[ "$1" = "run" ] && open "dist/main/app/Zigurat Player.app"
exit 0
