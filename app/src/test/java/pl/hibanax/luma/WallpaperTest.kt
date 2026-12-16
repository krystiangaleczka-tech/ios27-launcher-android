package pl.hibanax.luma

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperTest {
    @Test
    fun automaticLabelsPreferContrastAndIgnoreAnIsolatedHighlight() {
        val image = Bitmap.createBitmap(21, 21, Bitmap.Config.ARGB_8888)
        val background = Backdrop(image, image, "test")
        image.eraseColor(Color.BLACK)
        image.setPixel(10, 10, Color.WHITE)
        assertFalse(background.darkCaption(.5f, .5f, .3f))
        image.eraseColor(Color.WHITE)
        image.setPixel(10, 10, Color.BLACK)
        assertTrue(background.darkCaption(.5f, .5f, .3f))
        assertTrue(background.darkCaption(1f, 1f, .2f))
        assertTrue(background.darkCaption(0f, 0f, .2f))
    }

    @Test
    fun pearlHasLegibleCaptionsOnBothTheLightAndDarkFolds() {
        val paper = Pictures.render(RuntimeEnvironment.getApplication(), Paper(), 824, 1830)
        fun sample(x: Float, y: Float): String {
            val small = paper.frosted
            val color = small.getPixel((small.width * x).toInt(), (small.height * y).toInt())
            return "paper=${paper.source}, source=${paper.sample(x,y).toUInt().toString(16)}, thumbnail=${color.toUInt().toString(16)}"
        }
        assertTrue(sample(.72f, .28f), paper.darkCaption(.72f, .28f, .06f))
        assertFalse(sample(.85f, .77f), paper.darkCaption(.85f, .77f, .06f))
        assertTrue(paper.frosted.width < paper.image.width)
        assertTrue(paper.frosted.height < paper.image.height)
        assertEquals(255, Color.alpha(paper.frosted.getPixel(0, 0)))
    }

    @Test
    fun cachedWallpaperStillCoversTheWindowAfterDensityChanges() {
        val context = RuntimeEnvironment.getApplication()
        val src = Pictures.source(context, "tide")
        val previous = src.density
        try {
            src.density = 160
            val original = Pictures.render(context, Paper("tide"), 360, 800)
            src.density = 640
            val changed = Pictures.render(context, Paper("tide"), 360, 800)
            for (x in listOf(.03f, .5f, .97f)) for (y in listOf(.03f, .5f, .97f)) {
                assertEquals(255, Color.alpha(changed.sample(x, y)))
                assertEquals(original.sample(x, y), changed.sample(x, y))
            }
        } finally {
            src.density = previous
        }
    }
}
