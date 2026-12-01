# Create

Estudio de IA para Android, open source (MIT), para crear **código, juegos, apps, imágenes y vídeo** desde el móvil. El usuario no maneja motores ni toolchains: pulsa **Abrir** o **Compilar**; la IA hace el resto.

- **Stack**: Kotlin + Jetpack Compose, multi-módulo Gradle con build-logic, Room, DataStore, WorkManager, OkHttp + kotlinx.serialization, JGit, Android Keystore.
- **Licencia**: MIT (`LICENSE`).

## Arquitectura

```
:app (solo UI)  →  :feature:*  →  :domain  →  :core:*  ←  :data:*
                                                    ↑
:agent (red de IA, claves, herramientas)  ← solo :core:*
:sandbox (shell, intérpretes, compilación) ← solo :core:*
:game (WebView)                             ← solo :core:*
```

- **Dependencias unidireccionales**: feature → domain → core. La tarea `checkModuleGraph` falla la compilación si se viola. Ningún feature importa otro feature.
- **Procesos aislados**: `:app` (UI), `:agent` (red/claves), `:sandbox` (ejecución), `:game` (WebView). Un fallo nativo solo mata su proceso; la UI detecta la muerte (DeathRecipient) y ofrece reanudar.
- **Límites de módulo con `AppResult<T>`/`CreateError`** sellados (`core/common/result`). Prohibidos `!!` y `lateinit` fuera de `Application`.
- **Escrituras atómicas** (tmp + rename) en `core/common/io/AtomicFiles.kt`. **Chats en JSONL append-only** (`JsonLines.kt`), tolerante a cortes de energía.
- **Claves cifradas** AES-GCM con DEK envuelta por Keystore (bloque B): nunca en claro en disco ni en logs.
- **Flavors**: `full` (GitHub/F-Droid, toolchains y plugins) y `play` (sin descarga de código ejecutable). Sin `MANAGE_EXTERNAL_STORAGE`: solo SAF.
- **Páginas de 16 KB** del NDK: AGP ≥ 8.5.1 + compileSdk 35 alinean los `.so` a 16 KB por defecto (`useLegacyPackaging=false`).

### Módulos (Bloque A)

| Módulo | Contenido |
|---|---|
| `:core:common` | `AppResult`, `CreateError` (AUTH, RATE_LIMIT, QUOTA, CONTEXT, MODEL, SERVER, NETWORK, FILTER, BAD, CANCELLED), dispatchers Hilt, escrituras atómicas, JSONL, logger, reloj |
| `:core:model` | Modelos de dominio puros (Chat, Message, Project, Provider, ModelInfo, Usage, Build, AppEntry, Job, Toolchain, Prompt) |
| `:core:designsystem` | Tema claro/oscuro/dinámico, tipografía, formas |
| `:data:db` | Room v2: proyectos, chats, uso (ledger), `executed_tool_calls`, providers, `api_keys` cifradas, models |
| `:core:ai` | Contratos del router: LlmPort, planner "mejor primero", circuit breaker, presupuesto, preset NVIDIA |
| `:core:security` | AES-GCM + DEK envuelta por AndroidKeyStore; claves nunca en claro en disco |
| `:data:providers` | Repositorios de proveedores/claves/catálogo/uso/salud sobre Room + KeyVault |
| `:agent` | Adaptadores (OpenAI-compatible/NVIDIA, Anthropic, Gemini), failover "mejor primero" (solo antes del primer token), sincronización de catálogo. Aislamiento de proceso real en el bloque E |
| `:app` | Esqueleto ejecutable (la UI completa llega en el bloque C) |

## Compilar

Requisitos: **JDK 17**, **Android SDK 35**, Gradle 8.10.2.

```bash
# 1. Generar el wrapper (una sola vez; el jar binario no viaja en el repo)
gradle wrapper --gradle-version 8.10.2

# 2. Validar arquitectura y compilar
./gradlew checkModuleGraph
./gradlew :app:assembleFullDebug :app:assemblePlayDebug

# 3. Tests
./gradlew :core:common:test :core:model:test :data:db:test :app:testFullDebugUnitTest
```

La CI (`.github/workflows/ci.yml`) usa `gradle/actions/setup-gradle` y no requiere el jar del wrapper.

## Seguridad

```bash
bash verify-secrets.sh   # escanea secretos (nvapi-, sk-, AKIA, ghp_, AIza, claves PEM...)
```

Ejecutar antes de cada commit/push. La CI lo hace en cada push.

## Roadmap (entrega por bloques)

| Bloque | Contenido | Estado |
|---|---|---|
| A | Repo, build-logic, :core:*, :data:db, tema, CI, verify-secrets | ✔ |
| B | Proveedores, adaptadores, cifrado AES-GCM/Keystore, router con failover, circuit breaker, catálogo, preset NVIDIA | ✔ |
| C | UI estilo Claude, chat con streaming, ajustes, uso y Salud | ✔ |
| D | Proyectos, SAF, mirror privado, editor y diffs | ✔ |
| E | Agente y herramientas (fs, shell, git, web), modo Code y Auto Code, checkpoints JGit, STOP | ✔ (proceso aislado :agent con DeathRecipient incluido) |
| F | Motores y toolchains versionados (JDK, SDK/aapt2/d8, Gradle, Godot, Lua, QuickJS, Python), pkg_update con verificación y rollback, build_app | ✔ (HTML5 compila en el dispositivo; APK/AAB requieren instalar JDK+Gradle: pipeline listo y error accionable si falta) |
| G | Auto Image y Auto Video (jobs WorkManager) | ✔ |
| H | Sección Apps: estados, compilación con logs, historial, firma, instalación y exportación | ✔ |
| I | Plugins (prompts + MCP), actualizaciones firmadas, modo seguro, R8, accesibilidad, docs | ✔ |

**Estado: TODOS los bloques A–I entregados.** Ver `docs/ARCHITECTURE.md` y `docs/SECURITY.md`.

## Verificación completa (CI/PC)

```bash
gradle checkModuleGraph
gradle :core:common:test :core:model:test :core:ai:test :core:security:test :core:chat:test
gradle :data:db:test :data:providers:test :data:settings:test :data:chats:test :data:files:test
gradle :sandbox:test :agent:test :app:testFullDebugUnitTest
gradle :app:assembleFullDebug :app:assemblePlayDebug
```

## Limitaciones conocidas (honestas)

- Los builds APK/AAB reales en el teléfono requieren instalar JDK+Gradle (pipeline listo; error accionable si faltan). El build HTML5 es 100% local.
- Los releases de toolchains deben publicar su índice firmado con la clave Ed25519 del proyecto (`SignedIndex.trustedPublicKeyBase64` placeholder → en dev solo funciona el catálogo builtin).
- La prueba "matar :agent en runtime" requiere dispositivo: la lógica está cubierta por unidades y el enlace degrada con gracia.
