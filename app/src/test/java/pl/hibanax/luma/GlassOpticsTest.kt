package pl.hibanax.luma

import android.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import kotlin.math.abs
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

    private fun render(painter: MeshGlass, frame: Lens = lens) =
        createBitmap(size.width, size.height).also { painter.draw(Canvas(it), frame) }

    private fun near(a: Int, b: Int, tolerance: Int) =
        abs(Color.red(a) - Color.red(b)) <= tolerance &&
            abs(Color.green(a) - Color.green(b)) <= tolerance &&
            abs(Color.blue(a) - Color.blue(b)) <= tolerance &&
            abs(Color.alpha(a) - Color.alpha(b)) <= tolerance

    @Test
    fun softwareCanvasOnNewAndroidKeepsContentInsideTheShape() {
        val painter = MeshGlass(grid())

        val result = render(painter)
        assertEquals(0, Color.alpha(result[13, 13]))
        assertEquals(255, Color.alpha(result[114, 56]))
        assertTrue(Color.red(result[114, 56]) > Color.red(result[111, 56]))
    }

    @Test
    fun hardwareCanvasRecordsTheMeshWithAllInputs() {
        val painter = MeshGlass(grid())
        val node = RenderNode("glass")
        node.setPosition(0, 0, size.width, size.height)
        val canvas = node.beginRecording()
        try {
            painter.draw(canvas, lens)
            painter.draw(
                canvas,
                lens.copy(
                    lift = 1f,
                    trail = 8f,
                    rail = Rail(Rect(0f, 50f, 244f, 64f), Color.BLUE, Color.GREEN, 120f),
                    wash = Color.argb(38, 230, 242, 255),
                ),
            )
        } finally {
            node.endRecording()
        }
        assertTrue(node.hasDisplayList())
    }

    @Test
    @Config(sdk = [31])
    fun android12RefractsTheGridAndKeepsTheCentreSharp() {
        val painter = MeshGlass(grid())
        val curved = render(painter)
        val flat = render(painter, lens.copy(bend = 0f))
        val strip = (24..90).sumOf { y -> (14..25).count { x -> curved[x, y] != flat[x, y] } }
        assertTrue(strip > 100)
        assertEquals(flat[122, 57], curved[122, 57])
    }

    @Test
    fun prismIsConfinedToTheEdgeAndCanBeDisabled() {
        val painter = MeshGlass(grid())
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
        val painter = MeshGlass(grid())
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
        val painter = MeshGlass(grid())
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
    fun aStretchedPillKeepsOneEvenRimWhileItsStraightRunsOverlap() {
        val texture = createBitmap(244, 114).apply { eraseColor(Color.GRAY) }
        val painter = MeshGlass(Backdrop(texture, texture, "plain"))
        val pill = lens.copy(bounds = Rect(20f, 40f, 140f, 80f), radius = 20f, trail = 40f)
        assertEquals(0f, pill.spacing)
        val result = render(painter, pill)
        val single =
            render(
                MeshGlass(Backdrop(texture, texture, "plain")),
                lens.copy(bounds = Rect(20f, 40f, 180f, 80f), radius = 20f),
            )
        // The former cubic join deepened the overlap. Now the rim matches one longer pill.
        for (y in 40..45)
            for (x in 44..156) assertTrue("x=$x y=$y", near(single[x, y], result[x, y], 2))
    }

    @Test
    fun aDetachedTrailingDropRefractsLikeTheSameLensAtRest() {
        val painter = MeshGlass(grid())
        val drop = lens.copy(bounds = Rect(20f, 37f, 60f, 77f), radius = 20f, bend = .9f)
        val apart = render(painter, drop.copy(trail = 120f))
        val alone =
            render(MeshGlass(grid()), drop.copy(bounds = Rect(140f, 37f, 180f, 77f)))
        // The mesh samples the two outlines at different points, so allow small steps.
        var differences = 0
        for (y in 37 until 77) for (x in 140 until 180) if (!near(apart[x, y], alone[x, y], 24)) differences++
        assertTrue("differences $differences", differences < 32)
    }

    @Test
    fun touchingDropsShareOneSmoothBridge() {
        val painter = MeshGlass(grid())
        val circle = lens.copy(bounds = Rect(20f, 37f, 60f, 77f), radius = 20f)
        assertTrue(circle.copy(trail = 42f).spacing > 9f)
        val joined = render(painter, circle.copy(trail = 42f))
        // Two pixels apart, the drops are joined by a neck well above and below the axis.
        for (y in 51..62) assertEquals("y=$y", 255, Color.alpha(joined[61, y]))
        assertEquals(0, Color.alpha(joined[61, 40]))
        val apart = render(painter, circle.copy(trail = 46f))
        assertTrue(Color.alpha(apart[63, 57]) < 16)
    }

    @Test
    fun aClearKnobShowsItsTrackAboveThePanelPigmentAndUnderItsOwnTint() {
        val painter = MeshGlass(grid())
        val track = Rail(Rect(0f, 50f, 244f, 64f), Color.GREEN, Color.RED, 122f)
        // Full panel pigment: the wallpaper is gone, the track is not.
        val knob = render(painter, lens.copy(opacity = 1f, dark = true, rail = track))
        assertTrue(Color.green(knob[80, 57]) > 200 && Color.red(knob[80, 57]) < 60)
        assertTrue(Color.red(knob[160, 57]) > 200 && Color.green(knob[160, 57]) < 60)
        assertTrue(Color.green(knob[80, 30]) < 60)
        val tinted =
            render(
                painter,
                lens.copy(opacity = 1f, dark = true, rail = track, wash = Color.argb(128, 255, 255, 255)),
            )
        assertTrue(Color.green(tinted[80, 30]) in 120..160)
        assertTrue(Color.red(tinted[80, 57]) in 110..150)
    }

    @Test
    fun lightingAndPositionAreLocalToEachSurface() {
        val painter = MeshGlass(grid())
        val left = render(painter, lens.copy(lift = 1f, focus = Offset(28f, 54f)))
        val right = render(painter, lens.copy(lift = 1f, focus = Offset(202f, 54f)))
        assertFalse(left.sameAs(right))
        val shift = render(painter, lens.copy(origin = Offset(5f, 0f)))
        assertFalse(render(painter).sameAs(shift))
        val soft = render(painter, lens.copy(haze = 1f))
        val track = Rail(Rect(0f, 52f, 244f, 62f), Color.BLUE)
        val raised = render(painter, lens.copy(haze = 1f, lift = 1f, rail = track))
        assertTrue(Color.blue(raised[121, 57]) > Color.blue(soft[121, 57]))
    }

    @Test
    fun brightAndDarkSourcesKeepEdgeLightWhereThereIsContrast() {
        for (source in listOf(Color.WHITE, Color.BLACK)) {
            val texture = createBitmap(240, 110).apply { eraseColor(source) }
            val painter = MeshGlass(Backdrop(texture, texture, "plain"))
            val values =
                listOf(0f, .5f, 1f).map { v ->
                    val result =
                        render(painter, lens.copy(opacity = v, dark = source == Color.WHITE))
                    assertEquals(255, Color.alpha(result[120, 57]))
                    // The rim only adds light, so it shows wherever the glass is not white already.
                    if (Color.green(result[120, 57]) < 240)
                        assertNotEquals(result[120, 57], result[120, 15])
                    Color.green(result[120, 57])
                }
            if (source == Color.WHITE) assertTrue(values[0] > values[1] && values[1] > values[2])
            else assertTrue(values[0] < values[1] && values[1] < values[2])
        }
    }

    @Test
    fun theRimFollowsAnOutlineMadeOfCurves() {
        val painter = MeshGlass(grid())
        // A circle drawn with cubic curves, as the icon outline is.
        val curves = Path().apply {
            val c = .5523f * 45f
            moveTo(122f, 12f)
            cubicTo(122f + c, 12f, 167f, 57f - c, 167f, 57f)
            cubicTo(167f, 57f + c, 122f + c, 102f, 122f, 102f)
            cubicTo(122f - c, 102f, 77f, 57f + c, 77f, 57f)
            cubicTo(77f, 57f - c, 122f - c, 12f, 122f, 12f)
            close()
        }
        val round = lens.copy(bounds = Rect(77f, 12f, 167f, 102f), radius = 18f, outline = curves)
        val curved = render(painter, round)
        val flat = render(MeshGlass(grid()), round.copy(bend = 0f))
        assertEquals(0, Color.alpha(curved[80, 15]))
        assertEquals(255, Color.alpha(curved[122, 57]))
        val rim = (40..74).sumOf { y -> (78..92).count { x -> curved[x, y] != flat[x, y] } }
        assertTrue("rim $rim", rim > 60)
        assertEquals(flat[122, 57], curved[122, 57])
    }

    @Test
    fun glassOnAPanelShowsNoWallpaperOnlyItsPigmentAndLight() {
        val painter = MeshGlass(grid())
        val result = render(painter, lens.copy(opacity = .5f, dark = true, sample = false))
        // Half pigment, no wallpaper: the middle stays translucent and even across the grid.
        assertTrue(Color.alpha(result[114, 56]) in 120..200)
        assertTrue(near(result[114, 56], result[111, 56], 3))
        assertNotEquals(result[120, 57], result[120, 13])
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
