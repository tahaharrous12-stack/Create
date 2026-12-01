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

// Bloques siguientes añadirán:
//  B: :data:providers, :data:settings (cifrado, catálogo, router)
//  C: :feature:chat, :feature:settings, :feature:health
//  D: :data:files (SAF + mirror), :feature:projects
//  E: :agent (proceso aislado), :domain, :feature:code
//  F: :sandbox (proceso aislado), toolchains
//  G: :feature:autoimage, :feature:autovideo
//  H: :feature:apps
//  I: plugins, actualizaciones firmadas
