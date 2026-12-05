#!/data/data/com.opencode.android/files/usr/bin/bash
# build-apk.sh — compila :app:assembleFullDebug de forma idempotente.
# Uso: ./build-apk.sh            (perfil COGO por defecto)
#      COGO=false ./build-apk.sh (perfil completo)
set -u
cd "$(dirname "$0")"
LOG=build.log
: > "$LOG"

log() { echo "[build-apk] $*" | tee -a "$LOG"; }

# 1) Entorno ---------------------------------------------------------------
log "uname: $(uname -m)"
log "java: $(java -version 2>&1 | head -1)"
free -m | head -2 | tail -1 | tee -a "$LOG"
df -h . | tail -1 | tee -a "$LOG"
if curl -sI --max-time 10 https://dl.google.com | head -1 | tee -a "$LOG"; then
  log "internet: OK"
else
  log "internet: NO — el build necesitará caché local completa"
fi

# 2) JDK -------------------------------------------------------------------
if ! java -version 2>&1 | grep -qE 'version "(17|21)'; then
  log "Instalando JDK 17…"
  pkg install openjdk-17 -y >>"$LOG" 2>&1 || apt install openjdk-17-jdk-headless -y >>"$LOG" 2>&1
fi
export JAVA_HOME="${JAVA_HOME:-$PREFIX/lib/jvm/java-17-openjdk}"
[ -d "$JAVA_HOME" ] || export JAVA_HOME="$PREFIX" # Termux: java vive en $PREFIX/bin
log "JAVA_HOME=$JAVA_HOME"

# 3) Android SDK -----------------------------------------------------------
SDK=""
[ -f local.properties ] && SDK=$(grep sdk.dir local.properties | cut -d= -f2-)
SDK="${SDK//\\:/}"
if [ ! -d "$SDK" ]; then
  for c in "$ANDROID_HOME" "$ANDROID_SDK_ROOT" "$HOME/android-sdk" "$PREFIX/share/android-sdk"; do
    [ -d "$c" ] && SDK="$c" && break
  done
fi
if [ -z "$SDK" ] || [ ! -d "$SDK" ]; then
  log "Instalando SDK mínimo…"
  mkdir -p "$HOME/android-sdk/cmdline-tools"
  pkg install android-sdk-cmdline-tools-latest -y >>"$LOG" 2>&1 || true
  SDK="$HOME/android-sdk"
  yes | sdkmanager --licenses >>"$LOG" 2>&1 || true
  sdkmanager "platform-tools" "platforms;android-35" "build-tools;36.0.0" >>"$LOG" 2>&1
fi
mkdir -p local.properties.tmp 2>/dev/null
echo "sdk.dir=$SDK" > local.properties
log "SDK=$SDK"

# 4) aapt2 en aarch64 ------------------------------------------------------
ARCH=$(uname -m)
if [ "$ARCH" = "aarch64" ] || [ "$ARCH" = "arm64" ]; then
  AAPT2=""
  for c in "$PREFIX/bin/aapt2" "$PREFIX/opt/aapt2/aapt2"; do
    [ -x "$c" ] && "$c" version >/dev/null 2>&1 && AAPT2="$c" && break
  done
  if [ -n "$AAPT2" ]; then
    log "aapt2 arm64: $AAPT2"
    mkdir -p "$HOME/.gradle"
    grep -v aapt2FromMavenOverride "$HOME/.gradle/gradle.properties" 2>/dev/null > "$HOME/.gradle/gp.tmp" || true
    echo "android.aapt2FromMavenOverride=$AAPT2" >> "$HOME/.gradle/gp.tmp"
    mv "$HOME/.gradle/gp.tmp" "$HOME/.gradle/gradle.properties"
  else
    log "AVISO: sin aapt2 arm64 ejecutable; instala el paquete aapt2 (Termux) o descarga el de lzhiyong/termux-ndk"
  fi
fi

# 5) Memoria ---------------------------------------------------------------
mkdir -p "$HOME/.gradle"
GP="$HOME/.gradle/gradle.properties"
touch "$GP"
FREE=$(free -m | awk '/^Mem:/{print $7}')
XMX=1536; [ "$FREE" -lt 3000 ] && XMX=1100
grep -v "^org.gradle.jvmargs" "$GP" > "$GP.tmp" 2>/dev/null || true
grep -v "^org.gradle.parallel" "$GP.tmp" > "$GP.tmp2" 2>/dev/null || true
echo "org.gradle.jvmargs=-Xmx${XMX}m -Dfile.encoding=UTF-8" >> "$GP"
echo "org.gradle.parallel=false" >> "$GP"
rm -f "$GP.tmp" "$GP.tmp2"
log "Gradle: -Xmx${XMX}m (libre=${FREE}MB), parallel=false, --no-daemon"

# 6) Limpieza selectiva ----------------------------------------------------
# (solo si el paso 7 falla con errores de descarga/caché; ver retry abajo)

# 7) Compilar --------------------------------------------------------------
COGO_FLAG=""
[ "${COGO:-true}" = "true" ] && COGO_FLAG="-PcogoBuild=true"
log "Compilando :app:assembleFullDebug $COGO_FLAG…"
for intento in 1 2 3; do
  ./gradlew :app:assembleFullDebug $COGO_FLAG --no-daemon --stacktrace 2>&1 | tee -a "$LOG"
  if grep -q "BUILD SUCCESSFUL" "$LOG"; then break; fi
  if grep -qE "Could not (find|resolve)|No such file|download" "$LOG"; then
    log "Fallo de descarga/caché → limpiando módulos y reintentando ($intento/3)…"
    rm -rf .gradle build-logic/.gradle "$HOME/.gradle/caches/modules-2" "$HOME/.gradle/caches/transforms-*"
  else
    log "Fallo de build (ver $LOG). Abortando tras $intento intento(s)."
    break
  fi
done

# 8) Copiar APKs a la raíz -------------------------------------------------
OUT=app/build/outputs/apk/full/debug
mkdir -p out-apk
find "$OUT" -name "*.apk" -size +1M -exec cp -v {} out-apk/ \; 2>/dev/null | tee -a "$LOG"
ARM64=$(find "$OUT" -name "*arm64-v8a*.apk" | head -1)
[ -z "$ARM64" ] && ARM64=$(find "$OUT" -name "*.apk" -size +1M | head -1)
if [ -n "$ARM64" ]; then
  cp -v "$ARM64" ./Create-debug.apk | tee -a "$LOG"
  cp -v out-apk/*.apk . 2>/dev/null | tee -a "$LOG" || true
fi

# 9) Verificar -------------------------------------------------------------
if [ -f Create-debug.apk ] && [ "$(stat -c%s Create-debug.apk)" -gt 1000000 ]; then
  log "OK: $(ls -la Create-debug.apk)"
  unzip -l Create-debug.apk | head -5 | tee -a "$LOG"
  log "APK listo: $(pwd)/Create-debug.apk"
else
  log "FALLO: no se generó un APK válido (ver $LOG). En este entorno el muro SELinux impide ejecutar Gradle/KSP: usa el Plan B (GitHub Actions)."
  exit 1
fi