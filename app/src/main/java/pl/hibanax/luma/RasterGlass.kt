package pl.hibanax.luma

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.math.*

/** Shared reduced texture for Android 12. Pixels never leave this wallpaper's lifetime. */
internal class PaperSamples(image: Bitmap, soft: Bitmap) {
    private val w = min(448, image.width)
    private val h =
        max(1, (image.height.toFloat() / image.width * w).roundToInt().coerceAtMost(960))

    private fun pixelsOf(source: Bitmap) =
        IntArray(w * h).also { pixels ->
            val scaled = source.scale(w, h, true)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        }

    val sharp = pixelsOf(image)
    val blurred = pixelsOf(soft)

    fun index(x: Float, y: Float) =
        (x * w).toInt().coerceIn(0, w - 1) + (y * h).toInt().coerceIn(0, h - 1) * w
}

/** Independent, bounded software path. Reuse the buffer on drag, skip work on a clock tick. */
internal class RasterGlass(private val paper: Backdrop) : GlassPainter {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var cache: Lens? = null
    private var image: Bitmap? = null
    private var buffer = IntArray(0)
    private val target = RectF()

    override fun draw(canvas: Canvas, lens: Lens) {
        if (cache != lens) {
            val area = lens.expanded
            val step = max(max(1f, lens.density * .78f), sqrt(area.width * area.height / 25500f))
            val w = ceil(area.width / step).toInt().coerceIn(1, 420)
            val h = ceil(area.height / step).toInt().coerceIn(1, 420)
            if (image?.width != w || image?.height != h) {
                image = createBitmap(w, h)
                buffer = IntArray(w * h)
            }
            render(lens, w, h)
            image!!.setPixels(buffer, 0, w, 0, 0, w, h)
            cache = lens
            target.set(area.left, area.top, area.right, area.bottom)
        }
        canvas.drawBitmap(image!!, null, target, paint)
    }

    private fun render(lens: Lens, w: Int, h: Int) =
        with(lens) {
            val samples = paper.samples
            val area = expanded
            val dx = area.width / w
            val dy = area.height / h
            val middle = bounds.center
            val right = bounds.width / 2 - radius
            val bottom = bounds.height / 2 - radius
            val bevel = shoulder
            val intensity = depth
            val mist = diffusion
            val lampX = -.74f + lift * (focus.x - middle.x) * 2.3f / bounds.width
            val lampY = -1f + lift * (focus.y - middle.y) * 2.3f / bounds.height
            val length = hypot(lampX, lampY).coerceAtLeast(.01f)
            val lightRadius = min(106 * density, bounds.height / 2 + 36 * density)
            for (row in 0 until h) {
                val y = area.top + (row + .5f) * dy
                val v = y - middle.y
                val qy = abs(v) - bottom
                for (col in 0 until w) {
                    val index = row * w + col
                    val x = area.left + (col + .5f) * dx
                    val u = x - middle.x
                    val other = u - trail
                    val a = if (abs(other) < abs(u)) other else u
                    val qx = abs(a) - right
                    val arc = hypot(max(qx, 0f), max(qy, 0f))
                    var inset = radius - arc - min(0f, max(qx, qy))
                    if (abs(trail) > .01f) {
                        val span = min(abs(trail), bevel)
                        val join = (1f - abs(abs(u) - abs(other)) / span).coerceAtLeast(0f)
                        inset += span * join * join * join / 6
                    }
                    val mask = (.5f + inset / max(dx, dy)).coerceIn(0f, 1f)
                    if (mask == 0f) {
                        buffer[index] = 0
                        continue
                    }
                    val nx = sign(a) * if (arc > 0) max(qx, 0f) / arc else if (qx > qy) 1f else 0f
                    val ny = sign(v) * if (arc > 0) max(qy, 0f) / arc else if (qx > qy) 0f else 1f
                    val t = (1f - inset / bevel).coerceIn(0f, 1f)
                    val lip = t * t * (3 - 2 * t)
                    val sine = lip * .89f
                    val shift =
                        intensity *
                            sine *
                            (1f / sqrt(1f - sine * sine) - 1f / sqrt(2.1904f - sine * sine))
                    val zoom = (.016f + .044f * lift) * intensity / bevel
                    val sx = origin.x + x - nx * shift - u * zoom
                    val sy = origin.y + y - ny * shift - v * zoom
                    val split = min(2.7f * density, shift * .18f) * prism
                    val green = samples.index(sx / window.width, sy / window.height)
                    val red =
                        if (split <= .01f) green
                        else
                            samples.index(
                                (sx + nx * split) / window.width,
                                (sy + ny * split) / window.height,
                            )
                    val blue =
                        if (split <= .01f) green
                        else
                            samples.index(
                                (sx - nx * split) / window.width,
                                (sy - ny * split) / window.height,
                            )
                    val fog = mist * (1f - .42f * lip)
                    val stripe =
                        if (abs(sy - origin.y - middle.y) < 2.6f * density) Color.alpha(rail) / 255f
                        else 0f
                    val r = channel(samples, red, 16, fog, rail, stripe)
                    val g = channel(samples, green, 8, fog, rail, stripe)
                    val b = channel(samples, blue, 0, fog, rail, stripe)
                    val mean = .213f * r + .715f * g + .072f * b
                    val cover =
                        if (dark)
                            opacity + .16f * ((mean - 117) / 123f).coerceIn(0f, 1f) * (1f - opacity)
                        else opacity
                    val dot = (nx * lampX + ny * lampY) / length
                    val square = dot * dot
                    val spot = square * square * if (dot > 0) dot else square * square * .68f
                    val rim = (1.34f - inset / density).coerceIn(0f, 1f)
                    val shade = 1f - lip * (1 - rim) * (.14f - .07f * dot)
                    val fingerDist =
                        ((x - focus.x) * (x - focus.x) + (y - focus.y) * (y - focus.y)) /
                            (lightRadius * lightRadius)
                    val shine =
                        (rim * (.17f + spot * .85f) +
                                lip * (.06f + spot * .25f) +
                                .034f * (1 - 2 * v / bounds.height) +
                                .24f * lift / (1 + 3 * fingerDist))
                            .coerceAtMost(.95f)
                    buffer[index] =
                        Color.argb(
                            (mask * 255).roundToInt(),
                            finish(r, mean, if (dark) 20f else 249f, cover, shade, shine),
                            finish(g, mean, if (dark) 20f else 251f, cover, shade, shine),
                            finish(b, mean, if (dark) 31f else 255f, cover, shade, shine),
                        )
                }
            }
        }

    private fun channel(
        s: PaperSamples,
        i: Int,
        bits: Int,
        fog: Float,
        line: Int,
        weight: Float,
    ): Float {
        val a = (s.sharp[i] ushr bits) and 255
        val b = (s.blurred[i] ushr bits) and 255
        return (a + (b - a) * fog) * (1f - weight) + ((line ushr bits) and 255) * weight
    }

    private fun finish(
        channel: Float,
        mean: Float,
        dye: Float,
        cover: Float,
        shade: Float,
        shine: Float,
    ): Int {
        val value = (channel + .19f * (channel - mean)) * (1f - cover) + dye * cover
        return (value * shade * (1f - shine) + 255f * shine).roundToInt().coerceIn(0, 255)
    }
}
