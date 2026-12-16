package pl.hibanax.luma

import android.app.Notification
import android.app.PendingIntent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Process
import android.service.notification.StatusBarNotification

// Only keep the fields used by the current UI. Never persist notifications or media sessions.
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

internal fun visibleAlerts(
    active: List<StatusBarNotification>,
    sources: Set<String>,
    reveal: Boolean,
    hidden: MutableSet<String>,
): List<Alert> {
    val latest =
        active
            .filter {
                it.user == Process.myUserHandle() && it.packageName in sources
            }
            .sortedByDescending { it.postTime }
            .distinctBy { it.key }
    hidden.retainAll(latest.map { it.key }.toSet())
    return latest.mapNotNull { sbn ->
        val n = sbn.notification
        if (
            sbn.key in hidden ||
                n.flags and Notification.FLAG_GROUP_SUMMARY != 0 ||
                n.visibility == Notification.VISIBILITY_SECRET
        )
            return@mapNotNull null
        fun text(key: String) =
            if (reveal)
                runCatching {
                    n.extras
                        ?.getCharSequence(key)
                        ?.take(160)
                        ?.toString()
                        ?.takeIf(String::isNotBlank)
                }
                    .getOrNull()
            else null
        val thread = n.shortcutId?.takeIf { it.isNotBlank() } ?: n.group ?: n.channelId
        Alert(
            sbn.key,
            sbn.packageName,
            "${sbn.packageName}/$thread",
            sbn.postTime,
            n.category,
            text(Notification.EXTRA_TITLE),
            text(Notification.EXTRA_TEXT) ?: text(Notification.EXTRA_BIG_TEXT),
            n.contentIntent,
            sbn.isClearable && !sbn.isOngoing,
        )
    }
}

data class Playing(
    val controller: MediaController,
    val title: String,
    val artist: String?,
    val art: Bitmap?,
    val playing: Boolean,
    val actions: Long,
    val duration: Long,
    val position: Long,
    val speed: Float,
    val updated: Long,
    val buffering: Boolean,
    val open: PendingIntent?,
) {
    val token
        get() = controller.sessionToken

    val source
        get() = controller.packageName

    fun supports(action: Long) = actions and action != 0L

    val canToggle
        get() =
            supports(PlaybackState.ACTION_PLAY_PAUSE) ||
                supports(if (playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY)

    fun playPause() {
        if (!canToggle) return
        val buttons = controller.transportControls
        if (playing) buttons.pause() else buttons.play()
    }

    fun progress(elapsed: Long): Long? {
        if (duration <= 0 || position < 0) return null
        val delta =
            if (playing && speed.isFinite() && updated in 1..elapsed)
                ((elapsed - updated) * speed.toDouble()).toLong()
            else 0L
        return (position.coerceAtMost(duration) + delta).coerceIn(0, duration)
    }
}

internal fun MediaController.track(): Playing? = runCatching {
    val playback = playbackState ?: return null
    if (
        playback.state !in
            listOf(
                PlaybackState.STATE_PLAYING,
                PlaybackState.STATE_PAUSED,
                PlaybackState.STATE_BUFFERING,
            )
    )
        return null
    val meta = metadata
    val desc = meta?.description
    Playing(
        this,
        desc?.title?.toString()?.take(120)?.takeIf(String::isNotBlank) ?: "Multimedia",
        desc?.subtitle?.toString()?.take(100)?.takeIf(String::isNotBlank),
        desc?.iconBitmap?.takeUnless { it.isRecycled },
        playback.state == PlaybackState.STATE_PLAYING,
        playback.actions,
        meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
        playback.position,
        playback.playbackSpeed,
        playback.lastPositionUpdateTime,
        playback.state == PlaybackState.STATE_BUFFERING,
        sessionActivity,
    )
}
    .getOrNull()

// Selecting the source is independent of pinning its place in the capsule.
internal fun List<Playing>.pick(selected: MediaSession.Token?) =
    firstOrNull { it.token == selected }
        ?: firstOrNull { it.playing }
        ?: firstOrNull { it.buffering }
        ?: firstOrNull()

sealed interface ActivityKey {
    data object Timer : ActivityKey

    data class Media(val token: MediaSession.Token) : ActivityKey

    data class Link(val key: String) : ActivityKey

    data object Charging : ActivityKey
}

internal fun Alert.isLink() =
    tap != null &&
        (category == Notification.CATEGORY_CALL || category == Notification.CATEGORY_NAVIGATION)

internal fun orderedActivities(
    timer: Boolean,
    music: Playing?,
    alerts: List<Alert>,
    charging: Boolean,
    pinned: ActivityKey?,
): List<ActivityKey> {
    val list = buildList {
        if (timer) add(ActivityKey.Timer)
        if (music != null) add(ActivityKey.Media(music.token))
        alerts.filter { it.isLink() }.forEach { add(ActivityKey.Link(it.key)) }
        if (charging) add(ActivityKey.Charging)
    }
    return if (pinned != null && pinned in list) listOf(pinned) + (list - pinned) else list
}

fun countdown(end: Long, now: Long): String {
    val s = ((end - now).coerceAtLeast(0) + 999) / 1000
    return "%02d:%02d".format(polish, s / 60, s % 60)
}

fun trackTime(millis: Long): String {
    val seconds = millis.coerceAtLeast(0) / 1000
    return "%d:%02d".format(polish, seconds / 60, seconds % 60)
}
