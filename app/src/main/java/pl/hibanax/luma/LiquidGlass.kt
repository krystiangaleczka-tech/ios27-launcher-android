package pl.hibanax.luma

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PathMeasure
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.*
import kotlin.math.*

@Composable
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(28.dp),
    strength: Float = .4f,
    sample: Boolean = true,
    dark: Boolean = true,
    depth: Dp = 0.dp,
): Modifier {
    val look = LocalLook.current
    val tint = if (dark) Ink else Color(0xfff7f9ff)
    if (look.solid) return clip(shape).background(tint)

    val paper = if (sample) LocalBackdrop.current else null
    val screen = LocalDisplay.current
    val opacity = strength + (1f - strength) * look.opacity * look.opacity
    val color by rememberUpdatedState(tint.copy(alpha = opacity))
    val surface = (if (depth > 0.dp) shadow(depth, shape, clip = false) else this).clip(shape)
    // Keep the draw cache across opacity changes. Only size, geometry and
    // wallpaper changes require rebuilding the rim and texture bindings.
    return surface.then(
        remember(shape, paper, screen) {
            var origin by mutableStateOf(Offset.Zero)
            val aligned =
                if (paper == null) Modifier
                else
                    Modifier.onGloballyPositioned {
                        origin = it.positionInRoot()
                    }
            aligned.drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val lens = GlassRim(outline, size.minDimension, density, paper != null)
                val frost = paper?.let { WallpaperPaint(it.frosted, screen) }
                val detail = paper?.let { WallpaperPaint(it.image, screen) }
                val wash =
                    Brush.linearGradient(
                        0f to White.copy(.15f),
                        .4f to White.copy(.035f),
                        .72f to Color.Transparent,
                        1f to White.copy(.09f),
                    )
                onDrawWithContent {
                    if (frost != null && detail != null && color.alpha < 1f) {
                        drawIntoCanvas {
                            it.nativeCanvas.drawRect(
                                0f,
                                0f,
                                size.width,
                                size.height,
                                frost.at(origin),
                            )
                            lens.refract(it.nativeCanvas, detail.at(origin))
                        }
                    }
                    drawRect(color)
                    drawRect(wash)
                    drawContent()
                    drawIntoCanvas { lens.reflect(it.nativeCanvas) }
                }
            }
        }
    )
}

// Both the flat centre and the curved rim sample the same point in the
// launcher's wallpaper. Moving a surface only changes its texture transform.
private class WallpaperPaint(bitmap: Bitmap, screen: IntSize) {
    private val sx = screen.width.toFloat() / bitmap.width
    private val sy = screen.height.toFloat() / bitmap.height
    private val matrix = Matrix()
    private val texture = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = texture }

    fun at(origin: Offset): Paint {
        matrix.setScale(sx, sy)
        matrix.postTranslate(-origin.x, -origin.y)
        texture.setLocalMatrix(matrix)
        return paint
    }
}

// More samples close to the rim, where refraction and reflected light change
// fastest. The outer strip extends past the clip to cover antialiased edges.
private class Band(val inset: Float) {
    private val edge = 1f - max(0f, inset)
    private val sine = edge * edge
    // Snell's law, air to glass. The lateral shift tapers to zero at the centre.
    val shift = 1.55f * tan(asin(sine) - asin(sine / 1.48f))
    val fresnel = edge.pow(5)
    val alpha = (edge * .94f * 255).roundToInt() shl 24
}

private val bands = listOf(-.06f, 0f, .045f, .11f, .23f, .44f, .7f, 1f).map(::Band)
private val dispersion = floatArrayOf(.945f, 1f, 1.055f)

// Only the bevel needs a mesh. Using the real outline handles capsules,
// rounded panels and the launcher's cubic icon path on Android 12 and up.
private class GlassRim(outline: Outline, side: Float, dp: Float, sample: Boolean) {
    private val positions: FloatArray
    private val coords: Array<FloatArray>
    private val colors: Array<IntArray>
    private val lights: IntArray
    private val indices: ShortArray
    private val paint = Paint()

    init {
        val path = PathMeasure(Path().apply { addOutline(outline) }.asAndroidPath(), true)
        val length = path.length
        val steps = ceil(length / (3f * dp)).toInt().coerceIn(16, 1024)
        val radius = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: side * .2f
        val bevel = minOf(16f * dp, side * .225f, radius * .78f)
        val count = bands.size * steps
        positions = FloatArray(2 * count)
        coords = Array(if (sample) dispersion.size else 0) { FloatArray(2 * count) }
        colors = Array(coords.size) { IntArray(count) }
        lights = IntArray(count)
        indices = ShortArray(6 * steps * (bands.size - 1))

        val center = outline.bounds.center
        val point = FloatArray(2)
        val tangent = FloatArray(2)
        var index = 0
        for (i in 0 until steps) {
            path.getPosTan(length * i / steps, point, tangent)
            // Pick the inward normal regardless of path winding.
            val winding =
                sign((center.x - point[0]) * tangent[1] - (center.y - point[1]) * tangent[0])
            val nx = tangent[1] * winding
            val ny = -tangent[0] * winding
            val incidence = nx * .56f + ny * .8285f
            val glint = abs(incidence).pow(5) * if (incidence > 0) 1f else .72f

            for (j in bands.indices) {
                val v = j * steps + i
                val band = bands[j]
                val inset = bevel * band.inset
                val x = point[0] + nx * inset
                val y = point[1] + ny * inset
                positions[2 * v] = x
                positions[2 * v + 1] = y
                val rim = (1.45f - inset / dp).coerceIn(0f, 1f)
                val reflection = (.16f + .62f * glint) * rim + (.10f + .32f * glint) * band.fresnel
                lights[v] = White.copy(alpha = reflection.coerceAtMost(1f)).toArgb()
                for (channel in coords.indices) {
                    colors[channel][v] = band.alpha or (0xff0000 shr (8 * channel))
                    val d = bevel * band.shift * dispersion[channel]
                    coords[channel][2 * v] = x + nx * d
                    coords[channel][2 * v + 1] = y + ny * d
                }
                if (j == 0) continue
                // Join neighbouring samples into two triangles, closing the last segment.
                val next = j * steps + (i + 1) % steps
                indices[index++] = v.toShort()
                indices[index++] = next.toShort()
                indices[index++] = (v - steps).toShort()
                indices[index++] = next.toShort()
                indices[index++] = (next - steps).toShort()
                indices[index++] = (v - steps).toShort()
            }
        }
    }

    private fun draw(canvas: Canvas, paint: Paint, tex: FloatArray?, colors: IntArray) {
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
        // Composite the red sample over the blur, then add green and blue
        // with the same coverage. There is no full-screen intermediate layer.
        for (i in coords.indices) {
            paint.blendMode = if (i == 0) BlendMode.SRC_OVER else BlendMode.PLUS
            draw(canvas, paint, coords[i], colors[i])
        }
    }

    fun reflect(canvas: Canvas) = draw(canvas, paint, null, lights)
}
