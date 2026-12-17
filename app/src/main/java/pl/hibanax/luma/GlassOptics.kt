package pl.hibanax.luma

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import kotlin.math.*

/**
 * A track painted on the panel under a clear knob, in the same local pixels as [Lens.bounds]. Its
 * ends are round. Left of [split] it shows [left], right of it [right].
 */
internal data class Rail(
    val bounds: Rect,
    val left: Int,
    val right: Int = left,
    val split: Float = bounds.right,
)

/**
 * One glass surface in local physical pixels. [origin] and [window] place the wallpaper under it.
 * [outline] is the surface's own shape. Without it the glass is a rounded box at [bounds], joined
 * with its trailing copy [trail] pixels away. No screen readback or capture of another app.
 */
internal data class Lens(
    val bounds: Rect,
    val radius: Float,
    val density: Float,
    val origin: Offset,
    val window: IntSize,
    val opacity: Float,
    val dark: Boolean,
    val haze: Float,
    val bend: Float,
    val prism: Float,
    val focus: Offset = bounds.center,
    val lift: Float = 0f,
    val trail: Float = 0f,
    val rail: Rail? = null,
    val wash: Int = 0,
    val sample: Boolean = true,
    val outline: Path? = null,
) {
    /** Depth of the curved rim. */
    val bevel
        get() = max(0f, minOf(16f * density, min(bounds.width, bounds.height) * .225f, radius * .78f))

    /**
     * Smooth union distance between the leading and trailing drop, as in LiquidGlassKit. Zero while
     * their straight runs overlap, so a stretched pill keeps its outline.
     */
    val spacing: Float
        get() {
            val run = 2f * max(0f, bounds.width / 2 - radius)
            val t = ((abs(trail) - run) / max(radius, .001f)).coerceIn(0f, 1f)
            return .5f * min(bounds.width, bounds.height) / 2 * t * t * (3 - 2 * t)
        }

    val expanded
        get() =
            Rect(
                min(bounds.left, bounds.left + trail),
                bounds.top,
                max(bounds.right, bounds.right + trail),
                bounds.bottom,
            )
}

// The mesh was tuned at the default settings, so those give its exact look.
private val Defaults = Look()

/** Share of the frosted wallpaper in the middle. The default blur is almost all frost. */
internal fun frostOf(haze: Float) = 1f - (1f - haze.coerceIn(0f, 1f)).pow(2.93f)

// More samples close to the rim, where refraction and reflected light change fastest. The outer
// strip extends past the clip to cover antialiased edges.
private class Band(val inset: Float) {
    private val edge = 1f - max(0f, inset)
    private val sine = edge * edge
    // Snell's law, air to glass. The lateral shift tapers to zero at the centre.
    val shift = 1.55f * tan(asin(sine) - asin(sine / 1.48f))
    val fresnel = edge.pow(5)
    val alpha = (edge * .94f * 255).roundToInt() shl 24
}

private val bands = listOf(-.06f, 0f, .045f, .11f, .23f, .44f, .7f, 1f).map(::Band)

/**
 * Only the bevel needs a mesh. It follows the real outline, so capsules, rounded panels, the icon's
 * cubic path and two merging drops all bend the same way on every Android version. Each contour gets
 * its own winding. [depth] limits how far a rim reaches into a thin neck.
 */
