package pl.hibanax.luma

import android.app.*
import android.app.role.RoleManager
import android.content.*
import android.content.res.Configuration
import android.graphics.Bitmap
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
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

data class Alert(
    val key: String,
    val src: String,
    val group: String,
    val time: Long,
    val category: String?,
    val title: String?,
    val body: String?,
    val tap: PendingIntent?,
    val removable: Boolean,
)

data class Playing(
    val controller: MediaController,
    val title: String,
    val artist: String?,
    val art: Bitmap?,
    val playing: Boolean,
    val actions: Long,
) {
    fun supports(action: Long) = actions and action != 0L

    fun playPause() {
        val buttons = controller.transportControls
        if (playing) buttons.pause() else buttons.play()
    }
}

fun countdown(end: Long, now: Long): String {
    val s = ((end - now + 999) / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

object Live {
    var alerts by mutableStateOf<List<Alert>>(emptyList())
    var music by mutableStateOf<Playing?>(null)
    var connected by mutableStateOf(false)
    private var ref = WeakReference<AlertService>(null)
    var service: AlertService?
        get() = ref.get()
        set(value) {
            ref = WeakReference(value)
        }

    var onTop = false
    var end = 0L

    fun granted(c: Context) =
        c.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(c, AlertService::class.java))

    fun clear() {
        alerts = emptyList()
        music = null
        connected = false
    }

    fun timer(until: Long) {
        end = until
        service?.renderOverlay()
    }

    fun foreground(c: Context, visible: Boolean) {
        onTop = visible
        refresh(c)
    }

    fun refresh(c: Context) {
        if (!granted(c)) {
            clear()
            service?.hideOverlay()
        } else service?.read()
    }
}

// Do not retain StatusBarNotification, extras, action histories or session art on disk.
class AlertService : NotificationListenerService() {
    private val manager by lazy { getSystemService(MediaSessionManager::class.java) }
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private val prefs by lazy { getSharedPreferences("private", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private var current: MediaController? = null
    private var floating: TextView? = null
    private val hidden = mutableSetOf<String>()
    private val callback =
        object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = resync()

            override fun onPlaybackStateChanged(state: PlaybackState?) = resync()

            override fun onSessionDestroyed() = resync()
        }
    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { resync() }
    private val power =
        object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.action == Intent.ACTION_SCREEN_OFF) hideOverlay() else read()
            }
        }
    private val refreshTask = Runnable { read() }

    private fun resync() {
        handler.removeCallbacks(refreshTask)
        handler.post(refreshTask)
    }

    override fun onListenerConnected() {
        if (Live.service === this) return read()
        Live.service = this
        Live.connected = true
        ContextCompat.registerReceiver(
            this,
            power,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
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

    override fun onNotificationRemoved(sbn: StatusBarNotification) = resync()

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

    private fun disconnect() {
        if (Live.service !== this) return
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(power) }
        runCatching { manager.removeOnActiveSessionsChangedListener(sessions) }
        current?.unregisterCallback(callback)
        current = null
        hidden.clear()
        Live.service = null
        Live.clear()
        hideOverlay()
    }

    fun hide(key: String) {
        hidden.add(key)
        read()
    }

    fun remove(key: String) {
        if (Live.alerts.any { it.key == key && it.removable })
            runCatching { cancelNotification(key) }
        resync()
    }

    fun read() {
        if (Live.service !== this) return
        if (!Live.granted(this)) return disconnect()
        val sources = prefs.getStringSet("sources", emptySet()).orEmpty()
        val reveal = prefs.getBoolean("reveal", false)
        val active = runCatching {
            activeNotifications
        }
            .getOrNull()
            .orEmpty()
            .filter {
                it.user == android.os.Process.myUserHandle() &&
                    it.packageName in sources &&
                    it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
                    it.notification.visibility != Notification.VISIBILITY_SECRET
            }
        hidden.retainAll(active.map { it.key }.toSet())
        Live.alerts =
            active
                .filterNot { it.key in hidden }
                .map { sbn ->
                    val n = sbn.notification
                    fun text(key: String) =
                        if (reveal)
                            runCatching { n.extras?.getCharSequence(key)?.take(160)?.toString() }
                                .getOrNull()
                        else null
                    Alert(
                        sbn.key,
                        sbn.packageName,
                        sbn.packageName + "/" + (n.shortcutId ?: n.group ?: n.channelId),
                        sbn.postTime,
                        n.category,
                        text(Notification.EXTRA_TITLE),
                        text(Notification.EXTRA_TEXT),
                        n.contentIntent,
                        sbn.isClearable && !sbn.isOngoing,
                    )
                }
                .sortedByDescending { it.time }
        val candidates = runCatching {
            manager.getActiveSessions(ComponentName(this, javaClass))
        }
            .getOrNull()
            .orEmpty()
            .filter {
                it.packageName in sources &&
                    it.playbackState?.state in
                        listOf(
                            PlaybackState.STATE_PLAYING,
                            PlaybackState.STATE_PAUSED,
                            PlaybackState.STATE_BUFFERING,
                        )
            }
        val next =
            candidates.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: candidates.firstOrNull()
        if (next?.sessionToken != current?.sessionToken) {
            current?.unregisterCallback(callback)
            current = next
            current?.registerCallback(callback, handler)
        }
        Live.music = current?.let { session ->
            val metadata = session.metadata
            val playback = session.playbackState
            Playing(
                session,
                metadata?.description?.title?.toString()?.take(120) ?: "Multimedia",
                metadata?.description?.subtitle?.toString()?.take(100),
                metadata?.description?.iconBitmap,
                playback?.state == PlaybackState.STATE_PLAYING,
                playback?.actions ?: 0L,
            )
        }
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
        val timer = Live.end > now
        val playing = Live.music?.takeIf { it.playing }
        if (
            Live.onTop ||
                !prefs.getBoolean("overlay", false) ||
                (!timer && playing == null) ||
                !Settings.canDrawOverlays(this) ||
                !Live.granted(this) ||
                !getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME) ||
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
                                prefs.edit().putBoolean("overlay", false).apply()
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
                else runCatching { playing?.controller?.sessionActivity?.send() }
            }
            handler.postDelayed(pulse, 1000)
        }
            .onFailure { hideOverlay() }
    }
}
