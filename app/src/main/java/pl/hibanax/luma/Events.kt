package pl.hibanax.luma

import android.app.*
import android.app.role.RoleManager
import android.content.*
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.*
import android.os.*
import android.provider.Settings
import android.service.notification.*
import android.view.*
import android.widget.TextView
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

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
    var end = 0L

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
        end = until
        service?.renderOverlay()
    }

    fun foreground(c: Context, visible: Boolean) {
        onTop = visible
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
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private val prefs by lazy { getSharedPreferences("private", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val observed =
        mutableMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
    private val ended = mutableSetOf<MediaSession.Token>()
    private var screenOff = false
    private var floating: TextView? = null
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

    fun read() {
        if (Live.service !== this) return
        if (!Live.granted(this)) return disconnect()
        if (
            screenOff ||
                getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
                !getSystemService(PowerManager::class.java).isInteractive
        ) {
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

    private val pulse =
        object : Runnable {
            override fun run() {
                renderOverlay()
            }
        }

    fun hideOverlay() {
        handler.removeCallbacks(pulse)
        floating?.let { runCatching { windows.removeViewImmediate(it) } }
        floating = null
    }

    fun renderOverlay() {
        handler.removeCallbacks(pulse)
        val now = System.currentTimeMillis()
        val playing = Live.music?.takeIf { it.playing && it.open != null }
        val timer = Live.end > now && (playing == null || Live.pinned !is ActivityKey.Media)
        if (Live.service !== this || !Live.connected || !prefs.getBoolean("overlay", false))
            return hideOverlay()
        val allowed = runCatching {
            Settings.canDrawOverlays(this) &&
                Live.granted(this) &&
                getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        }
            .getOrDefault(false)
        if (!allowed) {
            // A newly granted system permission must not silently opt back in.
            prefs.edit { putBoolean("overlay", false) }
            return hideOverlay()
        }
        if (
            screenOff ||
                Live.onTop ||
                (!timer && playing == null) ||
                getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
                !getSystemService(PowerManager::class.java).isInteractive ||
                resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT
        )
            return hideOverlay()
        val density = resources.displayMetrics.density
        runCatching {
            val view =
                floating
                    ?: TextView(this)
                        .apply {
                            setTextColor(android.graphics.Color.WHITE)
                            gravity = Gravity.CENTER
                            textSize = 14f
                            background =
                                GradientDrawable().apply {
                                    setColor(0xFA050507.toInt())
                                    cornerRadius = 32 * density
                                }
                            setOnLongClickListener {
                                prefs.edit { putBoolean("overlay", false) }
                                hideOverlay()
                                true
                            }
                        }
                        .also {
                            windows.addView(
                                it,
                                WindowManager.LayoutParams(
                                        (146 * density).roundToInt(),
                                        (48 * density).roundToInt(),
                                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                                            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                                        PixelFormat.TRANSLUCENT,
                                    )
                                    .apply {
                                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                                        y = (6 * density).roundToInt()
                                    },
                            )
                            floating = it
                        }
            view.text = if (timer) "◷   " + countdown(Live.end, now) else "♫   Muzyka"
            view.contentDescription = "${view.text}. Przytrzymaj, aby wyłączyć nakładkę"
            view.setOnClickListener {
                if (timer)
                    runCatching {
                        startActivity(
                            Intent(this, HomeActivity::class.java)
                                .setAction(HomeActivity.ACTION_TIMER)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                else
                    runCatching {
                        if (Live.music?.token == playing?.token && Live.granted(this))
                            playing?.open?.send()
                    }
                        .onFailure { resync() }
            }
            handler.postDelayed(pulse, 1000)
        }
            .onFailure { hideOverlay() }
    }
}
