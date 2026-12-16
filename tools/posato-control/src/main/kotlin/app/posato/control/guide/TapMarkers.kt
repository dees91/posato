package app.posato.control.guide

import app.posato.control.core.ControlException
import app.posato.control.core.ControlJson
import app.posato.control.core.ErrorCode
import app.posato.control.core.Target
import app.posato.control.model.Frame
import app.posato.control.model.Roles
import app.posato.control.model.SnapshotNode
import kotlinx.serialization.Serializable
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A rectangle in image pixels. */
@Serializable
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

                Target.LINUX -> {
                    CaptureGeometry(0.0, 0.0, 1.0, visiblePart(window, imageWidth, imageHeight))
                }

                Target.WINDOWS -> {
                    CaptureGeometry(0.0, 0.0, 1.0, visiblePart(withoutHiddenBorder(window), imageWidth, imageHeight))
                }
            }
        }

        /**
         * A maximized Windows window has an invisible resize border around all four edges: it starts at the negative of the
         * border's width on both axes, and its bottom border lies under the taskbar, inside the screen.
         */
        private fun withoutHiddenBorder(window: Frame): Frame {
            val border = -window.x
            if (border <= 0 || window.y != window.x) return window
            return Frame(0.0, 0.0, window.w - 2 * border, window.h - 2 * border)
        }

        /** The part of [window] the screen shows. */
        private fun visiblePart(
            window: Frame,
            imageWidth: Int,
            imageHeight: Int,
        ): PixelRect {
            val left = max(window.x.roundToInt(), 0)
            val top = max(window.y.roundToInt(), 0)
            val right = min((window.x + window.w).roundToInt(), imageWidth)
            val bottom = min((window.y + window.h).roundToInt(), imageHeight)
            if (right <= left || bottom <= top) {
                throw ControlException(
                    ErrorCode.PRECONDITION_NOT_MET,
                    "Posato's window lies outside the captured $imageWidth by $imageHeight screen.",
                    "Check the window with `screenshot` and `snapshot`.",
                )
            }
            return PixelRect(left, top, right - left, bottom - top)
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

/** One marker placed on a capture: the element's rectangle, the number on its badge, and its shape. */
@Serializable
data class PlacedMarker(
    val number: Int,
    val rect: PixelRect,
    val shape: MarkerShape,
)

/**
 * Refuses a marker whose element the final image of [width] by [height] pixels does not show: an accessibility tree also
 * lists controls scrolled out of view, and their badge would be drawn at the image's edge, beside another control. A
 * control cut by the edge still counts while its center is shown.
 */
internal fun requireVisible(
    marker: PlacedMarker,
    width: Int,
    height: Int,
    screen: String,
) {
    val rect = marker.rect
    val centerShown = rect.x + rect.w / 2 in 0 until width && rect.y + rect.h / 2 in 0 until height
    if (rect.w > 0 && rect.h > 0 && centerShown) return
    throw ControlException(
        ErrorCode.ELEMENT_NOT_FOUND,
        "Screen $screen: the element of marker ${marker.number} is not visible in the capture; it lies at x=${rect.x}, y=${rect.y}, " +
            "${rect.w} by ${rect.h}, and the image is $width by $height pixels.",
        "The screen's reach must end with the control in view, for example with a scroll step.",
    )
}

/**
 * The markers of a capture that a macOS guest leaves for the host to draw, in `<screen>.markers.json` beside the image:
 * the guest's JDK, shared from the host, cannot load the font library that draws the badges' numbers.
 */
@Serializable
data class PendingMarkers(
    val markerUnit: Double,
    val markers: List<PlacedMarker>,
) {
    companion object {
        const val SUFFIX = ".markers.json"

        /** Draws every pending capture under [directory] in place and removes its marker file. */
        fun drawAll(directory: Path) {
            if (!Files.isDirectory(directory)) return
            val pending = Files.walk(directory).use { paths -> paths.filter { it.fileName.toString().endsWith(SUFFIX) }.toList() }
            pending.forEach { file ->
                val image = file.resolveSibling(file.fileName.toString().removeSuffix(SUFFIX) + ".png")
                val sheet = ControlJson.lenient.decodeFromString(serializer(), Files.readString(file))
                val source = ImageIO.read(image.toFile()) ?: throw ControlException(ErrorCode.COMMAND_FAILED, "$image is not a readable image.")
                ImageIO.write(TapMarkers.draw(source, sheet.markers, sheet.markerUnit), "png", image.toFile())
                Files.delete(file)
            }
        }
    }
}

/**
 * Draws the numbered tap markers of one screen: a ring around each element and a badge with its number on the ring's
 * top left corner; a swipe adds an arrow across the element in the swipe's direction.
 */
object TapMarkers {
    /** The brand board's Clay, which stands out on both of Posato's green themes, as `DESIGN.md` sets in "Help and what's new". */
    private val MARKER = Color(0xA5, 0x4B, 0x35)
    private val HALO = Color(0xFF, 0xFF, 0xFF, 0xE6)

    fun crop(
        image: BufferedImage,
        rect: PixelRect?,
    ): BufferedImage {
        val area = rect ?: return image
        return image.getSubimage(area.x, area.y, area.w, area.h)
    }

    /** Returns a copy of [image] with [markers] drawn on it. */
    fun draw(
        image: BufferedImage,
        markers: List<PlacedMarker>,
        markerUnit: Double,
    ): BufferedImage {
        val out = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        val graphics = out.createGraphics()
        try {
            graphics.drawImage(image, 0, 0, null)
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            val unit = max(markerUnit, 1.0)
            graphics.font = Font(Font.SANS_SERIF, Font.BOLD, (BADGE_DIAMETER * unit * FONT_RATIO).roundToInt())
            markers.forEach { marker ->
                val ring = ring(marker.rect, unit)
                outlined(graphics, unit) { graphics.draw(ring) }
                if (marker.shape == MarkerShape.SWIPE_LEFT) outlined(graphics, unit) { graphics.draw(leftArrow(marker.rect, unit)) }
                badge(graphics, out, ring, marker.number, unit)
            }
        } finally {
            graphics.dispose()
        }
        return out
    }

    private fun ring(
        rect: PixelRect,
        unit: Double,
    ): RoundRectangle2D = RoundRectangle2D.Double(
        rect.x - PADDING * unit,
        rect.y - PADDING * unit,
        rect.w + 2 * PADDING * unit,
        rect.h + 2 * PADDING * unit,
        CORNER * unit,
        CORNER * unit,
    )

    /** A horizontal arrow from the element's right part to its left part, with its head on the left. */
    private fun leftArrow(
        rect: PixelRect,
        unit: Double,
    ): Path2D {
        val y = rect.y + rect.h / 2.0
        val head = ARROW_HEAD * unit
        val from = rect.x + rect.w * ARROW_FROM
        val to = rect.x + rect.w * ARROW_TO
        return Path2D.Double().apply {
            moveTo(from, y)
            lineTo(to, y)
            moveTo(to + head, y - head)
            lineTo(to, y)
            lineTo(to + head, y + head)
        }
    }

    /** Draws [shape] in the marker colour over a white edge, so it stays visible on light and dark screens. */
    private fun outlined(
        graphics: Graphics2D,
        unit: Double,
        shape: () -> Unit,
    ) {
        val width = (RING_WIDTH * unit).toFloat()
        graphics.stroke = BasicStroke(width + 2 * HALO_WIDTH * unit.toFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        graphics.color = HALO
        shape()
        graphics.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        graphics.color = MARKER
        shape()
    }

    /** The numbered badge on the ring's top left corner, kept inside the image. */
    private fun badge(
        graphics: Graphics2D,
        image: BufferedImage,
        ring: RoundRectangle2D,
        number: Int,
        unit: Double,
    ) {
        val diameter = BADGE_DIAMETER * unit
        val centerX = ring.x.coerceIn(diameter / 2, image.width - diameter / 2)
        val centerY = ring.y.coerceIn(diameter / 2, image.height - diameter / 2)
        val halo = diameter + 4 * HALO_WIDTH * unit
        graphics.color = HALO
        graphics.fill(Ellipse2D.Double(centerX - halo / 2, centerY - halo / 2, halo, halo))
        graphics.color = MARKER
        graphics.fill(Ellipse2D.Double(centerX - diameter / 2, centerY - diameter / 2, diameter, diameter))
        val label = number.toString()
        val metrics = graphics.fontMetrics
        graphics.color = Color.WHITE
        graphics.drawString(
            label,
            (centerX - metrics.stringWidth(label) / 2.0).toFloat(),
            (centerY + (metrics.ascent - metrics.descent) / 2.0).toFloat(),
        )
    }

    private const val RING_WIDTH = 3.0f
    private const val HALO_WIDTH = 1.0f
    private const val PADDING = 4.0
    private const val CORNER = 12.0
    private const val BADGE_DIAMETER = 24.0
    private const val FONT_RATIO = 0.62
    private const val ARROW_HEAD = 8.0
    private const val ARROW_FROM = 0.85
    private const val ARROW_TO = 0.35
}
