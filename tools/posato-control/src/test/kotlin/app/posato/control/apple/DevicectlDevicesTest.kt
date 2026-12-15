package app.posato.control.apple

import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DevicectlDevicesTest {
    private fun result(vararg devices: String) = ControlJson.lenient.parseToJsonElement("""{"devices":[${devices.joinToString(",")}]}""").jsonObject

    private fun device(
        identifier: String,
        pairing: String,
        transport: String?,
        tunnel: String,
        hardwareUdid: String = "HW-$identifier",
        name: String = "Test iPhone $identifier",
    ): String {
        val transportField = transport?.let { "\"transportType\":\"$it\"," } ?: ""
        return """
            {"identifier":"$identifier",
             "deviceProperties":{"name":"$name","osVersionNumber":"26.0","developerModeStatus":"enabled"},
             "hardwareProperties":{"marketingName":"iPhone","udid":"$hardwareUdid"},
             "connectionProperties":{"pairingState":"$pairing",$transportField"tunnelState":"$tunnel"}}
            """.trimIndent()
    }

    @Test
    fun `a wired paired device with an idle tunnel is listed as not connected and is the one to wake`() {
        val devices = parseDevices(result(device("A", "paired", "wired", "disconnected")))

        assertEquals(1, devices.size)
        assertFalse(devices.single().connected)
        assertTrue(devices.single().paired)
        assertEquals(listOf("A"), idleWiredDevices(devices).map { it.udid })
    }

    @Test
    fun `a booted simulator that Xcode 27 lists among the devices is not a device`() {
        val simulator =
            """
            {"identifier":"SIM",
             "deviceProperties":{"name":"iPhone 17","osVersionNumber":"27.0"},
             "hardwareProperties":{"marketingName":"iPhone 17","reality":"simulated"},
             "connectionProperties":{"pairingState":"paired","transportType":"sameMachine","tunnelState":"connected"}}
            """.trimIndent()

        val devices = parseDevices(result(simulator, device("PHONE", "paired", "localNetwork", "disconnected")))

        assertEquals(listOf("PHONE"), devices.map { it.udid })
    }

    @Test
    fun `a connected device needs no wake`() {
        val devices = parseDevices(result(device("A", "paired", "wired", "connected")))

        assertTrue(devices.single().connected)
        assertTrue(idleWiredDevices(devices).isEmpty())
    }

    @Test
    fun `only paired devices on a cable are woken`() {
        val devices = parseDevices(
            result(
                device("wireless", "paired", "localNetwork", "disconnected"),
                device("unpaired", "unpaired", "wired", "disconnected"),
                device("unknown-transport", "paired", null, "disconnected"),
                device("cable", "paired", "wired", "disconnected"),
            ),
        )

        assertEquals(listOf("cable"), idleWiredDevices(devices).map { it.udid })
    }

    /**
     * devicectl omits `transportType` for a paired iPhone that is unplugged or switched off, and reports
     * `localNetwork` for one it reaches over Wi-Fi only; only the second may be named network-only.
     */
    @Test
    fun `given a paired device without a transport when naming network-only devices then only a local network one counts`() {
        val devices = parseDevices(
            result(
                device("unplugged", "paired", null, "disconnected"),
                device("wireless", "paired", "localNetwork", "disconnected"),
            ),
        )

        assertEquals(listOf("wireless"), networkOnlyDevices(devices).map { it.udid })
    }

    /**
     * Two wired phones: the test iPhone and another one. `doctor -t device --udid <id>` must check the named phone,
     * not the first connected one, and the hardware UDID that `machine-ledger` and pymobiledevice3 use must name the
     * same phone as its CoreDevice identifier (retro of 2026-12-07).
     */
    @Test
    fun `given two connected phones when selecting by CoreDevice id or hardware UDID then the named phone is chosen`() {
        val devices = parseDevices(
            result(
                device("OTHER", "paired", "wired", "connected"),
                device("TEST", "paired", "wired", "connected", hardwareUdid = "00008110-TEST"),
            ),
        )

        assertEquals("TEST", selectDevice("TEST", devices)?.udid)
        assertEquals("TEST", selectDevice("00008110-TEST", devices)?.udid)
        assertEquals("00008110-TEST", selectDevice("TEST", devices)?.hardwareUdid)
        assertEquals("OTHER", selectDevice(null, devices)?.udid)
    }

    /**
     * `flow icloud` refuses when the name matches more than one phone, since a removal on the first match could reach
     * the maintainer's own. Two phones of one name cannot be arranged on the approved devices, so this is not an E2E.
     */
    @Test
    fun `given two phones of one name when choosing the only phone then the name is refused and a UDID is not`() {
        val devices = parseDevices(
            result(
                device("OTHER", "paired", "wired", "connected", name = "iPhone"),
                device("TEST", "paired", "wired", "connected", hardwareUdid = "00008110-TEST", name = "iPhone"),
            ),
        )

        val refusal = assertFailsWith<ControlException> { onlyDevice("iPhone", devices) }

        assertEquals(ErrorCode.PRECONDITION_NOT_MET, refusal.code)
        assertEquals("TEST", onlyDevice("TEST", devices).udid)
        assertEquals("TEST", onlyDevice("00008110-TEST", devices).udid)
    }

    /** The backend lists the phones again, so `flow icloud` hands it the chosen phone's identifier, never its name. */
    @Test
    fun `given a phone of the same name that appears after the choice when selecting again then the chosen phone stays`() {
        val test = device("TEST", "paired", "wired", "connected", name = "iPhone")
        val other = device("OTHER", "paired", "wired", "connected", name = "iPhone")

        val chosen = onlyDevice("iPhone", parseDevices(result(test)))

        assertEquals("TEST", selectDevice(chosen.udid, parseDevices(result(other, test)))?.udid)
    }

    @Test
    fun `given a udid that names no paired phone when doctor checks the connection then it fails naming that udid`() {
        val devices = parseDevices(result(device("OTHER", "paired", "wired", "connected")))

        val check = deviceConnectionCheck("MISSING", devices)

        assertFalse(check.ok)
        assertTrue(check.detail.contains("MISSING"))
    }
}
