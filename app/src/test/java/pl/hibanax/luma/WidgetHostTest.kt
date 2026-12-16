package pl.hibanax.luma

import android.app.Activity
import android.appwidget.*
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAppWidgetHost

@Implements(AppWidgetHost::class)
class TrackingHost : ShadowAppWidgetHost() {
    val freed = mutableListOf<Int>()

    @Implementation
    fun deleteAppWidgetId(widgetId: Int) {
        freed += widgetId
    }
}

internal fun providerFixture(config: Boolean = false): AppWidgetProviderInfo {
    val packageId = "test.pogoda"
    val activity =
        ActivityInfo().apply {
            packageName = packageId
            name = "test.pogoda.Prognoza"
            nonLocalizedLabel = "Prognoza"
            applicationInfo = ApplicationInfo().also { it.packageName = packageId }
        }
    return AppWidgetProviderInfo().apply {
        provider = ComponentName(packageId, activity.name)
        if (config) configure = ComponentName(packageId, "test.pogoda.Ustawienia")
        AppWidgetProviderInfo::class.java.getField("providerInfo").set(this, activity)
        resizeMode = AppWidgetProviderInfo.RESIZE_BOTH
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], shadows = [TrackingHost::class])
class WidgetHostTest {
    private val scenario = Robolectric.buildActivity(HomeActivity::class.java).setup()
    private val home
        get() = scenario.get()

    private val host
        get() = shadowOf(home.host) as TrackingHost

    private val manager
        get() = shadowOf(home.widgets)

    private val old = Tile(apps = listOf("0/test.App"), slot = 6)
    private val card = Tile.card(Card.Host, slot = old.slot).copy(id = old.id)
    private val initial = Layout(tiles = listOf(old), initialized = true)

    private fun awaitImport() {
        // Queue the read behind the single writer before delivering the main-thread callback.
        val disk = LayoutStore(home.filesDir).load()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertFalse(home.importing)
        assertEquals(disk, home.state)
    }

    private fun answer(action: String, result: Int, id: Int) {
        val request = shadowOf(home).nextStartedActivityForResult
        assertNotNull("Expected $action", request)
        assertEquals(action, request.intent.action)
        shadowOf(home)
            .receiveResult(
                request.intent,
                result,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
            )
    }

    @Test
    fun cancelBindAndRejectUnexpectedResultIdWithoutRemovingShortcut() {
        val info = providerFixture()
        home.save(initial)
        manager.addInstalledProvider(info)
        manager.setAllowedToBindAppWidgets(false)
        host.setAppWidgetIdToAllocate(71)
        home.bind(card, info)
        answer(AppWidgetManager.ACTION_APPWIDGET_BIND, Activity.RESULT_CANCELED, 71)
        assertEquals(initial, home.state)
        host.setAppWidgetIdToAllocate(72)
        home.bind(card, info)
        answer(AppWidgetManager.ACTION_APPWIDGET_BIND, Activity.RESULT_OK, 88)
        assertEquals(initial, home.state)
        assertEquals(listOf(71, 72), host.freed)
    }

    @Test
    fun configureCancelAndProviderRemovalLeaveRecoverableSpot() {
        val info = providerFixture(true)
        home.save(initial)
        manager.addInstalledProvider(info)
        manager.setAllowedToBindAppWidgets(true)
        host.setAppWidgetIdToAllocate(81)
        home.bind(card, info)
        answer(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE, Activity.RESULT_CANCELED, 81)
        assertEquals(initial, home.state)
        assertEquals(listOf(81), host.freed)
        host.setAppWidgetIdToAllocate(82)
        home.bind(card, info)
        answer(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE, Activity.RESULT_OK, 82)
        val connected = home.state.tiles.single()
        assertEquals(82, connected.widgetId)
        assertEquals(old.slot, connected.slot)
        home.host.onAppWidgetRemoved(82)
        val placeholder = home.state.tiles.single()
        assertEquals(connected.copy(widgetId = null), placeholder)
        assertEquals(home.state, LayoutStore(home.filesDir).load())
        assertEquals(listOf(81, 82), host.freed)
        host.setAppWidgetIdToAllocate(83)
        home.bind(placeholder, info)
        answer(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE, Activity.RESULT_OK, 83)
        assertEquals(connected.copy(widgetId = 83), home.state.tiles.single())
        assertEquals(home.state, LayoutStore(home.filesDir).load())
    }

    @Test
    fun importedWidgetGetsFreshIdAndFailedBindLeavesOtherTilesUntouched() {
        val info = providerFixture()
        val source =
            initial.copy(
                tiles =
                    listOf(
                        old,
                        Tile.card(Card.Host, page = TODAY)
                            .copy(provider = info.provider.flattenToString(), widgetId = 144),
                    )
            )
        val imported =
            decodeLayout(json.encodeToString(source).encodeToByteArray(), external = true)
        home.save(imported, fromBackup = true)
        awaitImport()
        val restored = home.state.tiles.last()
        assertNull(restored.widgetId)
        manager.addInstalledProvider(info)
        manager.setValidWidgetProviderComponentName(false)
        host.setAppWidgetIdToAllocate(101)
        home.bind(restored, info)
        assertEquals(listOf(101), host.freed)
        assertEquals(imported, home.state)
        manager.setValidWidgetProviderComponentName(true)
        manager.setAllowedToBindAppWidgets(true)
        host.setAppWidgetIdToAllocate(102)
        home.bind(restored, info)
        assertEquals(listOf(old, restored.copy(widgetId = 102)), home.state.tiles)
        assertEquals(imported, home.state.portable())
        home.save(imported, fromBackup = true)
        awaitImport()
        assertEquals(listOf(101, 102), host.freed)
    }

    @Test
    fun failedImportDoesNotReleaseTheLastGoodWidget() {
        val widget = card.copy(provider = "p/X", widgetId = 155)
        val before = Layout(initialized = true, tiles = listOf(widget))
        home.save(before)
        assertEquals(before, LayoutStore(home.filesDir).load())
        val tooLarge = Layout(initialized = true, known = setOf("x".repeat(MAX_LAYOUT + 1)))
        home.save(tooLarge, fromBackup = true)
        awaitImport()
        assertEquals(before, home.state)
        assertTrue(host.freed.isEmpty())
    }
}
