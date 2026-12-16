package pl.hibanax.luma

import android.app.*
import android.app.role.RoleManager
import android.content.*
import android.media.session.MediaSessionManager
import android.os.Looper
import android.os.SystemClock
import android.view.*
import android.widget.TextView
import java.io.File
import java.time.Duration
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "pl-rPL-w412dp-h915dp-xhdpi")
class CapsuleWindowTest {
    private val service = Robolectric.buildService(AlertService::class.java).create().get()
    private val prefs = service.getSharedPreferences("private", Context.MODE_PRIVATE)
    private val main = shadowOf(Looper.getMainLooper())
    private val windows =
        Shadow.extract<ShadowWindowManagerImpl>(service.getSystemService(WindowManager::class.java))
    private val overlays
        get() = windows.views.filterIsInstance<TextView>()

    private val role = shadowOf(service.getSystemService(RoleManager::class.java))
    private val media = shadowOf(service.getSystemService(MediaSessionManager::class.java))
    private val lock = shadowOf(service.getSystemService(KeyguardManager::class.java))

    @Suppress("DEPRECATION")
    @Before
    fun init() {
        // Robolectric reuses Kotlin objects across test cases. Model a new process.
        Live.deadline = null
        if (android.os.Build.VERSION.SDK_INT < 33) {
            // Android grants AndroidX's same-signature receiver permission at install time.
            // Robolectric 31 does not. Verify the merged manifest before modelling that grant.
            val permission = service.packageName + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
            val pkg =
                service.packageManager.getPackageInfo(
                    service.packageName,
                    android.content.pm.PackageManager.GET_PERMISSIONS,
                )
            assertTrue(permission in pkg.requestedPermissions.orEmpty())
            shadowOf(service.application).grantPermissions(permission)
        }
        shadowOf(service.getSystemService(NotificationManager::class.java))
            .setNotificationListenerAccessGranted(
                ComponentName(service, AlertService::class.java),
                true,
            )
        role.addHeldRole(RoleManager.ROLE_HOME)
        ShadowSettings.setCanDrawOverlays(true)
        prefs
            .edit()
            .putBoolean("overlay", true)
            .putStringSet("sources", setOf("demo.radio"))
            .apply()
        Live.foreground(service, false)
    }

    @After
    fun reset() {
        service.onDestroy()
        Live.clear()
        Live.pin(null)
    }

    private fun start() {
        Live.timer(System.currentTimeMillis() + 300000)
        service.onListenerConnected()
        main.idle()
        assertTrue(overlays.single().isShown)
    }

