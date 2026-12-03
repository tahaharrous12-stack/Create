package com.create.agent.toolchains

import com.create.core.chat.ToolchainChangeInfo
import com.create.core.chat.ToolchainInfo
import com.create.core.chat.ToolchainUpdateInfo
import com.create.core.chat.ToolchainsRepository
import java.io.File
import javax.inject.Inject
import com.create.core.common.result.getOrNull

class ToolchainsRepositoryImpl @Inject constructor(
    private val packageManager: PackageManager,
) : ToolchainsRepository {

    override fun installed(): List<ToolchainInfo> =
        packageManager.installed()
            .filter { it.status == "INSTALLED" }
            .map { record ->
                ToolchainInfo(
                    id = record.id,
                    version = record.version,
                    installPath = record.installPath,
                    sizeBytes = File(record.installPath).walkBottomUp().filter { it.isFile }.sumOf { it.length() },
                )
            }

    override fun diskUsageBytes(): Long = packageManager.diskUsageBytes()

    override fun changelog(limit: Int): List<ToolchainChangeInfo> =
        packageManager.changelog(limit).map {
            ToolchainChangeInfo(it.ts, it.packageId, it.action, it.result, it.detail)
        }

    override fun checkUpdates(): List<ToolchainUpdateInfo> {
        val specs = availableSpecs()
        return specs.mapNotNull { spec ->
            val current = packageManager.installedVersion(spec.id)?.version
            if (current == null || PackageManager.compareVersions(spec.version, current) > 0) {
                ToolchainUpdateInfo(spec.id, current, spec.version, spec.installedSizeHintBytes)
            } else {
                null
            }
        }
    }

    override fun installOrUpdate(packageId: String): String {
        val spec = resolveSpec(packageId)
            ?: return "Paquete desconocido: $packageId"
        return when (val result = packageManager.installOrUpdate(spec)) {
            is ToolchainOpResult.Success -> result.detail
            is ToolchainOpResult.Failure -> "ERROR: ${result.reason}"
        }
    }

    override fun delete(packageId: String): AppResult<Unit> = packageManager.delete(packageId)

    private fun availableSpecs(): List<ToolchainSpec> {
        val indexFile = File(System.getProperty("create.toolchain.index", "/nonexistent"))
        if (indexFile.exists()) {
            val parsed = SignedIndex.parse(indexFile.readText()).getOrNull()
            if (parsed != null) return parsed.toSpecs()
        }
        return BuiltinCatalog.specs()
    }
}
