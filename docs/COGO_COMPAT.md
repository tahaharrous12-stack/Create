# Compatibilidad de "Create" con Code on the Go (CoGo) — Paso 1: Investigación

> Fecha: 2026-12-03 · CoGo Release 26.49 (R2, 1-dic-2026)

## 1. Versiones soportadas HOY

| Herramienta | Soportado por CoGo 26.49 | Fuente |
|---|---|---|
| Android | 9.0+ (mínimo) | [appdevforall.org/code-on-the-go](https://appdevforall.org/code-on-the-go) — "Minimum operating system: Android 9" |
| AGP | **7.3.0 – 9.3.1** (9.3.1 por defecto) | Misma página — "Minimum supported AGP: 7.3.0 / Maximum: 9.3.1" |
| Gradle | **9.6.1** (emparejado con AGP 9.3.1) | [Wiki: toolchain upgrade](https://github.com/appdevforall/CodeOnTheGo/wiki/IMPORTANT:-Fix-project-breaking-changes-after-the-Gradle-AGP-Kotlin-toolchain-upgrade) — "Gradle 9.6.1, AGP 9.3.1, Kotlin 2.3.21" |
| Kotlin | **2.3.21** (recomendada; otras "no probadas ni garantizadas") | Página oficial — "CoGo ships with Kotlin 2.3.21" |
| JDK | **21 incluido** (otros sin soporte oficial); con AGP 9.3.1 sintaxis Java hasta **17** | Página oficial — "Code on the Go ships with JDK 21" |

⚠️ **Corrección sobre el enunciado**: el prompt decía "Kotlin 1.9.2". Eso era cierto para versiones antiguas de CoGo (la página de compatibilidad histórica y Discussion #1394 de junio-2026 dicen Kotlin 1.9.2 con AGP máx 8.11.0). **La 26.49 (dic-2026) incluye Kotlin 2.3.21**. La compatibilidad de nuestro proyecto debe evaluarse contra 2.3.21, y el rango histórico 1.9.2–2.3.21 explica por qué hay que soportar ambos extremos si se quiere cubrir instalaciones no actualizadas.

## 2. Jetpack Compose

- **Soportado**. La web oficial recoge testimonios: "Building a full Jetpack Compose integration directly on a mobile device" ([t.me/CodeOnTheGoDiscussions/2100](https://t.me/CodeOnTheGoDiscussions/2100), citada en la web oficial).
- Los proyectos Compose usan `libs.versions.toml` (la wiki de migración tiene un "Case B: libs.versions.toml exists — Compose projects").
- **Versión del compilador de Compose: sin verificar** — no aparece en la KB. Con Kotlin 2.x el compilador va emparejado a la versión de Kotlin (plugin `org.jetbrains.kotlin.plugin.compose` con la misma versión 2.3.21).

## 3. KSP / kapt / NDK / flavors / multi-módulo

| Capacidad | Estado | Evidencia |
|---|---|---|
| **KSP** | **Sin verificar en la KB de CoGo** | Ninguna página de la Knowledge Base lo menciona. Indirecto: CoGo es "the successor to AndroidIDE" ([README de CodeOnTheGo](https://github.com/appdevforall/CodeOnTheGo)), y AndroidIDE soportaba KSP/kapt. Con Gradle 9.6.1 + Kotlin 2.3.21 el plugin `com.google.devtools.ksp` debería funcionar, pero **no hay página oficial que lo confirme** |
| **kapt** | Sin verificar (mismo caso) | Idem |
| **Room/Hilt vía KSP** | Sin verificar | Dependiente del punto anterior |
| **NDK / CMake** | Sin verificar | La KB no lo menciona; el APK de CoGo no incluye NDK (las ~2 GB de assets son JDK/SDK/Gradle) |
| **Flavors** | Sin verificar explícitamente | La KB habla de "Gradle tasks" genéricos (26.47: "improved search of Gradle tasks"); nada específico de flavors |
| **Multi-módulo** | Sin confirmación explícita, pero **la wiki de migración habla del `build.gradle.kts` "in your project's top level (not the one inside `app`)"** — presupone proyectos con estructura multi-archivo estándar | Wiki toolchain-upgrade |
| **Catálogos TOML** | **Soportado** desde 26.35 | [Release notes 26.35](https://appdevforall.org/code-on-the-go-release-notes-26-35/): "TOML-based version catalogs" |

## 4. Gestión de dependencias

- **Modo online por defecto desde 25.05**: la primera sincronización de un proyecto nuevo **requiere internet** para descargar dependencias que no estén ya en caché.
- **Modo offline**: flag `--offline` en Preferences → Build & Run → Additional Gradle flags. Fuente: [Wiki: Switch between online and offline mode](https://github.com/appdevforall/CodeOnTheGo/wiki/Switch-between-online-and-offline-mode).
- Implicación: las dependencias del catálogo deben resolverse desde **Google Maven + Maven Central** (repositorios estándar). Sin rangos dinámicos ni `+` (buena práctica igualmente; también evita descargas inesperadas en offline).

## 5. Qué espera CoGo en la raíz del proyecto

Fuente: [Wiki: Fix project breaking changes after the toolchain upgrade](https://github.com/appdevforall/CodeOnTheGo/wiki/IMPORTANT:-Fix-project-breaking-changes-after-the-Gradle-AGP-Kotlin-toolchain-upgrade).

1. Proyecto Gradle estándar reconocible (settings + build raíz + módulo `app`).
2. `gradle/libs.versions.toml` opcional pero soportado ("Case B").
3. Con AGP 9.3.1/Kotlin 2.3.21:
   - El **buildscript raíz debe llevar** `classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.21")`.
   - **El plugin `org.jetbrains.kotlin.android` NO debe aplicarse** en los módulos: *"The org.jetbrains.kotlin.android plugin is no longer required"* — *"The new build tools compile Kotlin themselves and will refuse to run if the Kotlin line is still there"*.
   - `kotlinOptions.jvmTarget` → sustituir por `kotlin { compilerOptions { jvmTarget.set(...) } }`.
   - Sin `force()` de kotlin-stdlib antiguos.
4. Si el proyecto usa AGP < 9.3.1 (p. ej. 8.7.3), CoGo lo soporta dentro del rango 7.3.0–9.3.1, pero entonces Kotlin puede necesitar su propio plugin (comportamiento "sin verificar" para AGP intermedio).

## 6. Recursos del dispositivo

- ~3,5 GB libres (2 GB assets + ~1 GB builds); 1,5 GB RAM libre mínimo, 4 GB recomendados. Fuente: página oficial "Approximate system needs".
- arquitecturas: armeabi-v7a, arm64-v8a.

## 7. Huecos de información (no supuestos)

Queda **sin verificar** y conviene confirmar en el móvil (o preguntar en [discussions](https://github.com/appdevforall/CodeOnTheGo/discussions)):
1. KSP 2.x con Kotlin 2.3.21 y AGP 9.3.1 dentro de CoGo.
2. kapt (no crítico: el proyecto ya usa KSP).
3. Flavors (`full`/`play` del proyecto) y multi-módulo con `includeBuild("build-logic")`.
4. NDK/CMake (no lo usa el proyecto hoy).
5. Si `build-logic` (convention plugins en un includeBuild separado) se sincroniza bien en CoGo.
