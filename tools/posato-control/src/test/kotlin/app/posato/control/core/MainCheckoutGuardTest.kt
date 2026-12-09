package app.posato.control.core

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Runs real Git: the guard must tell a primary checkout from a linked worktree through Git's own answers, and macOS
 * temporary directories sit behind the `/var` to `/private/var` link, which a naive path comparison gets wrong.
 */
class MainCheckoutGuardTest {
    private val scratch: Path = Files.createTempDirectory("main-checkout-guard")

    @AfterTest
    fun removeScratch() {
        scratch.toFile().deleteRecursively()
    }

    @Test
    fun `refuses the primary checkout of a repository with a linked worktree`() {
        val main = repository("main")
        git(main, "worktree", "add", "-q", "-b", "task", scratch.resolve("task").toString())

        val refusal = assertFailsWith<ControlException> { refuseMainCheckout(main, emptyMap()) }

        assertEquals(ErrorCode.MAIN_CHECKOUT_REFUSED, refusal.code)
    }

    @Test
    fun `allows a linked worktree`() {
        val main = repository("main")
        val task = scratch.resolve("task")
        git(main, "worktree", "add", "-q", "-b", "task", task.toString())

        refuseMainCheckout(task, emptyMap())
    }

    @Test
    fun `allows a clone without linked worktrees, as in CI or a release clone`() {
        refuseMainCheckout(repository("clone"), emptyMap())
    }

    @Test
    fun `allows a directory that is no Git repository, as in a guest copy`() {
        refuseMainCheckout(scratch.resolve("copy").createDirectories(), emptyMap())
    }

    @Test
    fun `allows the primary checkout when the override is set`() {
        val main = repository("main")
        git(main, "worktree", "add", "-q", "-b", "task", scratch.resolve("task").toString())

        refuseMainCheckout(main, mapOf(MAIN_CHECKOUT_OVERRIDE to "1"))
    }

    private fun repository(name: String): Path {
        val root = scratch.resolve(name).createDirectories()
        git(root, "init", "-q")
        root.resolve("README").writeText("fixture\n")
        git(root, "add", "README")
        git(root, "-c", "user.name=Fixture", "-c", "user.email=fixture@example.invalid", "commit", "-q", "-m", "fixture")
        return root
    }

    private fun git(
        directory: Path,
        vararg arguments: String
    ) {
        val builder = ProcessBuilder(listOf("git", "-C", directory.toString()) + arguments).redirectErrorStream(true)
        // The fixture ignores the developer's Git configuration and any repository a hook exported.
        builder.environment().keys.removeAll { it.startsWith("GIT_") }
        builder.environment()["GIT_CONFIG_GLOBAL"] = "/dev/null"
        builder.environment()["GIT_CONFIG_NOSYSTEM"] = "1"
        val process = builder.start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        check(process.waitFor(GIT_TIMEOUT_SECONDS, TimeUnit.SECONDS) && process.exitValue() == 0) { "git ${arguments.toList()}: $output" }
    }

    private companion object {
        const val GIT_TIMEOUT_SECONDS = 30L
    }
}
