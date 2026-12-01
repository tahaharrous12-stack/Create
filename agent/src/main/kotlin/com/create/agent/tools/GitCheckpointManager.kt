package com.create.agent.tools

import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import java.io.File
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.ResetCommand

data class Checkpoint(val step: Int, val commitId: String, val message: String, val timestamp: Long)

/**
 * Checkpoints JGit por paso de Auto Code.
 *
 * - El motor llama a [snapshot] con step 0 al arrancar la sesión (estado inicial)
 *   y tras cada paso; cada snapshot es un commit "paso N: mensaje".
 * - [revertToStep] hace reset --hard al commit de ese paso: los archivos de pasos
 *   posteriores se eliminan y los modificados vuelven a su estado. "Revertir
 *   sesión" = revertToStep(0).
 * - El repo vive en <workspace>/.git (excluido de fs_list/grep).
 */
class GitCheckpointManager(private val workspace: File) {

    private fun git(): Git = Git.init().setDirectory(workspace).call()

    fun snapshot(step: Int, message: String): AppResult<Checkpoint> = runAppResult {
        val git = git()
        git.add().addFilepattern(".").call()
        val commit = git.commit()
            .setAuthor("Create", "create@local")
            .setMessage("paso $step: $message")
            .setAllowEmpty(true)
            .call()
        Checkpoint(step = step, commitId = commit.name, message = "paso $step: $message", timestamp = commit.commitTime.toLong() * 1000)
    }

    fun list(): List<Checkpoint> = runAppResult {
        git().log().call()
            .map { commit ->
                val step = Regex("^paso (\\d+):").find(commit.shortMessage)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                Checkpoint(step, commit.name, commit.shortMessage, commit.commitTime.toLong() * 1000)
            }
            .sortedByDescending { it.step }
    }.getOrDefault(emptyList())

    fun revertToStep(step: Int): AppResult<Unit> = runAppResult {
        val target = list().firstOrNull { it.step == step }
            ?: error("No existe checkpoint del paso $step")
        git().reset()
            .setMode(ResetCommand.ResetType.HARD)
            .setRef(target.commitId)
            .call()
    }

    fun revertSession(): AppResult<Unit> = revertToStep(0)
}
