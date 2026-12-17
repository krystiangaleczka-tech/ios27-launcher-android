package pl.hibanax.luma

import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31, 37], qualifiers = "pl-rPL-w360dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassTest {
    init {
        // Robolectric 31 does not auto-grant the app's own AndroidX signature permission.
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app)
            .grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
    }

    @get:Rule val ui = createAndroidComposeRule<HomeActivity>()

    @Test
    fun onlyTheRimRefractsAndTracksTheWallpaper() {
        // The white stripe is inside the lens, away from the pixels we probe.
        val detail =
            createBitmap(256, 256).apply {
                eraseColor(Color.BLACK)
                for (x in 10..19) for (y in 0 until height) setPixel(x, y, Color.WHITE)
            }
        val paper = Backdrop(detail, createBitmap(8, 8).apply { eraseColor(Color.BLACK) }, "test")
        var x by mutableIntStateOf(0)
        var solid by mutableStateOf(false)
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(
                    LocalLook provides Look(opacity = 0f, solid = solid),
                    LocalBackdrop provides paper,
                    LocalDisplay provides IntSize(256, 256),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier.offset { IntOffset(x, 0) }
                                .size(128.dp)
                                .glass(RoundedCornerShape(24.dp), strength = 0f)
                        ) {
                            Box(Modifier.align(Alignment.Center).size(8.dp).background(Coral))
                        }
                    }
                }
            }
        }
        fun render() = ui.runOnIdle {
            createBitmap(256, 128).apply { ui.activity.window.decorView.draw(Canvas(this)) }
        }

        val first = render()
        assertTrue(Color.red(first.getPixel(1, 64)) > 130)
        assertTrue(Color.red(first.getPixel(16, 64)) < 45)
        assertEquals(Coral.toArgb(), first.getPixel(64, 64))
        assertTrue(
            (1..6).any {
                val pixel = first.getPixel(it, 64)
                kotlin.math.abs(Color.red(pixel) - Color.blue(pixel)) > 12
            }
        )
        ui.runOnIdle { x = 64 }
        val moved = render()
        assertTrue(Color.red(moved.getPixel(65, 64)) < 85)
        assertEquals(Coral.toArgb(), moved.getPixel(128, 64))

        ui.runOnIdle { solid = true }
        val opaque = render()
        for (i in 0..55) assertEquals(Ink.toArgb(), opaque.getPixel(64 + i, 64))
    }
}
