pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
    // Code on the Go inyecta su repo local (incompleto: hay pom sin .jar) delante
    // de los repos online. Se descarta para que Gradle resuelva desde Maven online.
    runCatching {
        repositories.removeIf { it is MavenArtifactRepository && it.url.toString().contains("localMvnRepository") }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
    // Code on the Go inyecta su repo local (incompleto: hay pom sin .jar) delante
    // de los repos online. Se descarta para que Gradle resuelva desde Maven online.
    runCatching {
        repositories.removeIf { it is MavenArtifactRepository && it.url.toString().contains("localMvnRepository") }
    }
}

// ── Repo local de Code on the Go ──────────────────────────────────────────────
// CoGo añade su repo local (localMvnRepository) con muchos .pom pero SIN los .jar/.aar
// (p. ej. core-ktx 1.2.0, customview 1.0.0). Gradle no busca el archivo en otro repo
// si encontró el .pom en este, y falla. Se le prohíbe servir librerías comunes para que
// se descarguen de Google Maven / Maven Central. Las propias de CoGo (LogSender) siguen
// viniendo de ahí. Se aplica ahora y otra vez tras la inicialización de CoGo.
fun filtrarRepoLocalCogo(repos: RepositoryHandler) {
    repos.forEach { repo ->
        if (repo is MavenArtifactRepository && repo.url.toString().contains("localMvnRepository")) {
            runCatching {
                repo.content {
                    excludeGroupByRegex("androidx(\\..*)?")
                    excludeGroupByRegex("com\\.google(\\..*)?")
                    excludeGroupByRegex("com\\.android(\\..*)?")
                    excludeGroupByRegex("org\\.jetbrains(\\..*)?")
                    excludeGroupByRegex("com\\.squareup(\\..*)?")
                    excludeGroupByRegex("io\\.coil-kt(\\..*)?")
                    excludeGroupByRegex("org\\.jspecify(\\..*)?")
                    excludeGroupByRegex("org\\.eclipse(\\..*)?")
                }
            }
        }
    }
}
filtrarRepoLocalCogo(pluginManagement.repositories)
filtrarRepoLocalCogo(dependencyResolutionManagement.repositories)
gradle.settingsEvaluated {
    filtrarRepoLocalCogo(pluginManagement.repositories)
    filtrarRepoLocalCogo(dependencyResolutionManagement.repositories)
}

rootProject.name = "Create"

// ── Perfiles de compilación ───────────────────────────────────────────────────
// - Perfil completo (por defecto): todos los módulos salvo los experimentales.
// - Perfil COGO (móvil): -PcogoBuild=true → ajustes ligeros (ver gradle.properties
//   y README_COGO.md); hoy coincide con el completo porque el proyecto no tiene
//   motores nativos (Chaquopy/Godot/NDK).
// - VÍA B experimental (plantillas APK): -PviaB=true incluye :core:apkbuild y
//   :shells:webview. Fuera del build por defecto porque su implementación está
//   pendiente (ver docs/BUILD_SYSTEM.md); build_app informa "no disponible".
val viaB = gradle.startParameter.projectProperties.containsKey("viaB")

// Bloque A (fundaciones)
include(":app")
include(":core:common")
include(":core:model")
include(":core:designsystem")
include(":data:db")

// Bloque B (proveedores, cifrado, router, catálogo)
include(":core:ai")
include(":core:security")
include(":data:providers")
include(":agent")

// Bloque C (UI estilo Claude, chat, ajustes, uso y salud)
include(":core:ui")
include(":core:chat")
include(":data:settings")
include(":data:chats")
include(":feature:chat")
include(":feature:settings")

// Bloque D (proyectos, SAF, mirror, editor y diffs)
include(":data:files")
include(":feature:projects")

// Bloque E (agente y herramientas, Code y Auto Code, checkpoints, STOP)
include(":sandbox")
include(":feature:code")

// Bloque G (Auto Image y Auto Video)
include(":feature:autoimage")
include(":feature:autovideo")

// Bloques H (Apps y :game) e I (plugins, actualizaciones, endurecimiento)
include(":game")
include(":feature:apps")

// Bloque H (sistema de compilación de APKs): pipeline JVM + plantillas.
// Solo con -PviaB=true: implementación Vía B pendiente; build_app lo informa.
if (viaB) {
    include(":core:apkbuild")
    include(":shells:webview")
}

// Bloques siguientes añadirán:
//  B: :data:providers, :data:settings (cifrado, catálogo, router)
//  C: :feature:chat, :feature:settings, :feature:health
//  D: :data:files (SAF + mirror), :feature:projects
//  E: :agent (proceso aislado), :domain, :feature:code
//  F: :sandbox (proceso aislado), toolchains
//  G: :feature:autoimage, :feature:autovideo
//  H: :feature:apps
//  I: plugins, actualizaciones firmadas
