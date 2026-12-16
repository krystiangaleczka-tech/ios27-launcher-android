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
    private val lead = FloatArray(3)
    private val tail = FloatArray(3)
    private val pigment = FloatArray(3)

    /** Signed distance to a rounded box centred at the origin, then its outward unit normal. */
    private fun contour(u: Float, v: Float, right: Float, bottom: Float, radius: Float, out: FloatArray) {
        val qx = abs(u) - right
        val qy = abs(v) - bottom
        val arc = hypot(max(qx, 0f), max(qy, 0f))
        out[0] = arc + min(0f, max(qx, qy)) - radius
        out[1] = sign(u) * if (arc > 0) max(qx, 0f) / arc else if (qx > qy) 1f else 0f
        out[2] = sign(v) * if (arc > 0) max(qy, 0f) / arc else if (qx > qy) 0f else 1f
    }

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
            val merging = abs(trail) > .001f
            val k = spacing
            for (row in 0 until h) {
                val y = area.top + (row + .5f) * dy
                val v = y - middle.y
                for (col in 0 until w) {
                    val index = row * w + col
                    val x = area.left + (col + .5f) * dx
                    val u = x - middle.x
                    contour(u, v, right, bottom, radius, lead)
                    var distance = lead[0]
                    var nx = lead[1]
                    var ny = lead[2]
                    var centre = middle.x
                    if (merging) {
                        // Same smooth union and blended normal as the shader.
                        contour(u - trail, v, right, bottom, radius, tail)
                        val mix =
                            if (k > 0f) (.5f + .5f * (tail[0] - distance) / k).coerceIn(0f, 1f)
                            else if (distance <= tail[0]) 1f
                            else 0f
                        distance = tail[0] + (distance - tail[0]) * mix - k * mix * (1 - mix)
                        nx = tail[1] + (nx - tail[1]) * mix
                        ny = tail[2] + (ny - tail[2]) * mix
                        val norm = hypot(nx, ny).coerceAtLeast(.0001f)
                        nx /= norm
                        ny /= norm
                        centre = middle.x + trail * (1 - mix)
                    }
                    val inset = -distance
                    val mask = (.5f + inset / max(dx, dy)).coerceIn(0f, 1f)
                    if (mask == 0f) {
                        buffer[index] = 0
                        continue
                    }
                    val t = (1f - inset / bevel).coerceIn(0f, 1f)
                    val lip = t * t * (3 - 2 * t)
                    val sine = lip * .89f
                    val shift =
                        intensity *
                            sine *
                            (1f / sqrt(1f - sine * sine) - 1f / sqrt(2.1904f - sine * sine))
                    val zoom = (.016f + .044f * lift) * intensity / bevel
                    val sx = origin.x + x - nx * shift - (x - centre) * zoom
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
                    val r = channel(samples, red, 16, fog)
                    val g = channel(samples, green, 8, fog)
                    val b = channel(samples, blue, 0, fog)
                    val mean = .213f * r + .715f * g + .072f * b
                    val cover =
                        if (dark)
                            opacity + .16f * ((mean - 117) / 123f).coerceIn(0f, 1f) * (1f - opacity)
                        else opacity
                    pigment[0] = dye(r, mean, if (dark) 20f else 249f, cover)
                    pigment[1] = dye(g, mean, if (dark) 20f else 251f, cover)
                    pigment[2] = dye(b, mean, if (dark) 31f else 255f, cover)
                    // The track lies on the panel above its pigment, as in the shader.
                    if (rail != null) track(rail, sx - origin.x, sy - origin.y, max(dx, dy))
                    if (Color.alpha(wash) > 0) paint(wash, Color.alpha(wash) / 255f)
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
                            finish(pigment[0], shade, shine),
                            finish(pigment[1], shade, shine),
                            finish(pigment[2], shade, shine),
                        )
                }
            }
        }

    private fun channel(s: PaperSamples, i: Int, bits: Int, fog: Float): Float {
        val a = (s.sharp[i] ushr bits) and 255
        val b = (s.blurred[i] ushr bits) and 255
        return a + (b - a) * fog
    }

    private fun dye(channel: Float, mean: Float, dye: Float, cover: Float) =
        (channel + .19f * (channel - mean)) * (1f - cover) + dye * cover

    /** Round-ended track and its two colours, antialiased over one sample step. */
    private fun track(rail: Rail, x: Float, y: Float, step: Float) {
        val line = rail.bounds
        val radius = min(line.width, line.height) / 2
        val qx = abs(x - line.center.x) - (line.width / 2 - radius)
        val qy = abs(y - line.center.y) - (line.height / 2 - radius)
        val distance = hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - radius
        val cover = (.5f - distance / step).coerceIn(0f, 1f)
        if (cover == 0f) return
        val right = (.5f + (x - rail.split) / step).coerceIn(0f, 1f)
        if (right < 1f) paint(rail.left, cover * (1f - right) * Color.alpha(rail.left) / 255f)
        if (right > 0f) paint(rail.right, cover * right * Color.alpha(rail.right) / 255f)
    }

    private fun paint(color: Int, weight: Float) {
        pigment[0] += (Color.red(color) - pigment[0]) * weight
        pigment[1] += (Color.green(color) - pigment[1]) * weight
        pigment[2] += (Color.blue(color) - pigment[2]) * weight
    }

    private fun finish(value: Float, shade: Float, shine: Float) =
        (value * shade * (1f - shine) + 255f * shine).roundToInt().coerceIn(0, 255)
}