private class Rim(
    path: Path,
    bevel: Float,
    dp: Float,
    bend: Float,
    spread: Float,
    refract: Boolean,
    depth: ((Float, Float, Float, Float) -> Float)?,
) {
    private val positions: FloatArray
    private val coords: Array<FloatArray>
    private val colors: Array<IntArray>
    private val lights: IntArray
    private val indices: ShortArray

    init {
        val contours = ArrayList<FloatArray>()
        val measure = PathMeasure(path, true)
        val pos = FloatArray(2)
        val tan = FloatArray(2)
        var total = 0
        while (true) {
            val length = measure.length
            if (length > 0f) {
                val steps = ceil(length / (3f * dp)).toInt().coerceIn(16, 1024)
                if (total + steps > 2048) break
                val samples = FloatArray(4 * steps)
                for (i in 0 until steps) {
                    measure.getPosTan(length * i / steps, pos, tan)
                    samples[4 * i] = pos[0]
                    samples[4 * i + 1] = pos[1]
                    samples[4 * i + 2] = tan[0]
                    samples[4 * i + 3] = tan[1]
                }
                contours += samples
                total += steps
            }
            if (!measure.nextContour()) break
        }
        val dispersion = floatArrayOf(1f - spread, 1f, 1f + spread)
        val count = bands.size * total
        positions = FloatArray(2 * count)
        coords = Array(if (refract) dispersion.size else 0) { FloatArray(2 * count) }
        colors = Array(coords.size) { IntArray(count) }
        lights = IntArray(count)
        indices = ShortArray(6 * total * (bands.size - 1))

        var base = 0
        var index = 0
        for (samples in contours) {
            val steps = samples.size / 4
            var area = 0f
            for (i in 0 until steps) {
                val n = (i + 1) % steps
                area += samples[4 * i] * samples[4 * n + 1] - samples[4 * n] * samples[4 * i + 1]
            }
            // With y pointing down, a positive area turns clockwise and the inside is on the right.
            val winding = if (area < 0f) -1f else 1f
            for (i in 0 until steps) {
                val px = samples[4 * i]
                val py = samples[4 * i + 1]
                val nx = -samples[4 * i + 3] * winding
                val ny = samples[4 * i + 2] * winding
                val incidence = nx * .56f + ny * .8285f
                val glint = abs(incidence).pow(5) * if (incidence > 0) 1f else .72f
                val reach = depth?.invoke(px, py, nx, ny) ?: bevel
                for (j in bands.indices) {
                    val v = base + j * steps + i
                    val band = bands[j]
                    val inset = min(bevel * band.inset, reach)
                    val x = px + nx * inset
                    val y = py + ny * inset
                    positions[2 * v] = x
                    positions[2 * v + 1] = y
                    val rim = (1.45f - inset / dp).coerceIn(0f, 1f)
                    val reflection =
                        (.16f + .62f * glint) * rim + (.10f + .32f * glint) * band.fresnel
                    lights[v] = (reflection.coerceAtMost(1f) * 255).roundToInt() shl 24 or 0xffffff
                    for (channel in coords.indices) {
                        colors[channel][v] = band.alpha or (0xff0000 shr (8 * channel))
                        val d = bevel * band.shift * bend * dispersion[channel]
                        coords[channel][2 * v] = x + nx * d
                        coords[channel][2 * v + 1] = y + ny * d
                    }
                    if (j == 0) continue
                    // Join neighbouring samples into two triangles, closing the last segment.
                    val next = base + j * steps + (i + 1) % steps
                    indices[index++] = v.toShort()
                    indices[index++] = next.toShort()
                    indices[index++] = (v - steps).toShort()
                    indices[index++] = next.toShort()
                    indices[index++] = (next - steps).toShort()
                    indices[index++] = (v - steps).toShort()
                }
            }
            base += bands.size * steps
        }
    }

    private fun draw(canvas: Canvas, paint: Paint, tex: FloatArray?, colors: IntArray) {
        if (indices.isEmpty()) return
        canvas.drawVertices(
            Canvas.VertexMode.TRIANGLES,
            positions.size,
            positions,
            0,
            tex,
            0,
            colors,
            0,
            indices,
            0,
            indices.size,
            paint,
        )
    }

    fun refract(canvas: Canvas, paint: Paint) {
        // Composite the red sample over the frost, then add green and blue with the same
        // coverage. There is no full-screen intermediate layer.
        for (i in coords.indices) {
            paint.blendMode = if (i == 0) BlendMode.SRC_OVER else BlendMode.PLUS
            draw(canvas, paint, coords[i], colors[i])
        }
        paint.blendMode = BlendMode.SRC_OVER
    }

    fun reflect(canvas: Canvas, paint: Paint) = draw(canvas, paint, null, lights)
}

