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
    private val dropIn: Path = Paths.get("/run/systemd/resolved.conf.d/posato.conf"),
    private val resolvConf: Path = Paths.get("/etc/resolv.conf"),
) {
    val installed: Boolean
        get() = Files.exists(dropIn)

    /** The global `DNS=` list is reset, so no server of the person's own configuration races the resolver. */
    fun install() {
        writeAtomically(dropIn, "[Resolve]\nDNS=\nDNS=${Resolvectl.OWN_ADDRESS}\nDomains=~.\n", "rw-r--r--")
        restart()
    }

    /** Removes the drop-in, and restarts systemd-resolved only when it was there. */
    fun remove() {
        if (Files.deleteIfExists(dropIn)) restart()
    }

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

    private fun restart() {
        run(SYSTEMCTL, "restart", RESOLVED)
    }

    private fun run(vararg command: String): String? {
        return runCatching {
            val process = ProcessBuilder(*command).redirectErrorStream(true).start()
            process.outputStream.close()
            val output = process.inputStream.bufferedReader().readText()
            if (process.waitFor(COMMAND_SECONDS, TimeUnit.SECONDS) && process.exitValue() == 0) output else null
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
