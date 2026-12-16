package pl.hibanax.luma

import android.app.*
import android.app.role.RoleManager
import android.content.*
import android.content.res.Configuration
import android.media.MediaMetadata
import android.media.session.*
import android.os.*
import android.provider.Settings
import android.service.notification.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.lang.ref.WeakReference

object Live {
    var alerts by mutableStateOf<List<Alert>>(emptyList())
    var tracks by mutableStateOf<List<Playing>>(emptyList())
        private set

    var selected by mutableStateOf<MediaSession.Token?>(null)
        private set

    var pinned by mutableStateOf<ActivityKey?>(null)
        private set

    val music
        get() = tracks.pick((pinned as? ActivityKey.Media)?.token ?: selected)

    fun select(token: MediaSession.Token?) {
        selected = token?.takeIf { key -> tracks.any { it.token == key } }
        if (pinned is ActivityKey.Media)
            pinned = tracks.pick(selected)?.let { ActivityKey.Media(it.token) }
        service?.renderOverlay()
    }

    fun pin(key: ActivityKey?) {
        pinned = key
        service?.renderOverlay()
    }

    fun publish(items: List<Alert>, sessions: List<Playing>) {
        alerts = items
        tracks = sessions
        if (sessions.none { it.token == selected }) selected = null
        when (val choice = pinned) {
            is ActivityKey.Link ->
                if (items.none { it.key == choice.key && it.isLink() }) pinned = null
            is ActivityKey.Media -> if (music?.token != choice.token) pinned = null
            else -> Unit
        }
    }

    var connected by mutableStateOf(false)
    private var ref = WeakReference<AlertService>(null)
    var service: AlertService?
        get() = ref.get()
        set(value) {
            ref = WeakReference(value)
        }

    var onTop = false
    // null means no component in this process has read the saved timer yet.
    internal var deadline: Long? = null

    fun granted(c: Context) = runCatching {
        c.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(c, AlertService::class.java))
    }
        .getOrDefault(false)

    fun clear() {
        publish(emptyList(), emptyList())
        connected = false
    }

    fun timer(until: Long, paused: Boolean = false) {
        if (until == 0L && !paused && pinned == ActivityKey.Timer) pinned = null
        deadline = until
        service?.renderOverlay()
    }

    fun foreground(c: Context, visible: Boolean) {
        onTop = visible
        if (visible) {
            val prefs = c.getSharedPreferences("private", Context.MODE_PRIVATE)
            if (prefs.getBoolean("overlayPaused", false)) prefs.edit { remove("overlayPaused") }
        }
        refresh(c)
    }

    fun refresh(c: Context) {
        if (!granted(c)) {
            service?.disconnect() ?: clear()
        } else service?.read()
    }
}

