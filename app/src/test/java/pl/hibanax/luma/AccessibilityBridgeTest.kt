package pl.hibanax.luma

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.*
import androidx.core.view.descendants
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercise the Android node provider used by screen readers, including the native action IDs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "pl-rPL-w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccessibilityBridgeTest : HomeFixture() {
    private fun perform(node: SemanticsNodeInteraction, label: String? = null) {
        val id = node.fetchSemanticsNode().id
        // Compose merges icon and text labels for tests. Android can expose them as
        // separate virtual children of the clickable node.
        val unmerged =
            ui.onNode(SemanticsMatcher("control $id") { it.id == id }, useUnmergedTree = true)
                .fetchSemanticsNode()
        ui.runOnIdle {
            val root = home.window.decorView as ViewGroup
            val provider =
                root.descendants
                    .mapNotNull { it.accessibilityNodeProvider }
                    .first {
                        it.createAccessibilityNodeInfo(id) != null
                    }
            val info = requireNotNull(provider.createAccessibilityNodeInfo(id))
            assertTrue(info.isEnabled)
            assertTrue(info.isVisibleToUser)
            fun hasSpokenLabel(item: SemanticsNode): Boolean {
                val native = provider.createAccessibilityNodeInfo(item.id)
                if (
                    native != null &&
                        native.isVisibleToUser &&
                        (!native.contentDescription.isNullOrBlank() || !native.text.isNullOrBlank())
                )
                    return true
                return item.children.any(::hasSpokenLabel)
            }
            assertTrue("Missing accessible name for $id", hasSpokenLabel(unmerged))
            val action =
                info.actionList.single {
                    if (label == null) it.id == AccessibilityNodeInfo.ACTION_CLICK
                    else it.label?.toString() == label
                }
            assertTrue(provider.performAction(id, action.id, null))
        }
        ui.waitForIdle()
    }

    @Test
    fun spokenFeedbackServiceCanOpenPanelsAndSettingsWithoutSwipeOrLongPress() {
        preview()
        val manager = shadowOf(home.getSystemService(AccessibilityManager::class.java))
        val reader =
            AccessibilityServiceInfo().apply {
                feedbackType = AccessibilityServiceInfo.FEEDBACK_SPOKEN
                flags = AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE
            }
        try {
            ui.runOnIdle {
                manager.setEnabledAccessibilityServiceList(listOf(reader))
                manager.setEnabled(true)
                manager.setTouchExplorationEnabled(true)
            }
            ui.activityRule.scenario.recreate()
            ui.waitUntil(7500) { !home.loading }
            perform(ui.onNodeWithContentDescription("Narzędzia"))
            ui.runOnIdle { assertEquals(Screen.Tools, home.layer?.screen) }
            perform(ui.onNodeWithContentDescription("Zamknij"))
            perform(ui.onNodeWithTag("page-handle"), "Następna strona")
            ui.onNodeWithTag("page-handle").assert(hasStateDescription("Strona 2 z 2"))
            ui.runOnIdle { home.save(home.state.startTimer(System.currentTimeMillis(), 300000L)) }
            perform(ui.onNodeWithTag("capsule"), "Ustawienia Luma")
            ui.runOnIdle { assertEquals(Screen.Settings, home.layer?.screen) }
            perform(ui.onNodeWithText("Odzyskiwanie i dostęp"))
            ui.runOnIdle { assertEquals(Screen.Recovery, home.layer?.screen) }
        } finally {
            ui.runOnIdle {
                manager.setTouchExplorationEnabled(false)
                manager.setEnabled(false)
                manager.setEnabledAccessibilityServiceList(emptyList())
            }
        }
    }
}
