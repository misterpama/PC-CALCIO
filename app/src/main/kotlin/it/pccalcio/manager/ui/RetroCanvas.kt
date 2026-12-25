package it.pccalcio.manager.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONArray

internal const val BLACK = Color.BLACK
internal const val WHITE = Color.WHITE
internal const val WORKSPACE = 0xFFA2A2A2.toInt()
internal const val SHADOW = 0xFF717171.toInt()
internal const val PAPER = 0xFFCFCFCF.toInt()
internal const val BLUE = 0xFF00457D.toInt()
internal const val SKY = 0xFF6996BE.toInt()
internal const val PALE = 0xFFAEBED3.toInt()
internal const val GREEN = 0xFF8BAA1C.toInt()
internal const val YELLOW = 0xFFFFE320.toInt()
internal const val RED = 0xFFEF2000.toInt()

internal data class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right get() = x + w
    val bottom get() = y + h
    internal fun contains(px: Float, py: Float) = px >= x && px < right && py >= y && py < bottom
    internal fun inset(amount: Int) = Box(x + amount, y + amount, w - 2 * amount, h - 2 * amount)
    internal fun rect() = RectF(x.toFloat(), y.toFloat(), right.toFloat(), bottom.toFloat())
}

internal fun JSONArray.box() = Box(getInt(0), getInt(1), getInt(2), getInt(3))

internal class LogicalArt(assets: ManagerVisualAssets, id: String) {
    private val layout = assets.layout(id)
    private val rectangles = layout.getJSONObject("rectangles")
    private val hitboxes = layout.getJSONObject("hitboxes")
    fun box(id: String) = rectangles.getJSONArray(id).box()
    fun hit(id: String) = hitboxes.optJSONArray(id)?.box() ?: box(id)
}

internal data class Target(
    val box: Box,
    val activate: (() -> Unit)? = null,
    val drag: ((Float, Float) -> Unit)? = null,
)

internal enum class Align { LEFT, CENTER, RIGHT }

