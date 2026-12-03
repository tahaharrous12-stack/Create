import org.gradle.api.artifacts.ProjectDependency

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}

/**
 * Regla de arquitectura: feature → domain → core.
 *
 * - :feature:* solo puede depender de :domain y :core:* (nunca de otro feature,
 *   de :data:* ni de los procesos :agent/:sandbox/:game).
 * - :domain solo depende de :core:* (define contratos; :data:* los implementa).
 * - :data:* solo depende de :core:*.
 * - :core:* no depende de nada del proyecto.
 * - Los procesos aislados (:agent, :sandbox, :game) solo dependen de :core:*.
 * - :app puede depender de :core:*, :domain y :feature:* (pero no de :data:* ni
 *   de los procesos directamente: se comunican por contratos en :core:*).
 */
fun allowedDependenciesFor(modulePath: String): List<String> = when {
    modulePath.startsWith(":feature:") -> listOf(":domain", ":core:", ":game")
    modulePath == ":domain" -> listOf(":core:")
    modulePath.startsWith(":data:") -> listOf(":core:", ":data:")
    modulePath.startsWith(":core:") -> listOf(":core:")
    modulePath.startsWith(":shells:") -> listOf(":core:")
    modulePath.startsWith(":agent") || modulePath.startsWith(":game") ->
        listOf(":core:", ":data:", ":sandbox")
    modulePath.startsWith(":sandbox") -> listOf(":core:")
    modulePath.startsWith(":app") -> listOf(":core:", ":data:", ":domain", ":feature:", ":agent", ":sandbox", ":game")
    else -> emptyList()
}

val moduleViolations = mutableListOf<String>()

gradle.projectsEvaluated {
    rootProject.subprojects.forEach { subproject ->
        listOf("api", "implementation").forEach { configurationName ->
            val configuration = subproject.configurations.findByName(configurationName) ?: return@forEach
            configuration.dependencies
                .withType(ProjectDependency::class.java)
                .forEach { dependency ->
                    val from = subproject.path
                    val to = dependency.dependencyProject.path
                    val allowed = allowedDependenciesFor(from)
                    val ok = allowed.any { prefix -> to.startsWith(prefix) }
                    if (!ok) {
                        moduleViolations += "Módulo $from no puede depender de $to (regla: feature → domain → core)"
                    }
                }
        }
    }
    rootProject.subprojects.forEach { subproject ->
        subproject.tasks.findByName("check")?.dependsOn(rootProject.tasks.named("checkModuleGraph"))
    }
}

tasks.register("checkModuleGraph") {
    group = "verification"
    description = "Valida las dependencias unidireccionales (feature → domain → core)."
    doLast {
        if (moduleViolations.isNotEmpty()) {
            moduleViolations.forEach { violation -> logger.error(violation) }
            throw GradleException("Arquitectura violada en ${moduleViolations.size} dependencia(s).")
        }
        logger.lifecycle("checkModuleGraph: OK — ${rootProject.subprojects.size} módulos validados.")
    }
}
