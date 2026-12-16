package pl.hibanax.luma

import android.graphics.Insets
import android.view.WindowInsets
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class GestureBoundsTest {
    @Test
    fun sideAndBottomBandsRespectBothNavigationModesAtMultipleDensities() {
        for (scale in 1..4) for (width in listOf(320, 360, 412, 480)) {
            val size = IntSize(width * scale, 900 * scale)
            val band = 72f * scale
            for (insets in
                listOf(
                    GestureBounds(30 * scale, 0, 0, 48 * scale),
                    GestureBounds(42 * scale, 16 * scale, 28 * scale, 25 * scale),
                )) for (margin in edgeOptions) {
                val area = insets.withMargin(margin * scale)
                val top = area.top.toFloat()
                val left = area.left.toFloat()
                val right = (size.width - area.right).toFloat()
                val bottom = (size.height - area.bottom).toFloat()
                fun result(x: Float, y: Float) = area.zone(Offset(x, y), size, band)
                assertTrue(area.left >= insets.left && area.right >= insets.right)
                assertNull(result(left - 1, top))
                assertNull(result(left, top - 1))
                assertNull(result(right, top))
                assertNull(result(left, bottom))
                assertEquals(Screen.Alerts, result(left, top))
                assertEquals(Screen.Tools, result(right - 1, top))
                assertEquals(Screen.Search, result(left, bottom - 1))
                assertEquals(Screen.Search, result(left, top + band))
                assertEquals(Screen.Search, result(size.width * LEFT_END, top))
                assertEquals(Screen.Search, result(size.width * RIGHT_START, top))
            }
        }
    }

    @Test
    fun oldProfilesDefaultToSystemAndInvalidMarginsAreRejected() {
        val old = json.encodeToString(Layout(initialized = true)).replace(",\"edgeGuard\":0", "")
        assertFalse("edgeGuard" in old)
        val restored = decodeLayout(old.encodeToByteArray(), external = true)
        assertEquals(0, restored.profile.look.edgeGuard)
        for (value in listOf(-1, 1, 10000)) {
            val invalid = restored.update(Profile(look = Look(edgeGuard = value)))
            assertTrue(
                runCatching {
                        decodeLayout(
                            json.encodeToString(invalid).encodeToByteArray(),
                            external = true,
                        )
                    }
                    .isFailure
            )
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "pl-rPL-w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GestureZonesTest : HomeFixture() {
    private fun openMap() {
        ui.onNodeWithContentDescription("Ustawienia Luma").performClick()
        ui.onNodeWithText("Strefy gestów").performScrollTo().performClick()
        ui.onNodeWithTag("zone-map").assertIsDisplayed()
    }

    private fun swipe(x: Float, y: Float, dx: Float = 0f, dy: Float = 230f) {
        ui.onRoot().performTouchInput {
            val from = Offset(width * x, height * y)
            swipe(from, from + Offset(dx, dy), 280)
        }
        ui.waitForIdle()
    }

    @Test
    fun mapShowsWhereSwipesStartAndCancelLeavesTheProfileUntouched() {
        preview()
        val before = home.state
        openMap()
        ui.onNodeWithText("36 dp").performScrollTo().performClick()
        for ((x, label) in
            listOf(
                .03f to "Poza strefą Lumy",
                .20f to "Powiadomienia",
                .50f to "Szukaj",
                .83f to "Narzędzia",
            )) {
            swipe(x, .054f)
            ui.onNodeWithText(label).assertIsDisplayed()
            ui.runOnIdle { assertEquals(Screen.GestureZones, home.layer?.screen) }
        }
        capture("gestures")
        swipe(.78f, .24f, -325f, 0f)
        ui.onNodeWithText("Ruch w lewo").assertIsDisplayed()
        ui.onRoot().performTouchInput {
            down(Offset(width * .20f, height * .054f))
            moveBy(Offset(0f, 147f))
            cancel()
        }
        ui.onNodeWithText("Wypróbuj gest").assertIsDisplayed()
        ui.onNodeWithContentDescription("Zamknij").performClick()
        ui.runOnIdle {
            assertEquals(before, home.state)
            assertEquals(before, LayoutStore(home.filesDir).load())
        }
    }

    @Test
    fun savedGuardStopsBothPageAndPanelSwipesButNotTapsOrInteriorGestures() {
        preview()
        openMap()
        ui.onNodeWithText("36 dp").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Zapisz").performClick()
        ui.activityRule.scenario.recreate()
        ui.waitUntil(7500) { !home.loading }
        ui.runOnIdle { assertEquals(36, home.look.edgeGuard) }
        val pager = ui.onNodeWithTag("page-handle")
        swipe(.98f, .4f, -720f, 0f)
        pager.assert(hasStateDescription("Strona 1 z 2"))
        swipe(.02f, .4f, 720f, 0f)
        pager.assert(hasStateDescription("Strona 1 z 2"))
        swipe(.02f, .054f)
        swipe(.98f, .054f)
        ui.runOnIdle { assertNull(home.layer) }
        ui.onNodeWithContentDescription("Powiadomienia").performTouchInput { click() }
        ui.runOnIdle {
            assertEquals(Screen.Alerts, home.layer?.screen)
            home.back()
        }
        swipe(.8f, .054f)
        ui.runOnIdle {
            assertEquals(Screen.Tools, home.layer?.screen)
            home.back()
        }
        swipe(.87f, .4f, -590f, 0f)
        pager.assert(hasStateDescription("Strona 2 z 2"))
    }

    @Test
    fun asymmetricBackInsetsAndButtonNavigationUpdateWithoutRestart() {
        preview()
        fun bars(left: Int, right: Int, bottom: Int) {
            ui.runOnIdle {
                val insets =
                    WindowInsets.Builder()
                        .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, 72, 0, 0))
                        .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
                        .setInsets(
                            WindowInsets.Type.systemGestures(),
                            Insets.of(left, 72, right, bottom),
                        )
                        .build()
                home.window.decorView.dispatchApplyWindowInsets(insets)
            }
            ui.waitForIdle()
        }
        bars(56, 84, 48)
        swipe(.935f, .4f, -660f, 0f)
        ui.onNodeWithTag("page-handle").assert(hasStateDescription("Strona 1 z 2"))
        swipe(.05f, .06f)
        ui.runOnIdle { assertNull(home.layer) }
        swipe(.23f, .06f)
        ui.runOnIdle {
            assertEquals(Screen.Alerts, home.layer?.screen)
            home.back()
        }
        bars(0, 0, 96)
        val root = ui.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(
            ui.onNodeWithTag("dock").fetchSemanticsNode().boundsInRoot.bottom <= root.bottom - 96
        )
        swipe(.935f, .4f, -660f, 0f)
        ui.onNodeWithTag("page-handle").assert(hasStateDescription("Strona 2 z 2"))
        ui.onNodeWithContentDescription("Narzędzia").performTouchInput { click() }
        ui.runOnIdle { assertEquals(Screen.Tools, home.layer?.screen) }
    }
}
