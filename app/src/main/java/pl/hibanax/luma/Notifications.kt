package pl.hibanax.luma

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.content.edit
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun HomeActivity.Notifications(p: Layer) {
    var sources by remember { mutableStateOf(prefs.getStringSet("sources", emptySet()).orEmpty()) }
    var reveal by remember { mutableStateOf(prefs.getBoolean("reveal", false)) }
    var query by remember { mutableStateOf("") }
    val apps =
        remember(entries) {
            entries.values.filter { it.personal }.distinctBy { it.pkg }.associateBy { it.pkg }
        }
    val alerts = Live.alerts
    if (p.screen == Screen.Sources) {
        Sheet("Źródła") {
            Note(
                "Android może udostępnić usłudze wszystkie alerty. Luma filtruje je według wyboru, w pamięci telefonu. Wybór obejmuje też sesje multimediów i odznaki ikon."
            )
            Option(
                if (device.listener) "Zarządzaj dostępem" else "Włącz dostęp",
                "Ustawienia powiadomień Androida",
            ) {
                launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            if (device.listener) {
                Option(
                    "Pokaż treść alertów",
                    "Tytuł i wiadomość mogą zawierać dane prywatne",
                    checked = reveal,
                ) {
                    reveal = !reveal
                    prefs.edit { putBoolean("reveal", reveal) }
                    Live.refresh(this@Notifications)
                }
                Input(query, "Wybierz aplikacje") { query = it }
                apps.values
                    .filter { query.indexKey() in it.search }
                    .forEach { app ->
                        Option(app.name, checked = app.pkg in sources) {
                            sources =
                                if (app.pkg in sources) sources - app.pkg else sources + app.pkg
                            prefs.edit { putStringSet("sources", sources) }
                            Live.refresh(this@Notifications)
                        }
                    }
            }
        }
        return
    }
    val expanded = remember { mutableStateListOf<String>() }
    val groups =
        remember(alerts, state.alertStyle) {
            alerts.groupBy { if (state.alertStyle == 1) it.group else it.key }
        }
    LaunchedEffect(groups) { expanded.retainAll(groups.filterValues { it.size > 1 }.keys) }
    val now = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    // R43: the panel lies on the blurred desktop, date and a large clock on top,
    // the cards at the bottom. Close and the privacy settings stay as buttons.
    Box(
        // The dark tint is drawn under the panel by the launcher, so it fades instead of sliding.
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { back() } }
            .safeDrawingPadding()
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (device.listener)
                    Round(Icons.Rounded.Settings, "Aplikacje i prywatność") {
                        open(Screen.Sources)
                    }
                else Spacer(Modifier.size(48.dp))
            }
            Text(
                now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("pl")))
                    .replaceFirstChar { it.uppercase() },
                Modifier.padding(top = 6.dp),
                color = White.copy(.92f),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                now.format(DateTimeFormatter.ofPattern("HH:mm")),
                color = White.copy(.9f),
                fontSize = 84.sp,
                lineHeight = 92.sp,
                fontWeight = FontWeight.SemiBold,
                style = figures.copy(letterSpacing = (-2).sp),
            )
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val scroll = rememberScrollState()
                Column(
                    // Only scroll when the cards overflow, so a swipe up can close the panel.
                    Modifier.fillMaxWidth().verticalScroll(scroll, enabled = scroll.maxValue > 0),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!device.listener) {
                        Column(
                            Modifier.fillMaxWidth()
                                .card()
                                .pointerInput(Unit) { detectTapGestures {} }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Powiadomienia", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Note(
                                "Dostęp pozwala wyświetlać aktywne alerty i sterować muzyką. Może ujawnić prywatne dane. Wybierzesz aplikacje osobno."
                            )
                            Pill("Wybierz źródła", Modifier.fillMaxWidth(), true) {
                                open(Screen.Sources)
                            }
                            Pill("Pomiń", Modifier.fillMaxWidth(), onClick = ::back)
                        }
                    } else
                        when {
                            !Live.connected ->
                                Notice("Usługa nie jest połączona. Sprawdź dostęp w Androidzie.")
                            sources.isEmpty() ->
                                Notice("Wybierz aplikacje, których alerty chcesz zobaczyć.")
                            alerts.isEmpty() -> Notice("Brak bieżących powiadomień")
                            state.alertStyle == 0 -> {
                                Text(
                                    "${alerts.size}",
                                    style = figures,
                                    fontSize = 72.sp,
                                    fontWeight = FontWeight.Light,
                                )
                                Notice("Liczba aktywnych powiadomień wybranych aplikacji")
                            }
                            else -> {
                                groups.forEach { (group, list) ->
                                    val entry = apps[list.first().src]
                                    if (list.size > 1) {
                                        val first = list.first()
                                        Row(
                                            Modifier.fillMaxWidth()
                                                .card()
                                                .clickable {
                                                    if (group in expanded) expanded.remove(group)
                                                    else expanded.add(group)
                                                }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            AppArt(entry, 38.dp)
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    entry?.name ?: "Powiadomienia",
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (first.title != null && group !in expanded)
                                                    Text(
                                                        first.title,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        fontSize = 14.sp,
                                                    )
                                            }
                                            Text(
                                                if (group in expanded) "Zwiń • ${list.size}"
                                                else "Rozwiń • ${list.size}",
                                                color = White.copy(.8f),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                    if (list.size == 1 || group in expanded)
                                        list.forEach { alert ->
                                            key(alert.key) { AlertRow(alert, entry) }
                                        }
                                }
                            }
                        }
                }
            }
            if (device.listener)
                Box(Modifier.padding(top = 10.dp, bottom = 4.dp).pointerInput(Unit) {
                    detectTapGestures {}
                }) {
                    Choices(listOf("Liczba", "Stosy", "Lista"), state.alertStyle) {
                        save(state.copy(alertStyle = it))
                    }
                }
            CloseHandle(::back)
        }
    }
}

