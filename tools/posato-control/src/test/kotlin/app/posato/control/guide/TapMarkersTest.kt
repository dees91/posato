package app.posato.control.guide

import app.posato.control.core.ControlException
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.model.Frame
import app.posato.control.model.Roles
import app.posato.control.model.SnapshotNode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * A capture succeeds even when its image shows the wrong area or its marker points at nothing, so a guide run cannot
 * expose either by failing; both were found only by looking at recorded images (#295).
 */
class TapMarkersTest {
    @Test
    fun `given a maximized window that starts off the screen when cropping then the hidden edge is not replaced by the taskbar`() {
        val geometry = geometryOf(Frame(-8.0, -8.0, 1040.0, 736.0))

        assertEquals(PixelRect(0, 0, 1024, 728), geometry.crop)
        assertEquals(PixelRect(100, 50, 20, 10), geometry.toPixels(Frame(100.0, 50.0, 20.0, 10.0)))
    }

    @Test
    fun `given a window wholly off the screen when cropping then the capture is refused`() {
        assertFailsWith<ControlException> { geometryOf(Frame(1100.0, 10.0, 400.0, 300.0)) }
    }

    @Test
    fun `given a control scrolled below the image when marking then the screen is named and the capture is refused`() {
        val failure = assertFailsWith<ControlException> { requireVisible(markerAt(PixelRect(48, 2815, 1029, 150)), 1125, 2436, "en/session") }

        assertEquals(ErrorCode.ELEMENT_NOT_FOUND, failure.code)
        assertContains(failure.message.orEmpty(), "en/session")
    }

    @Test
    fun `given an element without an area when marking then the capture is refused`() {
        assertFailsWith<ControlException> { requireVisible(markerAt(PixelRect(10, 10, 0, 40)), 1125, 2436, "en/session") }
    }

    @Test
    fun `given a control that ends at the image's edge when marking then it is accepted`() {
        requireVisible(markerAt(PixelRect(0, 2286, 1125, 150)), 1125, 2436, "en/session")
    }

    private fun geometryOf(window: Frame): CaptureGeometry =
        CaptureGeometry.of(Target.WINDOWS, SnapshotNode(role = Roles.WINDOW, frame = window), imageWidth = 1024, imageHeight = 768)

    private fun markerAt(rect: PixelRect) = PlacedMarker(1, rect, MarkerShape.TAP)
}