// Do not retain StatusBarNotification, extras, action histories or session art on disk.
class AlertService : NotificationListenerService() {
    private val manager by lazy { getSystemService(MediaSessionManager::class.java) }
    private val prefs by lazy { getSharedPreferences("private", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val observed =
        mutableMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
    private val ended = mutableSetOf<MediaSession.Token>()
    private var screenOff = false
    private var floating: CapsuleWindow? = null
    private var checkingTimer = false
    private val hidden = mutableSetOf<String>()

    private fun callback(token: MediaSession.Token) =
        object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = resync()

            override fun onPlaybackStateChanged(state: PlaybackState?) = resync()

            override fun onSessionDestroyed() {
                if (observed[token]?.second !== this) return
                ended += token
                resync()
            }
        }

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { resync() }
    private val power =
        object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                screenOff = i.action == Intent.ACTION_SCREEN_OFF
                read()
            }
        }
    private val refreshTask = Runnable { read() }

    private fun resync() {
        handler.removeCallbacks(refreshTask)
        handler.post(refreshTask)
    }

    override fun onListenerConnected() {
        if (Live.service === this) return read()
        Live.service?.disconnect()
        Live.service = this
        screenOff = false
        Live.connected = true
        ContextCompat.registerReceiver(
            this,
            power,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        runCatching {
            manager.addOnActiveSessionsChangedListener(
                sessions,
                ComponentName(this, javaClass),
                handler,
            )
        }
        read()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = resync()

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        hidden.remove(sbn.key)
        resync()
    }

    override fun onListenerDisconnected() = disconnect()

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hideOverlay()
        renderOverlay()
    }

    internal fun disconnect() {
        if (Live.service !== this) return
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(power) }
        runCatching { manager.removeOnActiveSessionsChangedListener(sessions) }
        watch(emptyList())
        ended.clear()
        hidden.clear()
        if (!Live.granted(this)) prefs.edit { putBoolean("overlay", false) }
        Live.service = null
        Live.clear()
        hideOverlay()
    }

    fun hide(alert: Alert) {
        read()
        if (
            Live.service !== this ||
                Live.alerts.none { it.key == alert.key && it.time == alert.time }
        )
            return
        hidden.add(alert.key)
        read()
    }

    fun remove(alert: Alert) {
        read()
        if (
            Live.service === this &&
                Live.alerts.any { it.key == alert.key && it.time == alert.time && it.removable }
        )
            runCatching { cancelNotification(alert.key) }
        resync()
    }

    // Observe every approved session. A second paused player may start without the list changing.
    private fun watch(controllers: List<MediaController>): List<Playing> {
        val active = controllers.associateBy { it.sessionToken }
        ended.retainAll(active.keys)
        for (token in observed.keys.toList()) {
            if (token in active && token !in ended) continue
            val (old, cb) = observed.remove(token) ?: continue
            runCatching { old.unregisterCallback(cb) }
        }
        return active.mapNotNull { (token, controller) ->
            if (token in ended) return@mapNotNull null
            if (token !in observed) {
                val cb = callback(token)
                runCatching { controller.registerCallback(cb, handler) }
                    .onSuccess { observed[token] = controller to cb }
            }
            controller.track()
        }
    }

    private fun locked(): Boolean {
        val keyguard = getSystemService(KeyguardManager::class.java)
        return screenOff ||
            keyguard.isKeyguardLocked ||
            keyguard.isDeviceLocked ||
            !getSystemService(PowerManager::class.java).isInteractive
    }

    fun read() {
        if (Live.service !== this) return
        if (!Live.granted(this)) return disconnect()
        if (locked()) {
            watch(emptyList())
            Live.publish(emptyList(), emptyList())
            return hideOverlay()
        }
        val sources = prefs.getStringSet("sources", emptySet()).orEmpty()
        val reveal = prefs.getBoolean("reveal", false)
        val active =
            if (sources.isEmpty()) emptyList()
            else runCatching { activeNotifications?.toList() }.getOrNull().orEmpty()
        val controllers =
            if (sources.isEmpty()) emptyList()
            else
                runCatching {
                    manager.getActiveSessions(ComponentName(this, javaClass)).filter {
                        it.packageName in sources
                    }
                }
                    .getOrNull()
                    .orEmpty()
        Live.publish(visibleAlerts(active, sources, reveal, hidden), watch(controllers))
        Live.connected = true
        renderOverlay()
    }

    private val pulse = Runnable {
        if (locked() || !Live.granted(this)) read() else renderOverlay()
    }

    fun hideOverlay() {
        handler.removeCallbacks(pulse)
        val window = floating
        floating = null
        window?.close()
    }

    private fun suspendOverlay() {
        prefs.edit { putBoolean("overlayPaused", true) }
        hideOverlay()
    }

    private fun disableOverlay() {
        prefs.edit { putBoolean("overlay", false) }
        hideOverlay()
    }

    // The listener can be the first Android component recreated after process death.
    // Do not let an older async read override a pause, Home launch or a newly started timer.
    private fun restoreTimer() {
        if (Live.deadline != null || checkingTimer) return
        checkingTimer = true
        LayoutStore(filesDir).snapshot(backup = false) { layout ->
            checkingTimer = false
            if (Live.service === this && Live.deadline == null) {
                val now = System.currentTimeMillis()
                Live.timer(layout?.timer?.takeIf { it > now && it - now <= MAX_TIMER } ?: 0L)
            }
        }
    }

    private fun openFromOverlay(item: OverlayItem) {
        val window = floating ?: return
        // Refresh both permissions and sessions at the time of the user action.
        read()
        if (floating !== window || item != overlayItem(System.currentTimeMillis())) return
        runCatching {
            when (item) {
                is OverlayItem.Countdown ->
                    startActivity(
                        Intent(this, HomeActivity::class.java)
                            .setAction(HomeActivity.ACTION_TIMER)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                is OverlayItem.Player -> item.action.send()
            }
        }
            .onFailure { suspendOverlay() }
    }

    fun renderOverlay() {
        handler.removeCallbacks(pulse)
        if (Live.service !== this || !Live.connected || !prefs.getBoolean("overlay", false))
            return hideOverlay()
        val allowed = runCatching {
            Settings.canDrawOverlays(this) &&
                Live.granted(this) &&
                getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        }
            .getOrDefault(false)
        if (!allowed) return disableOverlay()
        if (
            Live.onTop ||
                locked() ||
                prefs.getBoolean("overlayPaused", false) ||
                resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT
        )
            return hideOverlay()

        restoreTimer()
        val now = System.currentTimeMillis()
        val item = overlayItem(now) ?: return hideOverlay()
        runCatching {
            val window =
                floating
                    ?: CapsuleWindow(
                            this,
                            ::suspendOverlay,
                            ::disableOverlay,
                            ::openFromOverlay,
                        )
                        .also {
                            floating = it
                            it.attach()
                        }
            window.update(item, now)
            handler.postDelayed(pulse, 1000)
        }
            .onFailure { suspendOverlay() }
    }
}
