import com.create.core.common.result.getOrNull
package com.create.agent.toolchains

import com.create.agent.tools.Tool
import com.create.agent.tools.ToolResult
import com.create.agent.tools.ToolRisk
import java.io.File
import kotlinx.serialization.json.JsonObject

class PkgListTool(
    private val packageManager: PackageManager,
) : Tool {

    override val name = "pkg_list"
    override val risk = ToolRisk.SAFE

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val installed = packageManager.installed()
            .filter { it.status == "INSTALLED" }
            .joinToString("\n") { "${it.id} ${it.version} → ${it.installPath}" }
        val usageMb = packageManager.diskUsageBytes() / 1_000_000
        return ToolResult(
            buildString {
                append(if (installed.isBlank()) "Sin toolchains instaladas" else installed)
                append("\nUso de disco: ${usageMb} MB")
            },
        )
    }
}

class PkgCheckTool(
    private val packageManager: PackageManager,
) : Tool {

    override val name = "pkg_check"
    override val risk = ToolRisk.SAFE

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val id = args.string("package") ?: return ToolResult("Falta 'package'", isError = true)
        val installedVersion = packageManager.installedVersion(id)
        return ToolResult(
            if (installedVersion == null) {
                "$id NO está instalado"
            } else {
                "$id ${installedVersion.version} instalado en ${installedVersion.installPath}"
            },
        )
    }
}

class PkgUpdateTool(
    private val packageManager: PackageManager,
) : Tool {

    override val name = "pkg_update"
    override val risk = ToolRisk.EXEC

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val id = args.string("package") ?: return ToolResult("Falta 'package'", isError = true)
        val spec = resolveSpec(id)
            ?: return ToolResult("Paquete desconocido en el índice: $id", isError = true)
        return when (val result = packageManager.installOrUpdate(spec)) {
            is ToolchainOpResult.Success -> ToolResult(result.detail)
            is ToolchainOpResult.Failure -> ToolResult(result.reason, isError = true)
        }
    }
}

class PkgRollbackTool(
    private val packageManager: PackageManager,
) : Tool {

    override val name = "pkg_rollback"
    override val risk = ToolRisk.EXEC

    override fun run(workspace: File, args: JsonObject): ToolResult {
        val id = args.string("package") ?: return ToolResult("Falta 'package'", isError = true)
        val history = packageManager.changelog(50).filter { it.packageId == id && it.action == "UPDATE" && it.result == "OK" }
        val previousVersion = history.lastOrNull()?.fromVersion
            ?: return ToolResult("No hay versión previa a la que retroceder para $id", isError = true)
        val spec = resolveSpecForVersion(id, previousVersion)
            ?: return ToolResult("No hay spec para $id $previousVersion", isError = true)
        return when (val result = packageManager.installOrUpdate(spec)) {
            is ToolchainOpResult.Success -> ToolResult("Rollback de $id a $previousVersion: OK")
            is ToolchainOpResult.Failure -> ToolResult(result.reason, isError = true)
        }
    }
}

/**
 * Resuelve specs desde el índice firmado si está disponible; si no, del
 * catálogo builtin (allowlist). En producción el índice se descarga y verifica
 * en cada pkg_update.
 */
fun resolveSpec(id: String): ToolchainSpec? {
    val fromIndex = runCatching {
        val text = File(java.lang.System.getProperty("create.toolchain.index", "/nonexistent")).takeIf { it.exists() }?.readText()
        text?.let { SignedIndex.parse(it).getOrNull()?.toSpecs() }
    }.getOrNull()
    return fromIndex?.firstOrNull { it.id == id }
        ?: BuiltinCatalog.specs().firstOrNull { it.id == id }
}

private fun resolveSpecForVersion(id: String, version: String): ToolchainSpec? =
    resolveSpec(id)?.takeIf { it.version == version } ?: resolveSpec(id)?.copy(version = version)
