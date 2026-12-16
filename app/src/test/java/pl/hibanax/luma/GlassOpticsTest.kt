package pl.hibanax.luma

import android.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassOpticsTest {
    private val size = IntSize(244, 114)
    private val lens =
        Lens(Rect(12f, 12f, 232f, 102f), 26f, 1f, Offset.Zero, size, 0f, false, .03f, 1f, .85f)

    private fun grid(): Backdrop {
        val bitmap = createBitmap(size.width, size.height)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.LTGRAY)
        val paint = Paint().apply { color = Color.DKGRAY }
        for (x in 0..size.width step 10) canvas.drawRect(x.toFloat(), 0f, x + 4f, 114f, paint)
        for (y in 0..size.height step 12) canvas.drawRect(0f, y.toFloat(), 244f, y + 2f, paint)
        return Backdrop(bitmap, createBitmap(10, 6).apply { eraseColor(Color.GRAY) }, "grid")
    }

    private fun render(painter: GlassPainter, frame: Lens = lens) =
        createBitmap(size.width, size.height).also { painter.draw(Canvas(it), frame) }

    @Test
    fun softwareCanvasOnNewAndroidKeepsContentInsideTheShape() {
        val painter = SurfacePainter(grid())

        val result = render(painter)
        assertEquals(0, Color.alpha(result[13, 13]))
        assertEquals(255, Color.alpha(result[114, 56]))
        assertTrue(Color.red(result[114, 56]) > Color.red(result[111, 56]))
    }

    @Test
    fun androidShaderCompilesAndRecordsWithAllInputs() {
        val painter = OpticalShader(grid())
        val node = RenderNode("glass")
        node.setPosition(0, 0, size.width, size.height)
        val canvas = node.beginRecording()
        try {
            painter.draw(canvas, lens)
            painter.draw(canvas, lens.copy(lift = 1f, trail = 8f, rail = Color.BLUE))
        } finally {
            node.endRecording()
        }
        assertTrue(node.hasDisplayList())
    }

    @Test
    @Config(sdk = [31])
    fun android12RefractsTheGridAndKeepsTheCentreSharp() {
        val painter = SurfacePainter(grid())
        val curved = render(painter)
        val flat = render(painter, lens.copy(bend = 0f))
        val strip = (24..90).sumOf { y -> (14..25).count { x -> curved[x, y] != flat[x, y] } }
        assertTrue(strip > 100)
        assertEquals(flat[122, 57], curved[122, 57])
    }

    @Test
    fun prismIsConfinedToTheEdgeAndCanBeDisabled() {
        val painter = RasterGlass(grid())
        val noColor = render(painter, lens.copy(prism = 0f))
        val color = render(painter)
        val count = (25..90).sumOf { y -> (13..26).count { x -> color[x, y] != noColor[x, y] } }
        assertTrue("changed $count", count > 35)
        for (y in 34..79) for (x in 35..208) assertEquals(noColor[x, y], color[x, y])
        val noBend = render(painter, lens.copy(bend = 0f))
        assertTrue(render(painter, lens.copy(bend = 0f, prism = 0f)).sameAs(noBend))
    }

    @Test
    fun progressiveFrostAndTintReduceGridContrastIndependently() {
        val painter = RasterGlass(grid())
        fun contrast(frame: Lens): Int {
            val result = render(painter, frame)
            val row = (92..150).map { Color.red(result[it, 55]) }
            return row.max() - row.min()
        }
        val original = contrast(lens)
        assertTrue(original > 90)
        assertTrue(contrast(lens.copy(haze = 1f)) < 10)
        assertTrue(contrast(lens.copy(opacity = .95f)) < original / 5)
        assertTrue(contrast(lens.copy(haze = .5f)) in 10 until original)
    }

    @Test
    fun mergedLensesSeparateAndReturnToRestWithoutStalePixels() {
        val painter = RasterGlass(grid())
        val circle = lens.copy(bounds = Rect(54f, 24f, 120f, 90f), radius = 33f)
        val before = render(painter, circle)
        val joined = render(painter, circle.copy(trail = 68f, lift = 1f))
        val detached = render(painter, circle.copy(trail = 87f, lift = 1f))
        assertEquals(0, Color.alpha(before[130, 57]))
        assertEquals(255, Color.alpha(joined[121, 57]))
        assertEquals(0, Color.alpha(detached[130, 57]))
        assertTrue(before.sameAs(render(painter, circle)))
    }

    @Test
    fun lightingAndPositionAreLocalToEachSurface() {
        val painter = SurfacePainter(grid())
        val left = render(painter, lens.copy(lift = 1f, focus = Offset(28f, 54f)))
        val right = render(painter, lens.copy(lift = 1f, focus = Offset(202f, 54f)))
        assertFalse(left.sameAs(right))
        val shift = render(painter, lens.copy(origin = Offset(5f, 0f)))
        assertFalse(render(painter).sameAs(shift))
        val soft = render(painter, lens.copy(haze = 1f))
        val raised = render(painter, lens.copy(haze = 1f, lift = 1f, rail = Color.BLUE))
        assertTrue(Color.blue(raised[121, 57]) > Color.blue(soft[121, 57]))
    }

    @Test
    fun brightAndDarkSourcesRetainEdgeReflectionsAtAllOpacityStops() {
        for (source in listOf(Color.WHITE, Color.BLACK)) {
            val texture = createBitmap(240, 110).apply { eraseColor(source) }
            val painter = SurfacePainter(Backdrop(texture, texture, "plain"))
            val values =
                listOf(0f, .5f, 1f).map { v ->
                    val result =
                        render(painter, lens.copy(opacity = v, dark = source == Color.WHITE))
                    assertEquals(255, Color.alpha(result[120, 57]))
                    assertNotEquals(result[120, 57], result[120, 15])
                    Color.green(result[120, 57])
                }
            if (source == Color.WHITE) assertTrue(values[0] > values[1] && values[1] > values[2])
            else assertTrue(values[0] < values[1] && values[1] < values[2])
        }
    }

    @Test
    fun stretchFollowsMomentumStaysBoundedAndResets() {
        val point = Offset(95f, 25f)
        val direction = Offset(1f, 0f)
        val shape = stretch(100f, 50f, 1f, point, direction, 1f)
        assertTrue(shape.scaleX > shape.scaleY)
        assertTrue(shape.x in 0f..5f)
        assertEquals(Stretch(1f, 1f, 0f, 0f), stretch(100f, 50f, 1f, point, direction, 0f))
        val vertical = stretch(100f, 50f, 1f, Offset(50f, 50f), Offset(0f, 1f), 1f)
        assertTrue(vertical.scaleY > vertical.scaleX)
    }

    @Test
    fun olderSettingsHaveDefaultsAndInvalidOpticalParametersAreRejected() {
        val old = Layout(initialized = true)
        val serialized =
            json
                .encodeToString(old)
                .replace(
                    ",\"refraction\":0.86,\"diffusion\":0.64,\"dispersion\":0.57,\"simpleGlass\":false",
                    "",
                )
        assertFalse("refraction" in serialized)
        assertEquals(Look(), decodeLayout(serialized.toByteArray()).profile.look)
        for (bad in
            listOf(Look(diffusion = 1.1f), Look(refraction = -.1f), Look(dispersion = 1.3f))) {
            val corrupt = old.update(old.profile.copy(look = bad))
            assertThrows(IllegalArgumentException::class.java) {
                decodeLayout(json.encodeToString(corrupt).toByteArray(), external = true)
            }
        }
    }
}
