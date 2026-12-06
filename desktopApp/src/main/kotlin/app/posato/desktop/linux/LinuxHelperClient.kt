package app.posato.desktop.linux

import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** One line to the root service of ADR 0010 and its one-line answer, or null when the service is not there. */
internal class LinuxHelperClient(
    private val socket: Path = Paths.get("/run/posato/helper.sock"),
) {
    /** Whether the service answers; a socket file left by a stopped service does not count. */
    fun installed(): Boolean {
        return send("status")?.startsWith("ok") == true
    }

    /** Whether a service socket exists, answering or not; a missing one means nothing is installed to hold a pause. */
    fun present(): Boolean {
        return Files.exists(socket)
    }

    /** Sends one line; a service that does not answer within the timeout counts as not answering. */
    fun send(request: String): String? {
        if (!Files.exists(socket)) return null
        return try {
            SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                val deadline = timeouts.schedule({ closeQuietly(channel) }, TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
                channel.connect(UnixDomainSocketAddress.of(socket))
                channel.write(ByteBuffer.wrap("$request\n".toByteArray(StandardCharsets.UTF_8)))
                val buffer = ByteBuffer.allocate(RESPONSE_BYTES)
                var open = true
                while (open && buffer.hasRemaining() && '\n'.code.toByte() !in buffer.array().copyOf(buffer.position())) {
                    open = channel.read(buffer) >= 0
                }
                deadline.cancel(false)
                String(buffer.array(), 0, buffer.position(), StandardCharsets.UTF_8).substringBefore('\n')
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun closeQuietly(channel: SocketChannel) {
        try {
            channel.close()
        } catch (_: IOException) {
            return
        }
    }

    private companion object {
        const val RESPONSE_BYTES = 4_096
        const val TIMEOUT_MILLIS = 5_000L
        val timeouts: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { task ->
            Thread(task, "posato-helper-timeout").apply { isDaemon = true }
        }
    }
}

/**
 * Installs the service once through `pkexec`, which asks for the administrator password in the desktop's own dialog.
 * The setup script ships root-owned in the package beside the application.
 */
internal class LinuxHelperInstaller(
    private val client: LinuxHelperClient,
) {
    /** Whether the service is installed and answers. */
    fun installed(): Boolean = client.installed()

    fun install(): Boolean {
        return installResult() == LinuxInstallResult.INSTALLED
    }

    /** pkexec exits 126 when the password dialog is dismissed and 127 when authorization is refused. */
    fun installResult(): LinuxInstallResult {
        if (client.installed()) return LinuxInstallResult.INSTALLED
        val setup = setupScript() ?: return LinuxInstallResult.FAILED
        val user = System.getProperty("user.name").orEmpty()
        if (!user.matches(Regex("[a-z_][a-z0-9_-]{0,31}"))) return LinuxInstallResult.FAILED
        return try {
            val process = ProcessBuilder("pkexec", "/bin/sh", setup.toString(), user).redirectErrorStream(true).start()
            process.inputStream.readAllBytes()
            when (process.waitFor()) {
                0 -> if (waitForSocket()) LinuxInstallResult.INSTALLED else LinuxInstallResult.FAILED
                PKEXEC_DISMISSED, PKEXEC_NOT_AUTHORIZED -> LinuxInstallResult.DENIED
                else -> LinuxInstallResult.FAILED
            }
        } catch (_: IOException) {
            LinuxInstallResult.FAILED
        }
    }

    private fun waitForSocket(): Boolean {
        repeat(SOCKET_WAITS) {
            if (client.installed()) return true
            Thread.sleep(SOCKET_WAIT_MILLIS)
        }
        return client.installed()
    }

    private fun setupScript(): Path? {
        val launcher = System.getProperty("jpackage.app-path") ?: return null
        val script = Paths.get(launcher).parent.parent.resolve("lib/app/posato-helper-setup")
        return script.takeIf { Files.isRegularFile(it) }
    }

    private companion object {
        const val SOCKET_WAITS = 50
        const val SOCKET_WAIT_MILLIS = 200L
    }
}

internal enum class LinuxInstallResult { INSTALLED, DENIED, FAILED }

private const val PKEXEC_DISMISSED = 126
private const val PKEXEC_NOT_AUTHORIZED = 127
