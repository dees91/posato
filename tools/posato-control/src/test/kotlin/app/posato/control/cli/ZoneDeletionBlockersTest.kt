package app.posato.control.cli

import app.posato.control.core.LocalConfiguration
import app.posato.control.vm.TartVm
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `vm sync-fixture delete-zone` deletes the test Apple Account's zone, so it must refuse while any other VM could be
 * signed in to that account, yet accept the driver's own stopped golden images, the Linux and Windows ones included
 * when they use their default names. E2E cannot create a stray clone or a running golden next to the real zone
 * without risking the kept fixture.
 */
class ZoneDeletionBlockersTest {
    private val configuration = LocalConfiguration(
        mapOf("posato.vm.primaryGolden" to "posato-golden", "posato.vm.legacyGolden" to "posato-golden-13"),
        emptyMap(),
    )

    @Test
    fun `given only stopped golden images of every platform when checking then nothing blocks the deletion`() {
        val vms = listOf(
            TartVm("posato-run-primary", running = true),
            TartVm("posato-golden", running = false),
            TartVm("posato-golden-13", running = false),
            TartVm("posato-golden-linux", running = false),
            TartVm("posato-golden-linux-gnome", running = false),
            TartVm("posato-golden-windows", running = false),
        )

        assertEquals(emptyList(), zoneDeletionBlockers(vms, "posato-run-primary", configuration))
    }

    @Test
    fun `given another clone or a running golden when checking then each blocks the deletion`() {
        val vms = listOf(
            TartVm("posato-run-primary", running = true),
            TartVm("posato-run-peer", running = false),
            TartVm("posato-golden", running = true),
            TartVm("posato-golden-linux", running = false),
        )

        assertEquals(listOf("posato-run-peer", "posato-golden"), zoneDeletionBlockers(vms, "posato-run-primary", configuration))
    }
}
