package app.posato.linux.helper

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.TimeUnit

/**
 * The runtime drop-in that sends every name systemd-resolved handles to the helper's resolver (PLATFORM-007). It lives
 * in `/run`, so a reboot removes it, and the unit's `ExecStopPost=` removes it after any stop or crash of the helper.
 * Only fixed commands run, with fixed arguments.
 */
internal class ResolvedRouting(
    private val dropIn: Path = Paths.get("/run/systemd/resolved.conf.d/zz-posato.conf"),
    private val resolvConf: Path = Paths.get("/etc/resolv.conf"),
) {
    val installed: Boolean
        get() = Files.exists(dropIn)

    /** Whether the last [remove] failed, so systemd-resolved may still send names to the resolver. */
    var unfinished = false
        private set

    /**
     * The global `DNS=` list is reset, so no server of the person's own configuration races the resolver. The file's
     * name sorts after other drop-ins, whose `DNS=` would otherwise add to the list.
     */
    fun install() {
        writeAtomically(dropIn, "[Resolve]\nDNS=\nDNS=${Resolvectl.OWN_ADDRESS}\nDomains=~.\n", "rw-r--r--")
        unfinished = false
        restart()
    }

    /**
     * Removes the drop-in, and restarts systemd-resolved when it was there or when systemd-resolved still lists the
     * resolver. A removal or restart that fails leaves it [unfinished], and the next call tries again.
     */
    fun remove() {
        unfinished = unfinished || installed || stillRouted()
        if (!unfinished) return
        Files.deleteIfExists(dropIn)
        unfinished = !restart()
    }

    private fun stillRouted(): Boolean = run(RESOLVECTL, "--no-pager", "dns")?.lineSequence()?.firstOrNull { it.startsWith("Global:") }
        ?.contains(Resolvectl.OWN_ADDRESS) == true

    fun flush() {
        run(RESOLVECTL, "flush-caches")
    }

    /** systemd-resolved's scopes now, or null when it does not run or answers with something else. */
    fun read(): ResolvedState? {
        if (run(SYSTEMCTL, "is-active", RESOLVED)?.trim() != "active") return null
        val outputs = SETTINGS.mapNotNull { run(RESOLVECTL, "--no-pager", it) }
        return if (outputs.size == SETTINGS.size) Resolvectl.parse(outputs) else null
    }

    /** Whether programs ask systemd-resolved's stub, so routing it reaches them. */
    fun stubInUse(): Boolean {
        val lines = runCatching { Files.readAllLines(resolvConf) }.getOrDefault(emptyList())
        val servers = lines.map(String::trim).filter { it.startsWith("nameserver") }.map { it.removePrefix("nameserver").trim() }
        return servers.isNotEmpty() && servers.all { it == STUB }
    }

    private fun restart(): Boolean = run(SYSTEMCTL, "restart", RESOLVED) != null

    /** The output of a fixed command, or null when it fails or runs past [COMMAND_SECONDS]; then it is ended. */
    private fun run(vararg command: String): String? {
        return runCatching {
            val output = Files.createTempFile("posato-resolved", ".out")
            try {
                val process = ProcessBuilder(*command).redirectErrorStream(true).redirectOutput(output.toFile()).start()
                process.outputStream.close()
                val finished = process.waitFor(COMMAND_SECONDS, TimeUnit.SECONDS)
                if (!finished) process.destroyForcibly()
                if (finished && process.exitValue() == 0) Files.readString(output) else null
            } finally {
                Files.deleteIfExists(output)
            }
        }.getOrNull()
    }

    private companion object {
        const val RESOLVECTL = "/usr/bin/resolvectl"
        const val SYSTEMCTL = "/usr/bin/systemctl"
        const val RESOLVED = "systemd-resolved"
        const val STUB = "127.0.0.53"
        const val COMMAND_SECONDS = 10L
        val SETTINGS = listOf("dns", "domain", "default-route", "dnsovertls", "dnssec")
    }
}