    private fun gesture(pill: TextView, distance: Float) {
        val time = SystemClock.uptimeMillis()
        fun touch(action: Int, x: Float) {
            val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action, x, 20f, 0)
            try {
                pill.dispatchTouchEvent(event)
            } finally {
                event.recycle()
            }
        }
        touch(MotionEvent.ACTION_DOWN, 10f)
        touch(MotionEvent.ACTION_MOVE, 10f + distance / 2)
        touch(MotionEvent.ACTION_UP, 10f + distance)
    }

    @Test
    fun aShortTouchDeliversExactlyOneNativeClick() {
        start()
        gesture(overlays.single(), 1f)
        main.idle()
        assertEquals(
            HomeActivity.ACTION_TIMER,
            shadowOf(service.application).nextStartedActivity.action,
        )
        assertNull(shadowOf(service.application).nextStartedActivity)
    }

    @Test
    @Config(sdk = [31, 37])
    fun swipeHidesOnlyUntilHomeAndDiscardsExpiredEvents() {
        start()
        val pill = overlays.single()
        gesture(pill, 190f)
        main.idleFor(Duration.ofSeconds(2))
        service.read()
        assertTrue(overlays.isEmpty())
        assertNull(shadowOf(service.application).nextStartedActivity)
        assertTrue(prefs.getBoolean("overlay", false))
        Live.foreground(service, true)
        Live.foreground(service, false)
        assertEquals(1, overlays.size)
        Live.timer(System.currentTimeMillis() - 1L)
        service.read()
        assertTrue(overlays.isEmpty())
    }

    @Test
    fun systemHiddenWindowStaysHiddenAcrossCallbacksAndReconnect() {
        start()
        val old = overlays.single()
        old.dispatchWindowVisibilityChanged(View.INVISIBLE)
        main.idle()
        service.onListenerDisconnected()
        service.onListenerConnected()
        service.renderOverlay()
        main.idleFor(Duration.ofSeconds(3))
        assertTrue(overlays.isEmpty())
        old.performClick()
        assertNull(shadowOf(service.application).nextStartedActivity)
        Live.foreground(service, true)
        Live.foreground(service, false)
        assertNotSame(old, overlays.single())
    }

    @Suppress("DEPRECATION")
    @Test
    fun tapRechecksTheDeviceLockAndHomeRole() {
        start()
        val pill = overlays.single()
        lock.setIsDeviceLocked(true)
        pill.performClick()
        assertTrue(overlays.isEmpty())
        assertNull(shadowOf(service.application).nextStartedActivity)
        lock.setIsDeviceLocked(false)
        service.read()
        main.idle()
        overlays.single().performClick()
        assertEquals(
            HomeActivity.ACTION_TIMER,
            shadowOf(service.application).nextStartedActivity.action,
        )
        role.removeHeldRole(RoleManager.ROLE_HOME)
        overlays.single().performClick()
        assertTrue(overlays.isEmpty())
        assertNull(shadowOf(service.application).nextStartedActivity)
        assertFalse(prefs.getBoolean("overlay", true))
    }

    @Test
    fun noBackgroundAudioOrStalePlayerAction() {
        Live.timer(0)
        val radio = mockTrack(service, "demo.radio", "Prywatny tytuł", true)
        media.addController(radio)
        val flags = PendingIntent.FLAG_IMMUTABLE
        shadowOf(radio)
            .setSessionActivity(PendingIntent.getBroadcast(service, 0, Intent("play"), flags))
        service.onListenerConnected()
        assertTrue(overlays.isEmpty())
        val intent = Intent(service, HomeActivity::class.java).setAction("openPlayer")
        shadowOf(radio).setSessionActivity(PendingIntent.getActivity(service, 1, intent, flags))
        service.read()
        main.idle()
        val pill = overlays.single()
        assertFalse("Prywatny" in pill.text)
        assertNull(shadowOf(service.application).nextStartedActivity)
        pill.performClick()
        assertEquals("openPlayer", shadowOf(service.application).nextStartedActivity.action)
        media.clearControllers()
        pill.performClick()
        assertTrue(overlays.isEmpty())
        assertNull(shadowOf(service.application).nextStartedActivity)
    }

    @Test
    fun writeForColdStart() {
        val dir = System.getenv("LUMA_TIMER_DIR")?.let(::File) ?: service.filesDir
        val layout = Layout(initialized = true).startTimer(System.currentTimeMillis(), 3600000)
        LayoutStore(dir).save(layout) { error("save") }
        assertEquals(layout, LayoutStore(dir).load())
        if (dir != service.filesDir)
            File(dir, "writer.pid").writeText(ProcessHandle.current().pid().toString())
    }

    @Test
    fun listenerCanRestoreOnlyTheCurrentRunningTimerBeforeHome() {
        val dir = System.getenv("LUMA_TIMER_DIR")?.let(::File)
        if (dir == null) writeForColdStart()
        else {
            assertNotEquals(
                File(dir, "writer.pid").readText(),
                ProcessHandle.current().pid().toString(),
            )
            File(dir, "layout.json").copyTo(File(service.filesDir, "layout.json"), overwrite = true)
            File(dir, "reader.pid").writeText(ProcessHandle.current().pid().toString())
        }
        service.onListenerConnected()
        val expected = LayoutStore(service.filesDir).load()
        main.idle()
        assertEquals(expected.timer, Live.deadline)
        assertTrue(overlays.single().text.startsWith("◷"))
        assertNull(shadowOf(service.application).nextStartedActivity)
    }

    @Test
    fun pauseWinsAgainstAnOutstandingRead() {
        val store = LayoutStore(service.filesDir)
        store.save(Layout(initialized = true).startTimer(System.currentTimeMillis(), 300000)) {
            error("save")
        }
        service.onListenerConnected()
        Live.timer(0, paused = true)
        LayoutStore(service.filesDir).load()
        main.idle()
        assertEquals(0L, Live.deadline)
        assertTrue(overlays.isEmpty())
    }

    @Test
    fun anInvalidCurrentFileCannotReactivateAnOldCountdown() {
        val active = Layout(initialized = true).startTimer(System.currentTimeMillis(), 300000)
        val store = LayoutStore(service.filesDir)
        store.save(active) { error("save") }
        store.save(active.stopTimer()) { error("save") }
        assertEquals(0L, LayoutStore(service.filesDir).load().timer)
        File(service.filesDir, "layout.json").writeText("{")
        service.onListenerConnected()
        assertEquals(active, LayoutStore(service.filesDir).load())
        main.idle()
        assertEquals(0L, Live.deadline)
        assertTrue(overlays.isEmpty())
    }

    @Test
    fun wakingBehindKeyguardKeepsContentEmptyAndOnlyRestoresLiveEvents() {
        val alert = notice(service, 5, "demo.radio")
        val radio = mockTrack(service, "demo.radio", "Album", true)
        media.addController(radio)
        shadowOf(service).addActiveNotification(alert)
        start()
        assertNotNull(Live.music)
        assertEquals(1, Live.alerts.size)
        fun send(action: String) {
            service.sendBroadcast(Intent(action))
            main.idle()
        }
        send(Intent.ACTION_SCREEN_OFF)
        assertTrue(overlays.isEmpty())
        assertNull(Live.music)
        assertTrue(Live.alerts.isEmpty())
        assertTrue(shadowOf(radio).callbacks.isEmpty())
        lock.setKeyguardLocked(true)
        send(Intent.ACTION_SCREEN_ON)
        assertTrue(overlays.isEmpty())
        assertNull(Live.music)
        assertTrue(Live.alerts.isEmpty())
        media.clearControllers()
        service.cancelNotification(alert.key)
        Live.timer(System.currentTimeMillis() - 10L)
        lock.setKeyguardLocked(false)
        send(Intent.ACTION_USER_PRESENT)
        assertNull(Live.music)
        assertTrue(Live.alerts.isEmpty())
        assertTrue(overlays.isEmpty())
        shadowOf(service).addActiveNotification(notice(service, 6, "demo.radio"))
        service.read()
        assertEquals(1, Live.alerts.size)
        assertNull(shadowOf(service.application).nextStartedActivity)
    }
}