/**
 * The leading drop and its trailing copy joined by LiquidGlassKit's polynomial smooth union. Every
 * vertical cut through two equal drops on one line is a single span, so each separate piece is a
 * top and a bottom curve.
 */
private class Drops(lens: Lens) {
    private val r = min(lens.radius, min(lens.bounds.width, lens.bounds.height) / 2)
    private val hx = lens.bounds.width / 2 - r
    private val hy = lens.bounds.height / 2 - r
    private val half = lens.bounds.height / 2
    private val a = lens.bounds.center.x
    private val b = a + lens.trail
    private val cy = lens.bounds.center.y
    private val k = lens.spacing

    private fun box(x: Float, dy: Float, c: Float): Float {
        val qx = abs(x - c) - hx
        val qy = abs(dy) - hy
        return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - r
    }

    fun distance(x: Float, y: Float): Float {
        val p = box(x, y - cy, a)
        val q = box(x, y - cy, b)
        if (k <= 0f) return min(p, q)
        val h = (.5f + .5f * (q - p) / k).coerceIn(0f, 1f)
        return q + (p - q) * h - k * h * (1 - h)
    }

    private fun height(x: Float): Float {
        if (distance(x, cy) >= 0f) return 0f
        var lo = 0f
        var hi = half + k
        repeat(20) {
            val mid = (lo + hi) / 2
            if (distance(x, cy + mid) < 0f) lo = mid else hi = mid
        }
        return lo
    }

    private fun edge(outside: Float, inside: Float): Float {
        var o = outside
        var i = inside
        repeat(18) {
            val mid = (o + i) / 2
            if (distance(mid, cy) < 0f) i = mid else o = mid
        }
        return (o + i) / 2
    }

    private fun piece(out: Path, left: Float, right: Float, density: Float) {
        val n = ((right - left) / density).roundToInt().coerceIn(24, 240)
        val xs = FloatArray(n + 1) { left + (right - left) * (1 - cos(PI.toFloat() * it / n)) / 2 }
        val hs = FloatArray(n + 1) { height(xs[it]) }
        out.moveTo(xs[0], cy - hs[0])
        for (i in 1..n) out.lineTo(xs[i], cy - hs[i])
        for (i in n downTo 0) out.lineTo(xs[i], cy + hs[i])
        out.close()
    }

    fun outline(out: Path, density: Float) {
        out.reset()
        val from = min(a, b) - hx - r - 1f
        val to = max(a, b) + hx + r + 1f
        val step = max(.5f, density * .5f)
        var x = from
        var start = from
        var inside = false
        while (x <= to) {
            val next = x + step
            val now = distance(next, cy) < 0f
            if (now != inside) {
                if (now) start = edge(x, next) else piece(out, start, edge(next, x), density)
                inside = now
            }
            x = next
        }
    }

    /** How far the rim may reach before it meets the rim from the other side of a neck. */
    fun depth(x: Float, y: Float, nx: Float, ny: Float, bevel: Float): Float {
        var last = distance(x, y)
        val step = max(bevel / 8f, .5f)
        var t = step
        while (t <= bevel) {
            val d = distance(x + nx * t, y + ny * t)
            if (d > last - step * .25f) return max(0f, t - step)
            last = d
            t += step
        }
        return bevel
    }
}

/** Both images share coordinates with the window. Moving a surface only changes the transform. */
private class WallpaperPaint(private val bitmap: Bitmap) {
    private val matrix = Matrix()
    private val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).also { it.shader = shader }

    fun at(lens: Lens, alpha: Float = 1f): Paint {
        matrix.setScale(
            lens.window.width.toFloat() / bitmap.width,
            lens.window.height.toFloat() / bitmap.height,
        )
        matrix.postTranslate(-lens.origin.x, -lens.origin.y)
        shader.setLocalMatrix(matrix)
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        paint.blendMode = BlendMode.SRC_OVER
        return paint
    }
}

