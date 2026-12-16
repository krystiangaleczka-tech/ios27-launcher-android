package pl.hibanax.luma

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.provider.Settings
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "pl-rPL-w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecoveryTest : HomeFixture() {
    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()

    private fun recovery() {
        ui.onNodeWithContentDescription("Ustawienia Luma").performClick()
        tap("Odzyskiwanie i dostęp")
        ui.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Odzyskiwanie"))
            .assertExists()
    }

    @Test
    fun previewCancelRestoreAndReopenPreserveCurrentTimer() {
        preview()
        val before = home.state
        val changed = before.addPage("extra").startTimer(System.currentTimeMillis(), 300000)
        ui.runOnIdle { home.save(changed) }
        val actions =
            ui.onNodeWithTag("capsule").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        ui.runOnIdle { assertTrue(actions.single { it.label == "Ustawienia Luma" }.action()) }
        tap("Odzyskiwanie i dostęp")
        ui.waitUntil(7500) {
            ui.onAllNodesWithText("Poprzedni zapis").fetchSemanticsNodes().isNotEmpty()
        }
        capture("recovery")
        tap("Poprzedni zapis")
        ui.onNodeWithText("Teraz").assertIsDisplayed()
        capture("restore")
        tap("Anuluj")
        ui.runOnIdle {
            assertEquals(changed, home.state)
            assertEquals(changed, LayoutStore(home.filesDir).load())
        }
        ui.waitUntil(7500) {
            ui.onAllNodesWithText("Poprzedni zapis").fetchSemanticsNodes().isNotEmpty()
        }
        tap("Poprzedni zapis")
        tap("Przywróć układ")
        ui.waitUntil(7500) { !home.importing && home.layer == null }
        val expected = before.copy(timer = changed.timer, timerDuration = changed.timerDuration)
        ui.runOnIdle {
            assertEquals(expected, home.state)
            assertEquals(expected, LayoutStore(home.filesDir).load())
            assertEquals(changed, decodeLayout(File(home.filesDir, "previous.json").readBytes()))
        }
        ui.activityRule.scenario.recreate()
        ui.waitUntil(7500) { !home.loading }
        ui.runOnIdle { assertEquals(expected, home.state) }
    }

    @Test
    fun damagedBackupOffersImportWithoutReplacingTheCurrentLayout() {
        preview()
        val before = home.state
        ui.runOnIdle {
            assertEquals(before, LayoutStore(home.filesDir).load())
            File(home.filesDir, "previous.json").writeText("broken")
        }
        recovery()
        ui.waitUntil(7500) {
            ui.onAllNodesWithText("Brak poprawnego", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        ui.onNodeWithText("Poprzedni zapis").assertDoesNotExist()
        tap("Wczytaj z pliku")
        ui.runOnIdle {
            val request = shadowOf(home).nextStartedActivityForResult
            assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT, request.intent.action)
            shadowOf(home).receiveResult(request.intent, android.app.Activity.RESULT_CANCELED, null)
            assertEquals(before, home.state)
            assertEquals(before, LayoutStore(home.filesDir).load())
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun disconnectAndRevokeEveryOptionalPermissionWithoutLosingHomeSettings() {
        preview()
        val original = home.state
        val role = shadowOf(home.getSystemService(RoleManager::class.java))
        val notifications = shadowOf(home.getSystemService(NotificationManager::class.java))
        val component = ComponentName(home, AlertService::class.java)
        val app = shadowOf(home.application)
        val service = ui.runOnIdle {
            role.addHeldRole(RoleManager.ROLE_HOME)
            home.refreshRole()
            notifications.setNotificationListenerAccessGranted(component, true)
            ShadowSettings.setCanDrawOverlays(true)
            app.grantPermissions(Manifest.permission.CAMERA)
            home.prefs
                .edit()
                .putStringSet("sources", setOf("demo.chat"))
                .putBoolean("reveal", true)
                .putBoolean("overlay", true)
                .apply()
            home.device.refresh()
            Robolectric.buildService(AlertService::class.java).create().get().apply {
                shadowOf(this).addActiveNotification(notice(this, 1))
                onListenerConnected()
            }
        }
        try {
            ui.runOnIdle { assertNotNull(Live.alerts.single().body) }
            recovery()
            ui.onAllNodesWithText("Dostęp przyznany").assertCountEquals(3)
            tap("Odłącz w Luma")
            tap("Anuluj")
            ui.runOnIdle { assertNotNull(Live.alerts.single().body) }
            tap("Odłącz w Luma")
            tap("Odłącz źródła i nakładkę")
            ui.runOnIdle {
                assertTrue(Live.alerts.isEmpty())
                assertEquals(1, service.activeNotifications.size)
                assertFalse(home.device.overlayOn)
                assertFalse(home.prefs.getBoolean("reveal", false))
                assertTrue(home.prefs.getStringSet("sources", emptySet()).isNullOrEmpty())
            }
            ui.onAllNodesWithText("Dostęp przyznany").assertCountEquals(3)
            for ((label, target) in
                listOf(
                    "Aparat do latarki" to Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "Wyświetlanie nad aplikacjami" to Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    "Powiadomienia i multimedia" to Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
                    "Zmień ekran główny" to Settings.ACTION_HOME_SETTINGS,
                )) {
                tap(label)
                ui.runOnIdle { assertEquals(target, shadowOf(home).nextStartedActivity.action) }
            }
            ui.runOnIdle {
                role.removeHeldRole(RoleManager.ROLE_HOME)
                notifications.setNotificationListenerAccessGranted(component, false)
                ShadowSettings.setCanDrawOverlays(false)
                app.denyPermissions(Manifest.permission.CAMERA)
            }
            ui.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            ui.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            ui.onAllNodesWithText("Brak dostępu").assertCountEquals(3)
            ui.onNodeWithText("Luma działa w podglądzie").assertIsDisplayed()
            ui.runOnIdle {
                assertFalse(Live.connected)
                assertFalse(home.isHome)
                assertFalse(home.device.overlayOn)
                assertEquals(original, home.state)
            }
        } finally {
            ui.runOnIdle { service.onDestroy() }
        }
    }

    @Test
    @Config(qualifiers = "pl-rPL-w320dp-h640dp-xhdpi")
    fun largePrintStillHasReachableNamedActionsAndRespectsSystemMotion() {
        preview()
        val scale = RuntimeEnvironment.getFontScale()
        val setting = Settings.Global.ANIMATOR_DURATION_SCALE
        val old = Settings.Global.getFloat(home.contentResolver, setting, 1f)
        try {
            ui.runOnIdle {
                RuntimeEnvironment.setFontScale(1.5f)
                Settings.Global.putFloat(home.contentResolver, setting, 0f)
            }
            ui.activityRule.scenario.recreate()
            ui.waitUntil(7500) { !home.loading }
            ui.runOnIdle {
                assertTrue(home.look.still)
                assertFalse(home.state.profile.look.still)
            }
            recovery()
            ui.onNodeWithText("Ekran główny")
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            ui.onNodeWithText("Zmień ekran główny").performScrollTo().assertHeightIsAtLeast(48.dp)
            ui.onNodeWithText("Ustawienia dostępności")
                .performScrollTo()
                .assertIsDisplayed()
                .assertHasClickAction()
                .performClick()
            ui.runOnIdle {
                assertEquals(
                    Settings.ACTION_ACCESSIBILITY_SETTINGS,
                    shadowOf(home).nextStartedActivity.action,
                )
            }
            ui.onNodeWithContentDescription("Zamknij").assertIsDisplayed().performClick()
            ui.onNodeWithText("Odzyskiwanie i dostęp").performScrollTo().assertIsDisplayed()
        } finally {
            ui.runOnIdle {
                RuntimeEnvironment.setFontScale(scale)
                Settings.Global.putFloat(home.contentResolver, setting, old)
            }
        }
    }
}
