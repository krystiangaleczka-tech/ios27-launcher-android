package pl.hibanax.luma

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.AudioDeviceInfoBuilder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "pl-rPL-w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ControlPanelTest : HomeFixture() {
    @Test
    fun adaptiveBrightnessFollowsSettingsAndIgnoresUpdatesDuringWindowOverride() {
        preview()
        val resolver = home.contentResolver
        val mode = Settings.System.SCREEN_BRIGHTNESS_MODE
        val light = Settings.System.SCREEN_BRIGHTNESS
        val auto = Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        val manual = Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        ui.runOnIdle {
            Settings.System.putInt(resolver, mode, auto)
            Settings.System.putInt(resolver, light, 73)
        }
        ui.onNodeWithContentDescription("Narzędzia").performClick()
        ui.onNodeWithTag("tool-Bright", true).performTouchInput { longClick() }
        ui.onNodeWithText("Jasność automatyczna").assertIsDisplayed()
        val slider = ui.onNodeWithContentDescription("Poziom jasności", true)
        slider.assert(hasStateDescription("Jasność automatyczna"))
        capture("brightness-auto")
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(.63f) }
        ui.onNodeWithText("63%").assertIsDisplayed()
        ui.runOnIdle {
            assertEquals(auto, Settings.System.getInt(resolver, mode))
            assertEquals(73, Settings.System.getInt(resolver, light))
            Settings.System.putInt(resolver, light, 197)
        }
        ui.onNodeWithText("63%").assertIsDisplayed()
        ui.onNodeWithContentDescription("Używaj jasności telefonu").performClick()
        ui.onNodeWithText("Jasność automatyczna").assertIsDisplayed()
        ui.runOnIdle {
            assertEquals(197 / 255f, home.device.brightness, .001f)
            assertEquals(-1f, home.window.attributes.screenBrightness, .01f)
            assertEquals(auto, Settings.System.getInt(resolver, mode))
            Settings.System.putInt(resolver, mode, manual)
        }
        ui.onNodeWithText("Według telefonu").assertIsDisplayed()
        ui.onNodeWithContentDescription("Ustawienia systemowe").performClick()
        ui.runOnIdle {
            assertEquals(
                Settings.ACTION_DISPLAY_SETTINGS,
                shadowOf(home).nextStartedActivity.action,
            )
        }
    }

    @Test
    fun audioRouteChangesRecheckTheVolumeRangeAndLeaveFixedVolumesAlone() {
        preview()
        val manager = home.getSystemService(AudioManager::class.java)
        val audio = shadowOf(manager)
        val stream = AudioManager.STREAM_MUSIC
        val usb =
            AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_USB_HEADSET).build()
        val bluetooth =
            AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()
        ui.runOnIdle {
            audio.setStreamMinVolume(2)
            audio.setStreamMaxVolume(12)
            audio.setStreamVolume(7)
            home.open(Screen.ToolDetails, Tool.Sound.name)
            audio.addOutputDevice(usb, true)
        }
        ui.onNodeWithText("Podłączono słuchawki").assertIsDisplayed()
        ui.onNodeWithText("50%").assertIsDisplayed()
        ui.runOnIdle {
            audio.setStreamMinVolume(4)
            audio.setStreamMaxVolume(8)
            audio.addOutputDevice(bluetooth, true)
        }
        ui.onNodeWithText("Dostępne audio Bluetooth").assertIsDisplayed()
        ui.onNodeWithText("75%").assertIsDisplayed()
        ui.onNodeWithContentDescription("Poziom głośności", true).performSemanticsAction(
            SemanticsActions.SetProgress
        ) {
            it(.5f)
        }
        ui.runOnIdle {
            assertEquals(6, manager.getStreamVolume(stream))
            audio.setStreamMinVolume(6)
            audio.setStreamMaxVolume(6)
            audio.removeOutputDevice(bluetooth, true)
        }
        ui.onNodeWithText("Urządzenie ma stałą głośność").assertIsDisplayed()
        ui.onNodeWithContentDescription("Poziom głośności", true).assertDoesNotExist()
        ui.runOnIdle {
            home.device.sound(0f)
            assertEquals(6, manager.getStreamVolume(stream))
            audio.setStreamMinVolume(0)
            audio.setStreamMaxVolume(12)
            audio.removeOutputDevice(usb, true)
        }
        ui.onNodeWithText("Multimedia").assertIsDisplayed()
        ui.onNodeWithText("50%").assertIsDisplayed()
    }

    @Test
    fun cameraAndPermissionSettingsSuspendTheOverlayUntilHomeReturns() {
        preview()
        val before = home.state
        val scenario = ui.activityRule.scenario
        val role = shadowOf(home.getSystemService(android.app.role.RoleManager::class.java))
        val permissions =
            shadowOf(home.getSystemService(android.app.NotificationManager::class.java))
        ui.runOnIdle {
            @Suppress("DEPRECATION") role.addHeldRole(android.app.role.RoleManager.ROLE_HOME)
            home.refreshRole()
            permissions.setNotificationListenerAccessGranted(
                android.content.ComponentName(home, AlertService::class.java),
                true,
            )
            org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
            home.device.refresh()
            home.device.setOverlay(true)
            home.open(Screen.ToolDetails, Tool.Camera.name)
        }
        ui.onNodeWithText("Otwórz aparat").performClick()
        fun checkReturn(action: String) {
            ui.runOnIdle {
                assertEquals(action, shadowOf(home).nextStartedActivity.action)
                assertTrue(home.prefs.getBoolean("overlayPaused", false))
            }
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            ui.runOnIdle {
                assertFalse(home.prefs.getBoolean("overlayPaused", false))
                assertTrue(home.device.overlayOn)
                assertEquals(before, home.state)
                assertEquals(Screen.ToolDetails, home.layer?.screen)
            }
        }
        checkReturn(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        ui.runOnIdle { home.appPermissions() }
        checkReturn(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        ui.onNodeWithContentDescription("Zamknij").performClick()
        ui.onNodeWithText("Szukaj").assertIsDisplayed()
    }
}
