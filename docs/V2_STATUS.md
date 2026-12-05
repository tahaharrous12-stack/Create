# Estado v2.0.0 — Fase 0 (que compile)

Fecha: 2025-12-05 · Rama: `dev` · Verificación real: GitHub Actions (este móvil no puede ejecutar Gradle: muro SELinux sobre ELF en app-data + ~0,7 GB RAM libres; evidencia en `build.log` local y `README_COGO.md`).

## Verificado en CI (run 47543624185 y anteriores)

| Módulo | Estado con toolchain nueva (AGP 9.3.1 / Kotlin 2.3.21 / KSP2 / Hilt 2.59.2 / Room 2.8.4) |
|---|---|
| `build-logic` (convention) | ✅ compila con Kotlin integrado de AGP 9 (sin `kotlin-android`) |
| `:core:*` (common, model, ai, security, chat, ui, designsystem) | ✅ compilan + KSP2 (Hilt) |
| `:data:db` (Room 2.8.4 con KSP2) | ✅ |
| `:data:providers`, `:data:settings`, `:data:chats`, `:data:files` | ✅ compilan |
| `:sandbox`, `:game` | ✅ |
| `:agent` (Hilt 2.59.2 + WorkManager + KSP2) | ⏳ único fix pendiente: androidx.hilt 1.3.0 para `@HiltWorker` |
| `:feature:*` | ✅ (imports alineados tras los traslados de paquetes) |
| `:app` ensamblado | ⏳ se alcanza solo si `:agent` pasa |

## Corregido durante la Fase 0 (causas raíz históricas)

1. `ProjectRepositoryImpl` sin `import …mirror.ProjectMirror` → `NonExistentClass` fantasma de KSP en `ProjectFileRepositoryImpl`.
2. `conflicts()/deleteConflict()` públicos exponiendo `ConflictRecord` internal (error oculto por KSP1).
3. Imports de mappers apuntando a `com.create.data.db.entity` (viven en `com.create.data.db`).
4. `CircuitBreaker`: backoff relativo al umbral; `JsonLines`: reparación de cola cortada; `LineDiff`: `\n` final como terminador.
5. `SandboxPolicy`: `$HOME` interpolado en regex; `KeyWrapper`: cast `SecretKey`; `BackupManager`: sombra de `Base64` y catch genérico → `Auth`.
6. `ToolExecutor`: 7 imports faltantes; `DefaultLlmPortResolver`: `OkHttpClient`; `PluginRegistry`: comentario anidado no cerrado.
7. Tests: dependencias `kotlinx-coroutines-test` en `core:chat`; `Random`/`File` imports; `getOrNull`/`getOrThrow` en ~30 ficheros.
8. `ksp.incremental=false` mientras KSP1 estuvo activo (errores fantasma en paralelo).

## Pendiente (no verificado)

- Run CI con androidx.hilt 1.3.0 → si `:agent` pasa, `:app:assembleFullDebug` completo.
- Tests rojos de fuente (2, conocidos): `ChatDataTest` (duplicado al releer JSONL: "expected 3 but was 4" y `.single()` con 2 elementos) — afectan al job `build`, NO al job COGO/build-apk (que no ejecuta tests). Arreglo en Fase 1.
- Flavors `play`, R8/release: sin verificar en la toolchain nueva.
- `build-apk.sh` local: listo pero inutilizable en este móvil (muro exec); válido en AndroidIDE/PC.

## Regla vigente

- `checkModuleGraph` activo en CI (feature → domain → core; procesos aislados → core).
- Sin `kotlin-android` en ningún módulo; `jvmTarget` vía tareas `KotlinCompile`.
