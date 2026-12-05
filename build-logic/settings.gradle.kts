pluginManagement {
    repositories {
        google()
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
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"
include(":convention")
