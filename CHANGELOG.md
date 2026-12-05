# Changelog

## v2.0.0 — Fase 0: compila de verdad (en curso)

- **Toolchain migrada y verificada en CI**: AGP 9.3.1, Gradle 9.6.1, Kotlin 2.3.21, KSP 2.3.7 (KSP2), Hilt 2.59.2, Room 2.8.4. Primer run real en GitHub Actions (antes nunca se había compilado el proyecto entero).
- **Decisión**: `androidx.hilt` 1.2.0 → **1.3.0** (soporte KSP2; con 1.2.0 KSP2 no resolvía `@HiltWorker` en `:agent` — error "HiltWorker could not be resolved" en `VideoJobWorker`).
- **Decisión**: anotaciones de Hilt también en el classpath del procesador (`ksp(libs.hilt.android)`, `ksp(libs.androidx.hilt.work)`) — con KSP2 las anotaciones de AAR no siempre llegan vía `implementation`.
- `build-app` (Vía B) pendiente: fuera del build por defecto tras `-PviaB=true`; mensaje accionable "no disponible en esta compilación" (Fase 1 lo implementa con build remoto).
- Versión: `create.versionName=2.0.0`, `create.versionCode=2`.
- Nuevo workflow `.github/workflows/build-apk.yml`: compila `:app:assembleFullDebug` en cada push y publica el artefacto `Create-debug-apk`.
- Verificación completa y pendientes: ver `docs/V2_STATUS.md`.

## Sin publicar — toolchain para Code on the Go

- Migración a AGP 9.3.1 / Kotlin 2.3.21 / Gradle 9.6.1 (la toolchain de CoGo 26.49): KSP 2.3.7, Hilt 2.59.2, Room 2.8.4.
- Plugins de convención sin `org.jetbrains.kotlin.android` (AGP 9 trae Kotlin integrado); `jvmTarget` fijado en las tareas `KotlinCompile`.
- KSP2 por defecto (se elimina `ksp.useKSP2=false`).
- CI actualizado a Gradle 9.6.1. No verificado con una compilación real todavía.

## v1.0.0 — 2026-12-01

Primera versión completa de Create, estudio de IA para Android (MIT).

### Chat e IA
- Chat estilo Claude: streaming con markdown y bloques de código copiables, regenerar/editar/ramificar mensajes, comandos "/" con biblioteca de prompts, entrada por voz.
- Router "mejor primero" con failover (mejor modelo × clave sana → siguiente clave → siguiente modelo → siguiente proveedor), solo antes del primer token.
- Circuit breaker por clave y proveedor con Retry-After/backoff con jitter; presupuesto diario con aviso al 80% y corte al 100%; ledger de uso y panel de Salud.
- Preset NVIDIA (base_url `integrate.api.nvidia.com/v1`, claves `nvapi-`, catálogo dinámico `/v1/models`, ranking editable).
- Claves cifradas AES-GCM con DEK envuelta por AndroidKeyStore; nada en claro en disco ni en logs.

### Módulos y procesos
- Procesos aislados `:agent` (red de IA) y `:game` (WebView de juegos) con DeathRecipient y reanudación; degradación local si el enlace cae.
- Dependencias unidireccionales verificadas por `checkModuleGraph` (feature → core, sin features cruzados).
- Transcripciones JSONL append-only, escrituras atómicas, migraciones Room versionadas.

### Creación
- Modo CODE (chat con archivo por proyecto) y AUTO CODE autónomo: límites (30 pasos, 500k tokens, 15 min, coste), detección de bucles, STOP, aprobaciones EXEC/NETWORK y checkpoints JGit con revertir paso/sesión.
- Herramientas del agente: fs/grep/glob confinadas, shell en sandbox con denylist y timeout de 5 s, web con allowlist anti prompt-injection, git, `build_app`.
- Proyectos con SAF persistible, mirror privado por hash con conflictos, editor con diff LCS.
- Auto Image (mejor modelo de imagen, galería, variaciones, mejora de prompt) y Auto Video (jobs WorkManager con notificación y descarga).
- Sección Apps: tarjetas con estado, abrir en :game, compilar (HTML5 local; APK/AAB con toolchain), historial de builds con sha256, instalar APK, exportar y revertir.
- Toolchains versionadas con índice firmado Ed25519, sha256, intercambio atómico, prueba de humo y rollback automático.

### Plataforma
- Tema claro/oscuro/dinámico, idiomas es/en, tamaño de fuente, instrucciones globales.
- Backup cifrado con passphrase (PBKDF2+AES-GCM); modo seguro tras 2 arranques fallidos.
- Plugins declarativos (prompts + herramientas MCP remotas); actualizaciones de la app con índice firmado Ed25519.
- Flavors `full`/`play`; minSdk 26, target 35; R8 activado; sin `MANAGE_EXTERNAL_STORAGE`.

### SHA256
Publicado junto a los APK en cada GitHub Release (`SHA256SUMS.txt`).