internal class RetroCanvas(
    private val canvas: Canvas,
    private val assets: ManagerVisualAssets,
    private val fonts: ManagerType,
    private val footballIcon: Drawable,
    private val shape: Paint,
    private val ink: TextPaint,
    private val sprite: Paint,
    private val stipple: (Int) -> Shader,
    val targets: MutableList<Target>,
    private val pressed: Box?,
) {
    init {
        shape.isFilterBitmap = false
    }

    fun fill(b: Box, color: Int) {
        shape.color = color
        canvas.drawRect(b.x.toFloat(), b.y.toFloat(), b.right.toFloat(), b.bottom.toFloat(), shape)
    }

    fun frame(b: Box, color: Int, outline: Int = BLACK) {
        fill(b, outline)
        fill(b.inset(1), color)
    }

    fun oval(b: Box, color: Int) {
        shape.color = color
        canvas.drawOval(b.rect(), shape)
    }

    fun shade(b: Box, color: Int, alternatePhase: Boolean = false) {
        shape.shader = stipple(color)
        if (alternatePhase) savedClip(b) {
            val saved = canvas.save()
            canvas.translate(1f, 0f)
            fill(b.copy(x = b.x - 1), WHITE)
            canvas.restoreToCount(saved)
        } else fill(b, WHITE)
        shape.shader = null
    }

    fun checker(b: Box, background: Int, foreground: Int) {
        fill(b, background)
        shade(b, foreground)
    }

    fun savedClip(box: Box, draw: () -> Unit) {
        val saved = canvas.save()
        canvas.clipRect(box.rect())
        draw()
        canvas.restoreToCount(saved)
    }

    fun savedClip(path: Path, draw: () -> Unit) {
        val saved = canvas.save()
        canvas.clipPath(path)
        draw()
        canvas.restoreToCount(saved)
    }

    fun fillPath(path: Path, color: Int) {
        shape.color = color
        canvas.drawPath(path, shape)
    }

    fun image(id: String, box: Box) = bitmap(assets.image(id), box)

    fun crest(clubId: Int, box: Box) {
        val image = assets.image("club.badge.${clubId.toString().padStart(2, '0')}")
        val scale = minOf(box.w.toFloat() / image.width, box.h.toFloat() / image.height)
        val width = image.width * scale
        val height = image.height * scale
        val x = box.x + (box.w - width) / 2
        val y = box.y + (box.h - height) / 2
        canvas.drawBitmap(image, null, RectF(x, y, x + width, y + height), sprite)
    }

    fun bitmap(image: Bitmap, box: Box) {
        canvas.drawBitmap(image, null, box.rect(), sprite)
    }

    fun football(box: Box) {
        val diameter = minOf(box.w, box.h)
        drawable(footballIcon, Box(box.x + (box.w - diameter) / 2, box.y + (box.h - diameter) / 2, diameter, diameter))
    }

    fun drawable(image: Drawable, box: Box, mirrored: Boolean = false) {
        image.setBounds(box.x, box.y, box.right, box.bottom)
        val saved = canvas.save()
        if (mirrored) canvas.scale(-1f, 1f, box.x + box.w / 2f, 0f)
        image.draw(canvas)
        canvas.restoreToCount(saved)
    }

    fun polygon(color: Int, vararg points: Pair<Int, Int>, outline: Int? = null) {
        val path = Path().apply {
            moveTo(points.first().first.toFloat(), points.first().second.toFloat())
            points.drop(1).forEach { (x, y) -> lineTo(x.toFloat(), y.toFloat()) }
            close()
        }
        shape.color = color
        canvas.drawPath(path, shape)
        outline?.let {
            shape.color = it
            shape.style = Paint.Style.STROKE
            shape.strokeWidth = 1f
            canvas.drawPath(path, shape)
            shape.style = Paint.Style.FILL
        }
    }

    fun line(x1: Int, y1: Int, x2: Int, y2: Int, color: Int) {
        shape.color = color
        shape.strokeWidth = 1f
        canvas.drawLine(x1 + 0.5f, y1 + 0.5f, x2 + 0.5f, y2 + 0.5f, shape)
    }

    fun text(
        value: String, b: Box, size: Int, color: Int = WHITE, align: Align = Align.LEFT,
        bold: Boolean = false, shadow: Int? = null, face: Face = if (bold) Face.LABEL else Face.COPY,
        ellipsize: Boolean = false, outline: Int? = null,
        scaleX: Float = 1f, emphasis: IntRange? = null, emphasisColor: Int = RED,
    ) {
        ink.textSize = size.toFloat()
        ink.typeface = fonts[face]
        ink.textScaleX = scaleX
        val display = if (ellipsize) TextUtils.ellipsize(value, ink, b.w.toFloat(), TextUtils.TruncateAt.END).toString()
            else value
        val width = ink.measureText(display)
        val x = when (align) {
            Align.LEFT -> b.x.toFloat()
            Align.CENTER -> b.x + (b.w - width).coerceAtLeast(0f) / 2
            Align.RIGHT -> (b.right - width).coerceAtLeast(b.x.toFloat())
        }
        val metrics = ink.fontMetrics
        val baseline = b.y + (b.h - metrics.ascent - metrics.descent) / 2
        savedClip(b) {
            shadow?.let {
                ink.color = it
                canvas.drawText(display, x + 1, baseline + 1, ink)
            }
            outline?.let {
                ink.color = it
                ink.style = Paint.Style.STROKE
                ink.strokeWidth = 2f
                canvas.drawText(display, x, baseline, ink)
                ink.style = Paint.Style.FILL
            }
            ink.color = color
            canvas.drawText(display, x, baseline, ink)
            emphasis?.takeIf { it.first in display.indices && it.last in display.indices }?.let { range ->
                ink.color = emphasisColor
                canvas.drawText(display, range.first, range.last + 1,
                    x + ink.measureText(display, 0, range.first), baseline, ink)
            }
        }
        ink.textScaleX = 1f
    }

    fun digits(value: String, b: Box, profile: String = "font.display.number", color: Int = WHITE) {
        val font = assets.font(profile)
        val advance = font.advance(value)
        savedClip(b) {
            font.draw(canvas, value, b.x + (b.w - advance).coerceAtLeast(0f) / 2, b.bottom - 1f, color)
        }
    }

    fun target(box: Box, click: () -> Unit) {
        targets += Target(box, activate = click)
    }

    fun isPressed(box: Box) = box == pressed

    fun drag(box: Box, onRelease: (Float, Float) -> Unit) {
        targets += Target(box, drag = onRelease)
    }

    fun bevel(b: Box, color: Int = PAPER) {
        fill(Box(b.x + 2, b.y + 2, b.w, b.h), SHADOW)
        frame(b, color)
        fill(Box(b.x + 1, b.y + 1, b.w - 2, 1), WHITE)
        fill(Box(b.x + 1, b.y + 1, 1, b.h - 2), WHITE)
        fill(Box(b.x + 2, b.bottom - 2, b.w - 3, 1), SHADOW)
        fill(Box(b.right - 2, b.y + 2, 1, b.h - 3), SHADOW)
    }

    fun button(
        b: Box, text: String, enabled: Boolean = true, color: Int = PAPER, hit: Box = b,
        icon: String? = null, accentInitial: Boolean = false, stippleColor: Int? = null, click: () -> Unit,
    ) {
        val down = enabled && hit == pressed
        if (down) frame(b, 0xFFABABAB.toInt()) else bevel(b, color)
        stippleColor?.let { shade(b.inset(2), it) }
        icon?.let { image(it, Box(b.x + 4, b.y + (b.h - 19) / 2, 19, 19)) }
        if (!enabled && !accentInitial) shade(b.inset(2), WORKSPACE)
        val caption = if (icon == null) b.inset(2) else Box(b.x + 23, b.y + 2, b.w - 25, b.h - 4)
        text(text, caption, 12, if (enabled || accentInitial) BLACK else SHADOW, Align.CENTER, bold = true,
            emphasis = (0..0).takeIf { accentInitial })
        if (enabled) target(hit, click) else if (accentInitial) shade(b.inset(1), SHADOW)
    }

    fun spriteControl(
        b: Box, hit: Box, normal: String, alternate: String, label: String, caption: Box,
        enabled: Boolean = true, accentInitial: Boolean = false, maskDisabled: Boolean = true, click: () -> Unit,
    ) {
        image(if (enabled && hit == pressed) alternate else normal, b)
        text(label, caption, 14, BLACK, Align.CENTER, face = Face.LABEL, emphasis = (0..0).takeIf { accentInitial })
        if (enabled) target(hit, click) else if (maskDisabled) shade(b.inset(1), SHADOW)
    }

    fun dialogAction(b: Box, caption: String, primary: Boolean = false, click: () -> Unit) {
        if (isPressed(b)) frame(b, WORKSPACE) else bevel(b)
        shade(b.inset(3), if (primary) WHITE else WORKSPACE)
        text(caption, b.inset(2), 13, BLACK, Align.CENTER, bold = true, emphasis = 0..0)
        target(b, click)
    }

    fun alertCopy(
        copy: String, box: Box, color: Int = BLACK, align: Align = Align.LEFT, emphasis: IntRange? = null,
    ) = text(copy, box, 12, color, align, face = Face.COPY, emphasis = emphasis)

    fun panel(b: Box, title: String) {
        fill(Box(b.x + 3, b.y + 3, b.w, b.h), SHADOW)
        frame(b, BLUE)
        val bar = Box(b.x + 2, b.y + 2, b.w - 4, 23)
        fill(bar, BLUE)
        shade(bar, 0xFF0000FF.toInt())
        text(title, bar, 17, align = Align.CENTER, face = Face.HEADING, shadow = BLACK)
    }

    fun modal(b: Box, title: String, titleScale: Float = 1.06f) {
        targets.clear()
        bevel(b)
        val bar = Box(b.x + 7, b.y + 6, b.w - 14, 17)
        frame(bar, SHADOW, WHITE)
        shade(bar, BLACK)
        text(title, bar.copy(y = bar.y + 2, h = bar.h - 2), 13, align = Align.CENTER, bold = true,
            shadow = BLACK, scaleX = titleScale, ellipsize = true)
    }

}