/** A small picture of what lies under a clear knob: wallpaper, panel pigment and its track. */
private class Underlay {
    var bitmap: Bitmap? = null
        private set

    private val canvas = Canvas()
    private val matrix = Matrix()
    private var shader: BitmapShader? = null
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    fun prepare(area: android.graphics.Rect): Canvas {
        val w = max(1, area.width())
        val h = max(1, area.height())
        if (bitmap?.width != w || bitmap?.height != h) {
            bitmap = createBitmap(w, h).also {
                shader = BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                paint.shader = shader
            }
        }
        canvas.setBitmap(bitmap)
        canvas.drawColor(0, PorterDuff.Mode.CLEAR)
        canvas.save()
        canvas.translate(-area.left.toFloat(), -area.top.toFloat())
        matrix.setTranslate(area.left.toFloat(), area.top.toFloat())
        shader?.setLocalMatrix(matrix)
        return canvas
    }

    fun done() {
        canvas.restore()
        canvas.setBitmap(null)
    }
}

/**
 * Frosted wallpaper in the middle, a rim mesh that bends the sharp wallpaper by Snell's law with
 * separate red, green and blue samples, the panel's pigment and a soft wash. Edge light is painted
 * after the content. One path for hardware, software and Android 12 canvases.
 */
internal class MeshGlass(private val paper: Backdrop?) {
    private val sharp = paper?.let { WallpaperPaint(it.image) }
    private val frost = paper?.let { WallpaperPaint(it.frosted) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val light = Paint()
    private val shape = Path()
    private val track = Path()
    private val middle = Underlay()
    private val beneath = Underlay()
    private var rim: Rim? = null
    private var key: Any? = null
    private var drawn: Lens? = null

    private data class Key(
        val bounds: Rect,
        val radius: Float,
        val trail: Float,
        val outline: Path?,
        val density: Float,
        val bend: Float,
        val spread: Float,
        val refract: Boolean,
    )

    private fun backdrop(lens: Lens) =
        lens.sample && paper != null && lens.window.width > 0 && lens.window.height > 0

    private fun bend(lens: Lens) = max(0f, lens.bend / Defaults.refraction)

    private fun prepare(lens: Lens): Rim {
        val refract = (backdrop(lens) || lens.rail != null) && bend(lens) > 0f
        val spread = .055f * max(0f, lens.prism) / Defaults.dispersion
        val next =
            Key(lens.bounds, lens.radius, lens.trail, lens.outline, lens.density, bend(lens), spread, refract)
        rim?.let { if (key == next) return it }
        val bevel = lens.bevel
        var depth: ((Float, Float, Float, Float) -> Float)? = null
        shape.reset()
        when {
            lens.outline != null -> shape.set(lens.outline)
            abs(lens.trail) < .5f -> {
                val r = min(lens.radius, min(lens.bounds.width, lens.bounds.height) / 2)
                with(lens.bounds) { shape.addRoundRect(left, top, right, bottom, r, r, Path.Direction.CW) }
            }
            else ->
                Drops(lens).also { drops ->
                    drops.outline(shape, lens.density)
                    depth = { x, y, nx, ny -> drops.depth(x, y, nx, ny, bevel) }
                }
        }
        key = next
        return Rim(shape, bevel, lens.density, bend(lens), spread, refract, depth).also { rim = it }
    }

    private fun dye(lens: Lens) =
        ((lens.opacity.coerceIn(0f, 1f) * 255).roundToInt() shl 24) or
            (if (lens.dark) 0x171825 else 0xfafbff)

    private fun paintUnderlay(target: Underlay, lens: Lens, area: android.graphics.Rect, frosted: Boolean) {
        val c = target.prepare(area)
        val box = android.graphics.RectF(area)
        if (backdrop(lens)) {
            c.drawRect(box, sharp!!.at(lens))
            if (frosted) c.drawRect(box, frost!!.at(lens, frostOf(lens.haze)))
        }
        fill.color = dye(lens)
        c.drawRect(box, fill)
        lens.rail?.let { rail ->
            val r = min(rail.bounds.width, rail.bounds.height) / 2
            track.reset()
            with(rail.bounds) { track.addRoundRect(left, top, right, bottom, r, r, Path.Direction.CW) }
            c.withClip(track) {
                fill.color = rail.left
                drawRect(rail.bounds.left, rail.bounds.top, rail.split, rail.bounds.bottom, fill)
                fill.color = rail.right
                drawRect(rail.split, rail.bounds.top, rail.bounds.right, rail.bounds.bottom, fill)
            }
        }
        target.done()
    }

    /** Everything under the surface's content. */
    fun under(canvas: Canvas, lens: Lens) {
        if (lens.bounds.isEmpty) return
        val rim = prepare(lens)
        canvas.withClip(shape) {
            if (lens.rail != null) {
                // The track lies above the panel's pigment and bends with the wallpaper at the rim.
                if (drawn != lens || middle.bitmap == null) {
                    val reach = lens.bevel * 1.7f * bend(lens) * 1.2f + 2f
                    val area =
                        with(lens.expanded) {
                            android.graphics.Rect(
                                floor(left - reach).toInt(),
                                floor(top - reach).toInt(),
                                ceil(right + reach).toInt(),
                                ceil(bottom + reach).toInt(),
                            )
                        }
                    paintUnderlay(middle, lens, area, frosted = true)
                    paintUnderlay(beneath, lens, area, frosted = false)
                    drawn = lens
                }
                canvas.drawPath(shape, middle.paint)
                rim.refract(canvas, beneath.paint)
            } else {
                if (backdrop(lens)) {
                    val share = frostOf(lens.haze)
                    if (share < 1f) canvas.drawPath(shape, sharp!!.at(lens))
                    if (share > 0f) canvas.drawPath(shape, frost!!.at(lens, share))
                    rim.refract(canvas, sharp!!.at(lens))
                }
                fill.color = dye(lens)
                canvas.drawPath(shape, fill)
            }
            val box = lens.expanded
            fill.color = -1
            fill.shader =
                LinearGradient(
                    box.left,
                    box.top,
                    box.right,
                    box.bottom,
                    intArrayOf(0x26ffffff, 0x09ffffff, 0x00ffffff, 0x17ffffff),
                    floatArrayOf(0f, .4f, .72f, 1f),
                    Shader.TileMode.CLAMP,
                )
            canvas.drawPath(shape, fill)
            fill.shader = null
            if (lens.wash ushr 24 != 0) {
                fill.color = lens.wash
                canvas.drawPath(shape, fill)
            }
            if (lens.lift > 0f) {
                // The light under a finger, as the Codex touch layer draws it.
                fill.shader =
                    RadialGradient(
                        lens.focus.x,
                        lens.focus.y,
                        68f * lens.density,
                        0x42ffffff,
                        0x00ffffff,
                        Shader.TileMode.CLAMP,
                    )
                fill.alpha = (lens.lift.coerceIn(0f, 1f) * 255).roundToInt()
                canvas.drawPath(shape, fill)
                fill.shader = null
                fill.alpha = 255
            }
        }
    }

    /** Light on the rim, painted over the surface's content. */
    fun over(canvas: Canvas, lens: Lens) {
        if (lens.bounds.isEmpty) return
        val rim = prepare(lens)
        canvas.withClip(shape) { rim.reflect(this, light) }
    }

    fun draw(canvas: Canvas, lens: Lens) {
        under(canvas, lens)
        over(canvas, lens)
    }
}
