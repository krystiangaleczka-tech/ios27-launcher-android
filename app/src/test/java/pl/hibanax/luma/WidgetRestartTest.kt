package pl.hibanax.luma

import android.content.Context
import androidx.core.content.edit
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "pl-rPL-w412dp-h915dp-xhdpi")
class WidgetRestartTest {
    @Test
    fun freshHomeRestoresWidgetsWithoutOpeningAnything() {
        val app = RuntimeEnvironment.getApplication()
        val dir = System.getenv("LUMA_RESTART_DIR")
        val expected =
            if (dir != null) {
                // qa/widget-restart.sh runs the gesture test in a separate Gradle test process.
                val layout = File(dir, "layout.json")
                val previous = File(dir, "writer.pid").readText().trim()
                assertNotEquals(previous, ProcessHandle.current().pid().toString())
                layout.copyTo(File(app.filesDir, "layout.json"), overwrite = true)
                File(dir, "reader.pid").writeText(ProcessHandle.current().pid().toString())
                decodeLayout(layout.readBytes())
            } else {
                // Also exercise a standalone cold start during the ordinary test suite.
                val initial =
                    Layout(
                            pages = listOf("one", "two"),
                            initialized = true,
                            tiles =
                                listOf(
                                    Tile.card(Card.Clock),
                                    Tile.card(Card.Calendar, 4, 4, "two"),
                                    Tile.card(Card.Battery, page = TODAY),
                                ),
                        )
                        .select("two")
                LayoutStore(app.filesDir).save(initial) { error("save") }
                initial
            }
        app.getSharedPreferences("private", Context.MODE_PRIVATE).edit { putBoolean("seen", true) }
        val controller = Robolectric.buildActivity(HomeActivity::class.java).setup()
        try {
            val home = controller.get()
            assertEquals(expected, home.state)
            assertFalse(home.welcome)
            assertFalse(home.rescue)
            assertFalse(home.editing)
            assertNull(home.layer)
            assertNull(shadowOf(home).peekNextStartedActivityForResult())
            assertTrue(home.state.tiles.any { it.card == Card.Clock && it.page != TODAY })
            assertTrue(home.state.tiles.any { it.card == Card.Battery && it.page == TODAY })
            val calendar = home.state.tiles.single { it.card == Card.Calendar && it.page != TODAY }
            assertEquals(4, calendar.w)
            assertEquals(4, calendar.h)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
