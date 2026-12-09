package app.posato.control.core

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/** Set to `1` to drive guests or devices from the primary checkout anyway, for a deliberate one-off run. */
const val MAIN_CHECKOUT_OVERRIDE = "POSATO_ALLOW_MAIN_CHECKOUT"

/**
 * Commands that create or drive guests and devices keep their state, transcripts, shares, and sync folder under the
 * checkout's `build/verification`. Run from the primary checkout of a repository that also has linked worktrees,
 * they mix that state into the maintainer's canonical copy and link its folders into clones (release 1.8 retro), so
 * they refuse there. A clone without linked worktrees, as in CI or a release build, and a copy that is no Git
 * repository, as in a guest, pass: only the primary checkout beside task worktrees is refused.
 */
fun refuseMainCheckout(
    root: Path,
    environment: Map<String, String> = System.getenv(),
) {
    if (environment[MAIN_CHECKOUT_OVERRIDE] == "1") return
    val directories = git(root, "rev-parse", "--path-format=absolute", "--git-dir", "--git-common-dir")?.lines() ?: return
    if (directories.size < 2 || directories[0] != directories[1]) return
    val worktrees = git(root, "worktree", "list", "--porcelain")?.lines()?.count { it.startsWith("worktree ") } ?: return
    if (worktrees < 2) return
    throw ControlException(
        ErrorCode.MAIN_CHECKOUT_REFUSED,
        "This command does not run from the primary checkout ($root) while the repository has linked worktrees.",
        "Run it from your task's worktree (`git worktree add`, then copy local.properties), or set $MAIN_CHECKOUT_OVERRIDE=1 " +
            "for a deliberate run from this checkout.",
    )
}

/** Git's trimmed output, or null when Git is missing, fails, or [directory] is no repository. */
private fun git(
    directory: Path,
    vararg arguments: String
): String? {
    val outputFile = Files.createTempFile("posato-control-git", ".txt")
    return try {
        val builder = ProcessBuilder(listOf("git", "-C", directory.toString()) + arguments)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .redirectOutput(outputFile.toFile())
        // An exported GIT_DIR or GIT_WORK_TREE would make Git answer for another repository than [directory].
        builder.environment().keys.removeAll { it.startsWith("GIT_") }
        val process = builder.start()
        if (process.waitFor(GIT_TIMEOUT_SECONDS, TimeUnit.SECONDS) && process.exitValue() == 0) {
            Files.readString(outputFile).trim()
        } else {
            process.destroyForcibly()
            null
        }
    } catch (_: IOException) {
        null
    } finally {
        Files.deleteIfExists(outputFile)
    }
}

private const val GIT_TIMEOUT_SECONDS = 10L
