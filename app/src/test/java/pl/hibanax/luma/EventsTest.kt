package pl.hibanax.luma

import android.app.*
import android.content.*
import android.media.MediaMetadata
import android.media.session.*
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

internal fun mockTrack(
    context: Context,
    pkg: String,
    title: String,
    playing: Boolean,
    actions: Long = 0L,
): MediaController {
    val session = MediaSession(context, pkg)
    val controller = MediaController(context, session.sessionToken)
    shadowOf(controller).apply {
        setPackageName(pkg)
        setPlaybackState(
            PlaybackState.Builder()
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    45000L,
                    1f,
                    1000L,
                )
                .setActions(actions)
                .build()
        )
        setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Zespół testowy")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 185000L)
                .build()
        )
    }
    return controller
}

internal fun notice(
    c: Context,
    n: Int,
    pkg: String = "demo.chat",
    group: String = "g",
    time: Long = n.toLong(),
    flags: Int = 0,
    secret: Boolean = false,
    user: UserHandle = Process.myUserHandle(),
    title: String = "Wiadomość $n",
): StatusBarNotification {
    val notification =
        Notification.Builder(c, "wiadomosci")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(title)
            .setContentText("Treść testowa $n")
            .setGroup(group)
            .setVisibility(
                if (secret) Notification.VISIBILITY_SECRET else Notification.VISIBILITY_PRIVATE
            )
            .build()
            .apply { this.flags = flags }
    @Suppress("DEPRECATION")
    return StatusBarNotification(pkg, pkg, n, null, 123, 1, 0, notification, user, time)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class EventsTest {
    private val service = Robolectric.buildService(AlertService::class.java).create().get()
    private val notes
        get() = shadowOf(service)

    private val media
        get() = shadowOf(service.getSystemService(MediaSessionManager::class.java))

    private fun grant(on: Boolean) {
        shadowOf(service.getSystemService(NotificationManager::class.java))
            .setNotificationListenerAccessGranted(
                ComponentName(service, AlertService::class.java),
                on,
            )
    }

    private fun allow(vararg packages: String, reveal: Boolean = false) {
        service
            .getSharedPreferences("private", Context.MODE_PRIVATE)
            .edit()
            .putStringSet("sources", packages.toSet())
            .putBoolean("reveal", reveal)
            .apply()
    }

    @Before
    fun init() {
        grant(true)
        allow("demo.chat", "demo.podcast", "demo.radio")
        service.onListenerConnected()
        assertTrue(Live.connected)
    }

    @After
    fun reset() {
        service.onDestroy()
        Live.clear()
        Live.pin(null)
    }

    @Test
    fun allowlistGroupingRedactionAndLatestVersion() {
        val input =
            listOf(
                notice(service, 1),
                notice(service, 2),
                notice(service, 3, group = "news"),
                notice(service, 4, flags = Notification.FLAG_GROUP_SUMMARY),
                notice(service, 5, secret = true),
                notice(service, 6, pkg = "other"),
                notice(service, 7, user = UserHandle.getUserHandleForUid(1000001)),
                notice(service, 1, time = 15, title = "Zmieniony tytuł"),
            )
        val hidden = mutableSetOf<String>()
        val allowed = setOf("demo.chat")
        val masked = visibleAlerts(input, allowed, false, hidden)
        assertEquals(3, masked.size)
        assertEquals(listOf(2, 1), masked.groupBy { it.group }.values.map { it.size })
        assertTrue(masked.all { it.title == null && it.body == null })
        val shown = visibleAlerts(input, allowed, true, hidden)
        assertEquals("Zmieniony tytuł", shown.first().title)
        assertEquals("Treść testowa 1", shown.first().body)
        assertTrue(visibleAlerts(input, emptySet(), true, hidden).isEmpty())
    }

    @Test
    fun hideLocallyAndRemoveOnlyClearableNotifications() {
        val fixed = notice(service, 1, flags = Notification.FLAG_ONGOING_EVENT)
        val local = notice(service, 2)
        val normal = notice(service, 3)
        listOf(fixed, local, normal).forEach { notes.addActiveNotification(it) }
        service.onNotificationPosted(normal)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(3, Live.alerts.size)
        assertTrue(Live.alerts.all { it.body == null })
        allow("demo.chat", reveal = true)
        service.hide(Live.alerts.first { it.key == local.key })
        assertEquals(3, service.activeNotifications.size)
        assertEquals(2, Live.alerts.size)
        assertNotNull(Live.alerts.first().body)
        service.remove(Live.alerts.first { it.key == fixed.key })
        service.remove(Live.alerts.first { it.key == normal.key })
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, service.activeNotifications.size)
        assertEquals(fixed.key, Live.alerts.single().key)
        service.cancelNotification(fixed.key)
        service.onNotificationRemoved(fixed)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(Live.alerts.isEmpty())
        service.onListenerDisconnected()
        service.onListenerConnected()
        assertEquals(local.key, Live.alerts.single().key)
    }

    @Test
    fun staleOptionsCannotHideOrRemoveAReplacementWithTheSameKey() {
        val first = notice(service, 4, time = 10)
        notes.addActiveNotification(first)
        service.read()
        val stale = Live.alerts.single()
        // The shadow appends duplicate keys instead of replacing the existing entry.
        service.cancelNotification(first.key)
        notes.addActiveNotification(notice(service, 4, time = 20))
        service.hide(stale)
        service.remove(stale)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(20L, Live.alerts.single().time)
        assertEquals(20L, service.activeNotifications.single().postTime)
    }

    @Test
    fun lockAndRevocationClearContentAndCallbacks() {
        val controller = mockTrack(service, "demo.podcast", "Poranek", true)
        media.addController(controller)
        notes.addActiveNotification(notice(service, 1))
        service.read()
        assertNotNull(Live.music)
        assertEquals(1, Live.alerts.size)
        val lock = shadowOf(service.getSystemService(KeyguardManager::class.java))
        lock.setKeyguardLocked(true)
        service.read()
        assertTrue(Live.alerts.isEmpty())
        assertNull(Live.music)
        assertTrue(shadowOf(controller).callbacks.isEmpty())
        lock.setKeyguardLocked(false)
        service.read()
        assertEquals(1, Live.alerts.size)
        grant(false)
        Live.refresh(service)
        assertFalse(Live.connected)
        assertNull(Live.service)
        assertTrue(Live.alerts.isEmpty())
        assertTrue(shadowOf(controller).callbacks.isEmpty())
        assertNull(Live.music)
    }

    @Test
    fun twoSessionsFollowPlaybackAndFallbackWithoutStaleButtons() {
        val radio = mockTrack(service, "demo.radio", "Radio", false)
        val pod = mockTrack(service, "demo.podcast", "Podcast", true, PlaybackState.ACTION_PAUSE)
        media.addController(radio)
        media.addController(pod)
        media.addController(mockTrack(service, "other", "Ukryte", true))
        service.read()
        assertEquals(2, Live.tracks.size)
        assertEquals("Podcast", Live.music?.title)
        assertNull(Live.music?.art)
        assertTrue(Live.music!!.canToggle)
        assertEquals(46000L, Live.music?.progress(2000L))
        assertEquals(185000L, Live.music?.progress(300000L))
        Live.select(radio.sessionToken)
        assertEquals("Radio", Live.music?.title)
        assertFalse(Live.music!!.canToggle)
        assertEquals(45000L, Live.music?.progress(2000L))
        Live.pin(ActivityKey.Media(radio.sessionToken))
        shadowOf(radio).executeOnSessionDestroyed()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Podcast", Live.music?.title)
        assertNull(Live.pinned)
        assertNull(Live.selected)
        assertTrue(shadowOf(radio).callbacks.isEmpty())
        assertEquals(1, shadowOf(pod).callbacks.size)
        allow("demo.radio")
        service.read()
        assertNull(Live.music)
        assertTrue(shadowOf(pod).callbacks.isEmpty())
    }

    @Test
    @Suppress("DEPRECATION")
    fun overlayRequiresExplicitChoiceAndStopsOnLockLandscapeAndLostGrant() {
        val prefs = service.getSharedPreferences("private", Context.MODE_PRIVATE)
        val windows =
            org.robolectric.shadow.api.Shadow.extract<
                org.robolectric.shadows.ShadowWindowManagerImpl
            >(
                service.getSystemService(android.view.WindowManager::class.java)
            )
        fun overlays() = windows.views.filterIsInstance<android.widget.TextView>()
        val role = shadowOf(service.getSystemService(android.app.role.RoleManager::class.java))
        role.addHeldRole(android.app.role.RoleManager.ROLE_HOME)
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        val lock = shadowOf(service.getSystemService(KeyguardManager::class.java))
        Live.foreground(service, false)
        Live.timer(System.currentTimeMillis() + 300000)
        assertTrue(overlays().isEmpty())
        prefs.edit().putBoolean("overlay", true).apply()
        service.renderOverlay()
        assertTrue(overlays().single().text.toString().startsWith("◷"))
        Live.foreground(service, true)
        assertTrue(overlays().isEmpty())
        Live.foreground(service, false)
        assertEquals(1, overlays().size)
        lock.setKeyguardLocked(true)
        service.read()
        assertTrue(overlays().isEmpty())
        lock.setKeyguardLocked(false)
        service.read()
        assertEquals(1, overlays().size)
        val cfg = service.resources.configuration
        cfg.orientation = android.content.res.Configuration.ORIENTATION_LANDSCAPE
        service.onConfigurationChanged(cfg)
        assertTrue(overlays().isEmpty())
        cfg.orientation = android.content.res.Configuration.ORIENTATION_PORTRAIT
        service.onConfigurationChanged(cfg)
        assertEquals(1, overlays().size)
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false)
        service.renderOverlay()
        assertTrue(overlays().isEmpty())
        assertFalse(prefs.getBoolean("overlay", true))
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        service.renderOverlay()
        assertTrue(overlays().isEmpty())
        prefs.edit().putBoolean("overlay", true).apply()
        service.renderOverlay()
        assertTrue(overlays().single().performLongClick())
        assertFalse(prefs.getBoolean("overlay", true))
        assertTrue(overlays().isEmpty())
    }

    @Test
    fun secondarySessionCanStartWithoutChangesToTheSourceList() {
        val one = mockTrack(service, "demo.podcast", "Pierwsza", false)
        val two = mockTrack(service, "demo.radio", "Druga", false)
        media.addController(one)
        media.addController(two)
        service.read()
        val other = if (Live.music?.token == one.sessionToken) two else one
        assertEquals(1, shadowOf(other).callbacks.size)
        val state =
            PlaybackState.Builder()
                .setState(PlaybackState.STATE_PLAYING, -1L, 1f)
                .setActions(PlaybackState.ACTION_SEEK_TO)
                .build()
        shadowOf(other).setPlaybackState(state)
        shadowOf(other).executeOnPlaybackStateChanged(state)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(other.sessionToken, Live.music?.token)
        assertNull(Live.music?.progress(1000L))
        assertFalse(Live.music!!.canToggle)
        media.clearControllers()
        service.read()
        assertTrue(shadowOf(one).callbacks.isEmpty())
        assertTrue(shadowOf(two).callbacks.isEmpty())
        assertNull(Live.music)
    }

    @Test
    fun expiredActionCannotClearAnUpdatedNotification() {
        val original = notice(service, 4)
        notes.addActiveNotification(original)
        service.read()
        val old = Live.alerts.single()
        service.cancelNotification(old.key)
        val replacement = notice(service, 4, time = 600)
        notes.addActiveNotification(replacement)
        service.remove(old)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(600L, Live.alerts.single().time)
        assertEquals(1, service.activeNotifications.size)
    }
}