/** R43 card: translucent glass with a thin light edge, white text. */
@Composable
private fun Modifier.card(): Modifier {
    val shape = RoundedCornerShape(24.dp)
    return glass(shape, 0f).border(1.dp, White.copy(.16f), shape)
}

@Composable
private fun Notice(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().card().padding(horizontal = 16.dp, vertical = 14.dp),
        color = White.copy(.9f),
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun HomeActivity.AlertRow(alert: Alert, app: Entry?) {
    var actions by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    Column(Modifier.fillMaxWidth().card().pointerInput(Unit) { detectTapGestures {} }) {
        Row(
            Modifier.fillMaxWidth()
                .offset { IntOffset(drag.toInt(), 0) }
                .pointerInput(alert.key) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            actions = drag < -40.dp.toPx()
                            drag = 0f
                        },
                        onDragCancel = { drag = 0f },
                    ) { e, d ->
                        e.consume()
                        drag = (drag + d).coerceIn(-100.dp.toPx(), 0f)
                    }
                }
                .combinedClickable(
                    onClick = {
                        if (alert.tap == null) actions = !actions else followAlert(alert)
                    },
                    onLongClick = { actions = !actions },
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppArt(app, 38.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        alert.title ?: app?.name ?: "Powiadomienie",
                        Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 2,
                    )
                    Text(
                        ago(alert.time),
                        Modifier.padding(start = 8.dp),
                        fontSize = 12.sp,
                        color = White.copy(.7f),
                    )
                }
                if (alert.body != null)
                    Text(
                        alert.body,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                    )
            }
            Box(
                Modifier.size(32.dp, 48.dp)
                    .clickable(role = Role.Button) { actions = !actions }
                    .semantics { contentDescription = "Opcje powiadomienia" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MoreVert, null, tint = White.copy(.6f))
            }
        }
        if (actions) {
            Option("Ukryj w Luma", "Do ponownego połączenia usługi") {
                Live.service?.hide(alert.key)
            }
            if (alert.removable)
                Option("Usuń z telefonu", danger = true) { Live.service?.remove(alert) }
        }
    }
}

private fun HomeActivity.ago(at: Long): String {
    val minutes = ((time - at) / 60000L).coerceAtLeast(0L)
    return when {
        minutes < 1 -> "teraz"
        minutes < 60 -> "$minutes min temu"
        else ->
            Instant.ofEpochMilli(at)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm"))
    }
}

internal fun HomeActivity.followAlert(alert: Alert) {
    Live.refresh(this)
    val current = Live.alerts.firstOrNull { it.key == alert.key && it.time == alert.time }
    val tap = current?.tap ?: return message("To powiadomienie jest już niedostępne")
    runCatching { tap.send() }
        .onFailure {
            message("Ta akcja już wygasła")
            Live.refresh(this)
        }
}
