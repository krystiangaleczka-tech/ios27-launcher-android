package pl.hibanax.luma

import android.content.Intent
import android.media.session.PlaybackState
import android.provider.AlarmClock
import android.provider.Settings
import androidx.compose.animation.core.*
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
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch

private fun HomeActivity.noMusic() =
    when {
        !device.listener -> "Brak dostępu"
        !Live.connected -> "Łączenie…"
        prefs.getStringSet("sources", emptySet()).isNullOrEmpty() -> "Wybierz źródła"
        else -> "Brak odtwarzania"
    }

@Composable
fun HomeActivity.MediaTile() {
    val music = Live.music
    Column(
        Modifier.fillMaxSize().padding(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (music?.art != null)
            Image(
                music.art.asImageBitmap(),
                null,
                Modifier.size(42.dp).clip(RoundedCornerShape(9.dp)),
            )
        else ToolMark(Tool.Music, 28.dp, White.copy(.65f))
        Text(
            music?.title ?: noMusic(),
            Modifier.padding(top = 6.dp),
            maxLines = 1,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            overflow = TextOverflow.Ellipsis,
        )
        if (music != null) Transport(music)
    }
}

@Composable
private fun Transport(m: Playing) {
    val controls = m.controller.transportControls
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        fun attempt(action: () -> Unit) {
            runCatching { action() }.onFailure { Live.service?.read() }
        }
        if (m.supports(PlaybackState.ACTION_SKIP_TO_PREVIOUS))
            IconButton({ attempt { controls.skipToPrevious() } }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Poprzedni")
            }
        if (
            m.supports(PlaybackState.ACTION_PLAY_PAUSE) ||
                m.supports(if (m.playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY)
        )
            IconButton({ attempt { m.playPause() } }) {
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
        if (m.supports(PlaybackState.ACTION_SKIP_TO_NEXT))
            IconButton({ attempt { controls.skipToNext() } }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Następny")
            }
    }
}

@Composable
fun HomeActivity.Player() {
    val music = Live.music
    if (music == null) {
        Option(noMusic(), "Zarządzaj dostępem i aplikacjami") { open(Screen.Sources) }
    } else {
        Column(
            Modifier.fillMaxWidth().padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            music.art?.let {
                Image(
                    it.asImageBitmap(),
                    "Okładka",
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(25.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            Text(
                music.title,
                Modifier.padding(top = 14.dp),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
            )
            music.artist?.let { Note(it) }
            Transport(music)
            val action = music.controller.sessionActivity
            if (action != null)
                Pill("Otwórz odtwarzacz") {
                    runCatching { action.send() }.onFailure { message("Sesja wygasła") }
                }
        }
    }
}

@Composable
fun HomeActivity.Capsule() {
    val timer = state.timer > time
    val music = Live.music
    val charging = device.charging && device.chargingUntil > time
    val event =
        Live.alerts.firstOrNull { it.tap != null && it.category in listOf("call", "navigation") }
    val active = timer || music != null || charging || event != null
    val size = LocalDisplay.current.width / LocalDensity.current.density
    val width by
        animateDpAsState(
            (size * if (active) .49f else .317f).dp,
            animationSpec =
                if (look.still) snap() else spring(stiffness = 650f, dampingRatio = .86f),
            label = "Kapsuła",
        )
    Row(
        Modifier.height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier.widthIn(max = width)
                .weight(1f, fill = false)
                .width(width)
                .height(48.dp)
                .combinedClickable(
                    onClick = {
                        when {
                            timer -> open(Screen.Timer)
                            music?.controller?.sessionActivity != null ->
                                runCatching { music.controller.sessionActivity?.send() }
                                    .onFailure { open(Screen.Island) }
                            event != null -> runCatching { event.tap?.send() }
                            active -> open(Screen.Island)
                            else -> open(Screen.Settings)
                        }
                    },
                    onLongClick = { open(Screen.Island) },
                )
                .semantics { contentDescription = if (active) "Aktywności" else "Ustawienia Luma" },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .height(35.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                when {
                    timer -> {
                        ToolMark(Tool.Timer, 21.dp, Color(0xffffb145))
                        Text(
                            countdown(state.timer, time),
                            color = Color(0xffffb145),
                            style = figures,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    music != null -> {
                        ToolMark(Tool.Music, 19.dp, Sky)
                        Text(
                            music.title,
                            Modifier.padding(start = 10.dp),
                            maxLines = 1,
                            fontSize = 13.sp,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    event != null ->
                        Text(
                            if (event.category == "call") "Połączenie" else "Nawigacja",
                            fontSize = 14.sp,
                        )
                    charging ->
                        Text(
                            "Ładowanie  ${device.battery}%",
                            fontSize = 14.sp,
                            color = Color(0xff77e49e),
                        )
                }
            }
        }
        if (timer && music != null && size > 365f)
            Box(
                Modifier.size(39.dp).clip(CircleShape).background(Color.Black).clickable {
                    open(Screen.ToolDetails, Tool.Music.name)
                },
                contentAlignment = Alignment.Center,
            ) {
                ToolMark(Tool.Music, 18.dp, Sky)
            }
    }
}

@Composable
fun HomeActivity.Activities(p: Layer) {
    var minutes by remember { mutableStateOf("5") }
    val timer = state.timer > time
    val music = Live.music
    Sheet(
        if (p.screen == Screen.Island) "Aktywności" else "Minutnik",
        top = p.screen == Screen.Island,
    ) {
        if (timer) {
            Text(
                countdown(state.timer, time),
                style = figures,
                fontSize = 46.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Pill("Zatrzymaj minutnik", Modifier.fillMaxWidth()) {
                save(state.copy(timer = 0))
                back()
            }
        } else {
            Note(
                "Minutnik Luma odlicza na pulpicie. Do alarmu przy zablokowanym telefonie użyj aplikacji Zegar."
            )
            Input(minutes, "Minuty", search = false) { minutes = it.filter(Char::isDigit).take(3) }
            Pill("Uruchom odliczanie", Modifier.fillMaxWidth(), true) {
                val duration = minutes.toLongOrNull() ?: 0L
                if (duration > 0) {
                    save(state.copy(timer = System.currentTimeMillis() + duration * 60000))
                    desktop()
                } else message("Wpisz czas w minutach")
            }
        }
        Option("Otwórz Zegar") { launch(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
        if (p.screen == Screen.Island) {
            if (music != null) Player()
            Option("Powiadomienia i multimedia") { open(Screen.Alerts) }
            Option("Ustawienia Luma") { open(Screen.Settings) }
        }
    }
}
