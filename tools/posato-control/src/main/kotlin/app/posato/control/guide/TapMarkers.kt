package app.posato.control.guide

import app.posato.control.core.Target
import app.posato.control.model.Frame
import app.posato.control.model.Roles
import app.posato.control.model.SnapshotNode
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A rectangle in image pixels. */
data class PixelRect(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
)

/**
 * Where a capture sits in the accessibility tree's coordinates: the tree point at the image's top left corner and how
 * many image pixels one tree unit covers. [crop] is the part of the image to keep, in image pixels.
 */
data class CaptureGeometry(
    val originX: Double,
    val originY: Double,
    val scale: Double,
    val crop: PixelRect? = null,
    /** Image pixels per point of marker size, so a marker looks the same size on a dense phone screen and in a guest. */
    val markerUnit: Double = scale,
) {
    /** [frame] in the pixels of the image after [crop]. */
    fun toPixels(frame: Frame): PixelRect {
        val left = ((frame.x - originX) * scale).roundToInt() - (crop?.x ?: 0)
        val top = ((frame.y - originY) * scale).roundToInt() - (crop?.y ?: 0)
        return PixelRect(left, top, (frame.w * scale).roundToInt(), (frame.h * scale).roundToInt())
    }

    companion object {
        /**
         * The macOS driver captures Posato's window alone, so the image starts at the window's frame. The phones capture
         * the whole screen, which the application's frame fills. The Linux and Windows guests capture their whole screen
         * at one pixel per tree unit, and the guide keeps only Posato's window.
         */
        fun of(
            target: Target,
            root: SnapshotNode,
            imageWidth: Int,
            imageHeight: Int,
        ): CaptureGeometry {
            val window = windowFrame(root)
            return when (target) {
                Target.DESKTOP -> {
                    CaptureGeometry(window.x, window.y, ratio(imageWidth, window.w))
                }

                // The iOS tree is in points from the screen's corner, and the application fills the screen.
                Target.SIMULATOR, Target.DEVICE -> {
                    CaptureGeometry(0.0, 0.0, ratio(imageWidth, root.frame.x + root.frame.w))
                }

                // Android's tree is in screen pixels, also for a dialog, whose window is the tree's root. A phone is
                // about 410 dp wide, which sets the marker size.
                Target.ANDROID -> {
                    CaptureGeometry(0.0, 0.0, 1.0, markerUnit = imageWidth / PHONE_WIDTH_DP)
                }

                Target.LINUX, Target.WINDOWS -> {
                    val left = window.x.roundToInt().coerceIn(0, imageWidth - 1)
                    val top = window.y.roundToInt().coerceIn(0, imageHeight - 1)
                    val crop = PixelRect(left, top, min(window.w.roundToInt(), imageWidth - left), min(window.h.roundToInt(), imageHeight - top))
                    CaptureGeometry(0.0, 0.0, 1.0, crop.takeIf { it.w > 0 && it.h > 0 })
                }
            }
        }

        /** The first window in the tree, or the root's frame when the tree names none. */
        private fun windowFrame(root: SnapshotNode): Frame = root
            .flatten().firstOrNull { it.role == Roles.WINDOW && it.frame.w > 0 }?.frame ?: root.frame

        private const val PHONE_WIDTH_DP = 410.0

        private fun ratio(
            pixels: Int,
            units: Double,
        ): Double = if (units > 0) pixels / units else 1.0
    }
}

/** Draws the numbered tap markers of one screen: a ring around each element and a badge with its number. */
object TapMarkers {
    /** The brand board's Clay, which stands out on both of Posato's green themes. A placeholder until `DESIGN.md` sets a style. */
    private val MARKER = Color(0xA5, 0x4B, 0x35)
    private val HALO = Color(0xFF, 0xFF, 0xFF, 0xE6)

    fun crop(
        image: BufferedImage,
        rect: PixelRect?,
    ): BufferedImage {
        val area = rect ?: return image
        return image.getSubimage(area.x, area.y, area.w, area.h)
    }

    /** Returns a copy of [image] with a marker numbered 1, 2, ... on each rectangle in [targets], in that order. */
    fun draw(
        image: BufferedImage,
        targets: List<PixelRect>,
        markerUnit: Double,
    ): BufferedImage {
        val out = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        val graphics = out.createGraphics()
        try {
            graphics.drawImage(image, 0, 0, null)
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            val unit = max(markerUnit, 1.0)
            val stroke = (RING_WIDTH * unit).toFloat()
            val padding = PADDING * unit
            val diameter = BADGE_DIAMETER * unit
            graphics.font = Font(Font.SANS_SERIF, Font.BOLD, (diameter * FONT_RATIO).roundToInt())
            targets.forEachIndexed { index, rect ->
                val ring = RoundRectangle2D.Double(
                    rect.x - padding,
                    rect.y - padding,
                    rect.w + 2 * padding,
                    rect.h + 2 * padding,
                    CORNER * unit,
                    CORNER * unit,
                )
                graphics.stroke = BasicStroke(stroke + 2 * HALO_WIDTH * unit.toFloat())
                graphics.color = HALO
                graphics.draw(ring)
                graphics.stroke = BasicStroke(stroke)
                graphics.color = MARKER
                graphics.draw(ring)
                // The badge sits on the ring's top left corner, kept inside the image.
                val centerX = (ring.x).coerceIn(diameter / 2, out.width - diameter / 2)
                val centerY = (ring.y).coerceIn(diameter / 2, out.height - diameter / 2)
                val halo = diameter + 2 * HALO_WIDTH * unit * 2
                graphics.color = HALO
                graphics.fill(Ellipse2D.Double(centerX - halo / 2, centerY - halo / 2, halo, halo))
                graphics.color = MARKER
                graphics.fill(Ellipse2D.Double(centerX - diameter / 2, centerY - diameter / 2, diameter, diameter))
                val label = (index + 1).toString()
                val metrics = graphics.fontMetrics
                graphics.color = Color.WHITE
                graphics.drawString(
                    label,
                    (centerX - metrics.stringWidth(label) / 2.0).toFloat(),
                    (centerY + (metrics.ascent - metrics.descent) / 2.0).toFloat(),
                )
            }
        } finally {
            graphics.dispose()
        }
        return out
    }

    private const val RING_WIDTH = 3.0f
    private const val HALO_WIDTH = 1.0f
    private const val PADDING = 4.0
    private const val CORNER = 12.0
    private const val BADGE_DIAMETER = 24.0
    private const val FONT_RATIO = 0.62
}
