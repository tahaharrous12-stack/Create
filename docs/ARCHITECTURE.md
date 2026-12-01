# Arquitectura de Create

## Regla de dependencias (verificada por `gradle checkModuleGraph`)

```
:app (solo UI)  →  :feature:*  →  :core:*  ←  :data:*
                                                    ↑
:agent (proceso :agent) → :core: + :data: + :sandbox
:sandbox → :core:      :game (proceso :game) → :core: (webkit)
```

- `feature → domain → core`: ningún feature importa otro feature ni `:data:` directo.
- Contratos en `:core:ai` / `:core:chat` / `:core:common`; implementaciones en `:data:*` y `:agent`, unidas por Hilt.
- **Procesos**: `:agent` (red de IA, claves, herramientas) y `:game` (WebView de juegos) corren aislados; la UI usa `AgentGateway` con **DeathRecipient** y degrada a ejecución local si el enlace no está disponible.
- **Límites**: `AppResult<T>`/`CreateError` sellado (AUTH…CANCELLED). Prohibidos `!!` y `lateinit` fuera de `Application`.
- **Persistencia**: Room (índices) + **JSONL append-only** (transcripciones, artefactos, galería, jobs, toolchains, apps, builds) con escrituras atómicas (tmp+rename) y tolerancia a corte de energía.
- **Claves**: AES-256-GCM con DEK envuelta por AndroidKeyStore; fingerprint SHA-256; nunca en claro en disco ni logs.
- **Flavors**: `full` (toolchains) y `play` (sin descarga de ejecutables, forzada por `FlavorConfig`).

## Flujo de chat

`ChatViewModel → AgentGateway (proceso :agent) → LlmFailoverEngine → FailoverPlanner ("mejor primero") → adaptadores (OpenAI-compatible/Anthropic/Gemini)`. Failover solo antes del primer token; circuit breaker por clave y proveedor; presupuesto diario 80%/100%; deduplicación de tool calls en `executed_tool_calls`.

## Auto Code

`AutoCodeEngine`: límites (30 pasos/500k tokens/15 min/coste), protocolo ```create-tool, aprobaciones EXEC/NETWORK, checkpoints JGit por paso (revertir paso/sesión), detección de bucles, STOP.

## Toolchains (bloque F)

Índice firmado Ed25519 → descarga tmp → sha256 → swap atómico → prueba de humo → rollback automático. `pkg_list/check/update/rollback` + `build_app` (HTML5 local; APK/AAB vía Gradle si hay JDK).
