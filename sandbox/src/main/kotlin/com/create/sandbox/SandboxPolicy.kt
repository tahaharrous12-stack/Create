package com.create.sandbox

/**
 * Política de confinamiento del sandbox:
 * - Denylist dura de comandos (su, sudo, pm, am, rm -rf /, curl|sh, chmod 777 /...).
 * - Rutas canónicas dentro del fsRoot del proyecto; nada fuera.
 * - Timeout de 5 s por script (configurable) y salida truncada.
 * - Allowlist de red para la herramienta web (el usuario la amplía en Ajustes).
 */
data class SandboxPolicy(
    val denylist: List<Regex> = DEFAULT_DENYLIST,
    val scriptTimeoutMillis: Long = 5_000,
    val maxOutputChars: Int = 20_000,
    val networkAllowlist: List<String> = DEFAULT_NETWORK_ALLOWLIST,
) {

    fun isCommandDenied(command: String): Boolean =
        denylist.any { it.containsMatchIn(command) }

    fun isHostAllowed(host: String?): Boolean {
        if (host == null) return false
        val lower = host.lowercase().trimEnd('.')
        return networkAllowlist.any { pattern ->
            when {
                pattern == "*" -> true
                pattern.startsWith("*.") -> lower == pattern.drop(2) || lower.endsWith(pattern.drop(1))
                else -> lower == pattern
            }
        }
    }

    companion object {

        /** Denylist dura. Se evalúa sobre la línea de comandos completa. */
        val DEFAULT_DENYLIST: List<Regex> = listOf(
            Regex("(^|\\s)(su|sudo|doas)(\\s|$)"),
            Regex("(^|\\s)pm\\s+(install|uninstall|grant|revoke)"),
            Regex("(^|\\s)am\\s+(start|broadcast|force-stop)"),
            Regex("""rm\s+(-[a-zA-Z]*[rf][a-zA-Z]*\s+)*(/|\${'$'}HOME|~)"""),
            Regex("rm\\s+-[a-zA-Z]*r[a-zA-Z]*f"),
            Regex("(curl|wget)[^|]*\\|\\s*(ba)?sh"),
            Regex("chmod\\s+(-R\\s+)?777\\s+/"),
            Regex("mkfs|dd\\s+if=/dev/(zero|random)\\s+of=/dev/"),
            Regex(">:\\s*/system|/system/bin/reboot|setprop\\s+service\\.bootanim"),
            Regex("settings\\s+put\\s+secure"),
            Regex("(^|\\s)su\\s+-c"),
            Regex("kill(all)?\\s+-9\\s+1"),
        )

        /** Allowlist de red inicial; editable en Ajustes (bloque F/I). */
        val DEFAULT_NETWORK_ALLOWLIST: List<String> = listOf(
            "api.github.com",
            "raw.githubusercontent.com",
            "github.com",
            "docs.python.org",
            "developer.android.com",
            "registry.npmjs.org",
            "pypi.org",
            "files.pythonhosted.org",
        )
    }
}
