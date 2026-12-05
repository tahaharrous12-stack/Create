# Compilar "Create" en Code on the Go (CoGo)

Guía para abrir, sincronizar y compilar este proyecto en [Code on the Go](https://appdevforall.org/code-on-the-go) (App Dev for All), el IDE que compila apps Android en el propio móvil. Datos de compatibilidad verificados con fuentes en [`docs/COGO_COMPAT.md`](docs/COGO_COMPAT.md).

## Requisitos

- CoGo **26.49 o superior** (toolchain Gradle 9.6.1 / AGP 9.3.1 / Kotlin 2.3.21; soporta AGP 7.3.0–9.3.1).
- Android 9+, arm64-v8a recomendado.
- ~3,5 GB libres y 1,5 GB de RAM libre (4 GB recomendados).
- Internet en la **primera sincronización** (luego funciona con el flag `--offline`).

## Importar el proyecto

1. Copia o clona el repositorio en el almacenamiento del móvil (CoGo guarda los proyectos fuera del almacenamiento privado de la app).
2. En CoGo: **Open project** → selecciona la carpeta raíz (la que contiene `settings.gradle.kts`).
3. Espera la sincronización de Gradle. La primera descarga dependencias desde Google Maven y Maven Central (modo online por defecto desde CoGo 25.05).
4. Compila: **Build → assembleFullDebug** (o `:app:assembleFullDebug` desde el buscador de tareas de Gradle).

## Perfil ligero COGO

Actívalo con el flag adicional de Gradle (Preferences → Build & Run → Additional Gradle flags):

```
-PcogoBuild=true
```

o creando un archivo `cogo.properties` vacío en la raíz del proyecto.

**Qué cambia:**

| Ajuste | Perfil completo | Perfil COGO |
|---|---|---|
| `BuildConfig.COGO_BUILD` | `false` | `true` |
| Lint (checkDependencies + análisis) | activo | desactivado |
| Memoria Gradle (`gradle.properties`) | −Xmx1536m (móvil-friendly en ambos) | igual |
| Módulos excluidos | ninguno | ninguno hoy — el proyecto no tiene motores nativos |
| Vía B (plantillas APK) | excluida (experimental, `-PviaB=true`) | excluida |

Las funciones no disponibles consultan `BuildConfig.COGO_BUILD` y muestran *"no disponible en esta compilación"* en lugar de romper la app. Hoy el único caso es **Vía B** del `build_app`: el pipeline de plantillas APK está pendiente de implementar y `build_app` devuelve ese mensaje (además de ofrecer build remoto con GitHub Actions).

## Comando de compilación

```bash
# perfil completo (escritorio/CI)
./gradlew :app:assembleFullDebug

# perfil COGO (móvil)
./gradlew :app:assembleFullDebug -PcogoBuild=true
```

El APK queda en `app/build/outputs/apk/full/debug/` (con splits: `universal`, `arm64-v8a`, `armeabi-v7a`). En CoGo, exporta con el botón **Export** del command slider (desde 26.45 el build output vive en almacenamiento privado).

## Limitaciones conocidas del perfil ligero

1. **Vía B (APK por plantillas, estilo Godot) no está compilada**: `:core:apkbuild` y `:shells:webview` se excluyen del build (activables con `-PviaB=true` cuando su implementación esté completa).
2. **KSP (Hilt/Room) en CoGo: sin verificar** — ninguna página oficial de la KB lo confirma. Si la sincronización falla en los procesadores de anotaciones, ese punto es el sospechoso número uno (ver checklist).
3. **`includeBuild("build-logic")`** (plugins de convención): AndroidIDE —predecesor de CoGo— lo soportaba, pero CoGo no lo documenta. Si falla la configuración, el fallback es convertir `build-logic` en un módulo normal.
4. **Toolchain alineada con CoGo**: el proyecto fija AGP 9.3.1 / Kotlin 2.3.21 / Gradle 9.6.1 (igual que CoGo 26.49), KSP 2.3.7, Hilt 2.59.2 y Room 2.8.4. AGP 9 trae Kotlin integrado, así que los plugins de convención ya no aplican `org.jetbrains.kotlin.android`. **Migración hecha sin poder compilarla** (sin acceso a Maven en el entorno donde se hizo): si algo falla, el primer sospechoso es la combinación Hilt/KSP/Room.

## Checklist de pruebas en el móvil

1. **Instalar CoGo 26.49+** desde appdevforall.org (arm64).
2. **Importar** la carpeta raíz del proyecto (la que tiene `settings.gradle.kts`).
3. **Sincronizar online**: si falla con "Could not resolve", comprobar que Preferences → Build & Run → Additional Gradle flags **NO** tiene `--offline` marcado.
4. **Compilar** `:app:assembleFullDebug`. Fallos típicos y solución:
   - `InternalProblems` largo / menciona AGP → versión de AGP fuera del rango 7.3.0–9.3.1 (nuestro 9.3.1 es el máximo válido).
   - `The org.jetbrains.kotlin.android plugin is no longer required` → algún módulo aún aplica `org.jetbrains.kotlin.android`; quítalo (AGP 9 compila Kotlin sin él).
   - `Dependency ... requires libraries and applications that depend on it to compile against version 36` → sube `COMPILE_SDK` a 36 en `build-logic/.../KotlinAndroid.kt` e instala `platforms;android-36`.
   - `NoClassDefFoundError: ...SpillingKt` → hay `force()` de kotlin-stdlib antiguo (no es nuestro caso; no hay force()).
   - Fallo en `kspDebugKotlin` (Hilt/Room) → KSP sin verificar en CoGo; reportarlo en [discussions](https://github.com/appdevforall/CodeOnTheGo/discussions) y usar el build de GitHub Actions como respaldo.
   - `OutOfMemoryError` → cerrar apps en segundo plano; comprobar 1,5 GB RAM libre.
5. **Exportar** el APK con el botón Export e instalarlo.
6. **Verificar la app**: abrir Create, comprobar chat, ajustes y que `build_app` con objetivo APK sin toolchain muestra el mensaje accionable (no crashea).

## Respaldo: GitHub Actions

Si CoGo no puede compilar (RAM, KSP sin verificar, etc.), el workflow `ci.yml` compila ambos perfiles en cada push a `dev`/`main` y publica los artefactos (`apks` y `apk-cogo`), y `release.yml` genera el APK firmado al subir un tag `v*`.
