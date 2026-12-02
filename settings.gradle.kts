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
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Create"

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

// Bloque H (sistema de compilación de APKs): pipeline JVM + plantillas
include(":core:apkbuild")
include(":shells:webview")

// Bloques siguientes añadirán:
//  B: :data:providers, :data:settings (cifrado, catálogo, router)
//  C: :feature:chat, :feature:settings, :feature:health
//  D: :data:files (SAF + mirror), :feature:projects
//  E: :agent (proceso aislado), :domain, :feature:code
//  F: :sandbox (proceso aislado), toolchains
//  G: :feature:autoimage, :feature:autovideo
//  H: :feature:apps
//  I: plugins, actualizaciones firmadas
