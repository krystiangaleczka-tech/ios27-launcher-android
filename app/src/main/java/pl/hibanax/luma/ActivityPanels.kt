package pl.hibanax.luma

import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

private fun HomeActivity.noMusic() =
    when {
        !device.listener -> "Brak dostępu"
        !Live.connected -> "Łączenie…"
        prefs.getStringSet("sources", emptySet()).isNullOrEmpty() -> "Wybierz źródła"
        else -> "Brak odtwarzania"
    }

@Composable
internal fun Cover(track: Playing?, size: Dp) {
    val modifier = Modifier.size(size).clip(RoundedCornerShape(22))
    if (track?.art != null && !track.art.isRecycled)
        Image(track.art.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
    else
        Box(
            modifier.background(
                Brush.linearGradient(
                    listOf(Color(0xfffc8c68), Color(0xffed3e70), Color(0xff9f4494))
                )
            ),
            contentAlignment = Alignment.Center,
        ) {
            ToolMark(Tool.Music, size * .63f, White)
        }
}

@Composable
fun HomeActivity.MediaTile() {
    val music = Live.music
    Column(
        Modifier.fillMaxSize().padding(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (music != null) Cover(music, 38.dp) else ToolMark(Tool.Music, 28.dp, White.copy(.65f))
        Text(
            music?.title ?: noMusic(),
            Modifier.padding(top = 5.dp),
            maxLines = 1,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            overflow = TextOverflow.Ellipsis,
        )
        if (music != null) Transport(music)
    }
}

internal fun HomeActivity.musicAction(m: Playing, action: (Playing) -> Unit) {
    // Buttons may outlive their source for a frame when Android revokes access.
    if (!Live.granted(this)) {
        Live.refresh(this)
        device.listener = false
        return
    }
    val current = Live.music?.takeIf { it.token == m.token } ?: return
    runCatching { action(current) }
        .onFailure {
            message("Sesja jest już niedostępna")
            Live.refresh(this)
        }
}

@Composable
private fun HomeActivity.Transport(m: Playing) {
    val previous = PlaybackState.ACTION_SKIP_TO_PREVIOUS
    val next = PlaybackState.ACTION_SKIP_TO_NEXT
    if (!m.canToggle && !m.supports(previous) && !m.supports(next)) return
    fun skip(action: Long, send: MediaController.TransportControls.() -> Unit) {
        musicAction(m) { if (it.supports(action)) it.controller.transportControls.send() }
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (m.supports(previous))
            IconButton({ skip(previous) { skipToPrevious() } }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Poprzedni")
            }
        if (m.canToggle)
            IconButton({ musicAction(m) { if (it.playing == m.playing) it.playPause() } }) {
                if (m.playing)
                    Row(
                        Modifier.semantics { contentDescription = "Wstrzymaj" },
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        repeat(2) {
                            Box(
                                Modifier.size(5.dp, 19.dp)
                                    .background(LocalContentColor.current, RoundedCornerShape(1.dp))
                            )
                        }
                    }
                else Icon(Icons.Rounded.PlayArrow, "Odtwórz")
            }
        if (m.supports(next))
            IconButton({ skip(next) { skipToNext() } }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Następny")
            }
    }
}

@Composable
private fun HomeActivity.TrackProgress(m: Playing) {
    // Observe the launcher's existing clock. Android timestamps use elapsedRealtime.
    val progress = remember(m, time) { m.progress(SystemClock.elapsedRealtime()) } ?: return
    var drag by remember(m.token, m.title, m.duration) { mutableStateOf<Float?>(null) }
    val fraction = drag ?: (progress.toFloat() / m.duration).coerceIn(0f, 1f)
    val color = LocalContentColor.current
    if (m.supports(PlaybackState.ACTION_SEEK_TO)) {
        Slider(
            fraction,
            { drag = it },
            Modifier.fillMaxWidth().semantics { contentDescription = "Pozycja odtwarzania" },
            onValueChangeFinished = {
                val part = drag
                drag = null
                if (part != null)
                    musicAction(m) { live ->
                        if (
                            live.supports(PlaybackState.ACTION_SEEK_TO) &&
                                live.title == m.title &&
                                live.duration == m.duration
                        )
                            live.controller.transportControls.seekTo(
                                (part.toDouble() * m.duration).toLong()
                            )
                    }
            },
            colors =
                SliderDefaults.colors(
                    thumbColor = color,
                    activeTrackColor = color,
                    inactiveTrackColor = color.copy(.22f),
                ),
        )
    } else {
        Box(
            Modifier.fillMaxWidth()
                .padding(vertical = 10.dp)
                .height(5.dp)
                .clip(CircleShape)
                .background(color.copy(.22f))
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(color))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            trackTime(if (drag == null) progress else (fraction * m.duration).toLong()),
            style = figures,
            color = color.copy(.72f),
            fontSize = 13.sp,
        )
        Text(trackTime(m.duration), style = figures, color = color.copy(.72f), fontSize = 13.sp)
    }
}

internal fun HomeActivity.sourceName(pkg: String) =
    entries.values.firstOrNull { it.personal && it.pkg == pkg }?.name ?: pkg

@Composable
fun HomeActivity.Player(compact: Boolean = false) {
    val music = Live.music
    if (music == null) {
        Option(noMusic(), "Zarządzaj dostępem i aplikacjami") { open(Screen.Sources) }
        return
    }
    Column(
        Modifier.fillMaxWidth().padding(if (compact) 0.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!compact && music.art != null)
            Image(
                music.art.asImageBitmap(),
                "Okładka",
                Modifier.fillMaxWidth(.8f).aspectRatio(1f).clip(RoundedCornerShape(25.dp)),
                contentScale = ContentScale.Crop,
            )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (compact || music.art == null) Cover(music, 58.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    music.title,
                    fontSize = if (compact) 18.sp else 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val details =
                    listOfNotNull(music.artist, sourceName(music.source)).joinToString(" • ")
                Text(
                    details,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = LocalContentColor.current.copy(.72f),
                    fontSize = 14.sp,
                )
                if (music.buffering) Text("Buforowanie…", fontSize = 12.sp)
            }
        }
        TrackProgress(music)
        Transport(music)
        if (music.open != null)
            Pill("Otwórz odtwarzacz", Modifier.fillMaxWidth()) {
                musicAction(music) { it.open?.send() }
            }
        if (Live.tracks.size > 1 || Live.selected != null) {
            var choosing by remember { mutableStateOf(false) }
            Option(
                "Wybierz odtwarzacz",
                if (Live.selected == null) "Automatycznie" else sourceName(music.source),
            ) {
                choosing = !choosing
            }
            if (choosing) {
                Option(
                    "Automatycznie",
                    "Pierwszeństwo ma trwające odtwarzanie",
                    icon = Icons.Rounded.Check.takeIf { Live.selected == null },
                ) {
                    Live.select(null)
                    choosing = false
                }
                Live.tracks.forEach { track ->
                    Option(
                        sourceName(track.source),
                        track.title,
                        icon = Icons.Rounded.Check.takeIf { Live.selected == track.token },
                    ) {
                        Live.select(track.token)
                        choosing = false
                    }
                }
            }
        }
    }
}
