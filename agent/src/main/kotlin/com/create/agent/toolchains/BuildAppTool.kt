package com.create.agent.toolchains

import com.create.agent.tools.Tool
import com.create.agent.tools.ToolResult
import com.create.agent.tools.ToolRisk
import com.create.core.model.BuildTarget
import java.io.File
import kotlinx.serialization.json.JsonObject

/** Herramienta build_app: la IA lanza compilaciones y lee el error para corregirse. */
class BuildAppTool(
    private val buildManager: BuildManager,
) : Tool {

    override val name = "build_app"
    override val risk = ToolRisk.EXEC

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val appId = args.string("appId") ?: "app-${java.util.UUID.randomUUID()}"
        val targetName = args.string("target") ?: "WEB_HTML5"
        val target = runCatching { BuildTarget.valueOf(targetName) }.getOrElse {
            return ToolResult("Objetivo inválido: $targetName (WEB_HTML5, APK_DEBUG, APK_RELEASE, AAB)", isError = true)
        }
        val outcome = buildManager.runBuild(BuildRequest(appId = appId, workspace = workspace, target = target))
        return ToolResult(
            buildString {
                append(if (outcome.ok) "BUILD OK" else "BUILD ERROR")
                outcome.artifactPath?.let { append("\nartifact: $it") }
                outcome.sha256?.let { append("\nsha256: $it") }
                outcome.sizeBytes?.let { append("\nsize: $it bytes") }
                append("\n").append(outcome.log.take(4_000))
            },
            isError = !outcome.ok,
        )
    }
}
