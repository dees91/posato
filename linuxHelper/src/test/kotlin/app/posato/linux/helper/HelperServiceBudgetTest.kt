package app.posato.linux.helper

import java.net.InetAddress
import java.nio.file.Files
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The service ends the connections of a closing budget window on its own tick, with the application gone, and only
 * then (TARGETS-015, ADR 0010 amendment): a regression that never ends them, or ends them at the pause end, which
 * releases the website, is not caught by a guest run that only watches the close.
 */
class HelperServiceBudgetTest {
    private val directory = Files.createTempDirectory("posato-helper-budget")
    private val paths = HelperPaths(
        socket = directory.resolve("helper.sock"),
        state = directory.resolve("state"),
        hosts = directory.resolve("hosts"),
        config = directory.resolve("helper.conf"),
    )
    private var now = AT_1000
    private val addresses = WindowAddresses()
    private val ended = mutableListOf<Set<InetAddress>>()
    private val answered = InetAddress.getByAddress(byteArrayOf(10, 0, 0, 1))

    init {
        Files.writeString(paths.hosts, "127.0.0.1 localhost\n")
    }

    @AfterTest
    fun removeDirectory() {
        directory.toFile().deleteRecursively()
    }

    private fun service() =
        HelperService(paths, Person("tester", 1_000), now = { now }, zone = { ZoneId.of("UTC") }, addresses = addresses, endConnections = ended::add)

    @Test
    fun `given a budget window open when the tick passes its close then the answered addresses are ended once`() {
        val service = service()
        apply(service, "example.com=$AT_1010:1:1;$AT_1100:0:0")
        addresses.remember("www.example.com", listOf(answered))

        now = AT_1010 - 1
        service.tick()
        assertEquals(emptyList(), ended)

        now = AT_1010
        service.tick()
        service.tick()
        assertEquals(listOf(setOf(answered)), ended)
    }

    @Test
    fun `given a budget window open to the request end when the pause ends then no connection is ended`() {
        val service = service()
        apply(service, "example.com=$AT_1100:1:1")
        addresses.remember("example.com", listOf(answered))

        now = AT_1100
        service.tick()

        assertEquals(emptyList(), ended)
    }

    private fun apply(
        service: HelperService,
        plans: String,
    ) {
        assertEquals("ok", service.handle(HelperRequest.parse("apply\tsession-1\t$AT_1100\texample.com,example.org\t\t$plans")!!))
    }

    private companion object {
        const val MINUTE = 60_000L
        const val AT_1000 = 1_793_613_600_000L
        const val AT_1010 = AT_1000 + 10 * MINUTE
        const val AT_1100 = AT_1000 + 60 * MINUTE
    }
}
