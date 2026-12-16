package pl.hibanax.luma

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The switch follows LiquidGlassKit's drag rules. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "pl-rPL-w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassControlsTest : HomeFixture() {
    private fun simpleGlassSwitch(): SemanticsNodeInteraction {
        preview()
        ui.onNodeWithContentDescription("Ustawienia Luma").performClick()
        ui.onNodeWithText("Wygląd i szkło").performScrollTo().performClick()
        ui.onNodeWithText("Proste szkło").performScrollTo()
        return ui.onAllNodesWithTag("glass-switch", true)[0]
    }

    @Test
    fun aShortDragThatNeverReachesTheFarEndStillToggles() {
        val switch = simpleGlassSwitch()
        switch.performTouchInput {
            // Even towards the side it already shows, as UISwitch and LiquidGlassKit do.
            down(centerLeft + Offset(20f * density, 0f))
            moveBy(Offset(-12f * density, 0f))
            moveBy(Offset(-13f * density, 0f))
            up()
        }
        ui.runOnIdle { assertTrue(home.look.simpleGlass) }
    }

    @Test
    fun draggingToTheFarEndAndBackLeavesTheSwitchAsItWas() {
        val switch = simpleGlassSwitch()
        switch.performTouchInput {
            down(centerLeft + Offset(20f * density, 0f))
            moveBy(Offset(12f * density, 0f))
            moveBy(Offset(30f * density, 0f))
            moveBy(Offset(-30f * density, 0f))
            moveBy(Offset(-30f * density, 0f))
            up()
        }
        ui.runOnIdle { assertFalse(home.look.simpleGlass) }
    }
}
