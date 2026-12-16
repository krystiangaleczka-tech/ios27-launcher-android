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
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.content.edit
import java.time.*
import java.time.format.DateTimeFormatter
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
    Sheet("Powiadomienia", max = .94f) {
        if (!device.listener) {
            Note(
                "Dostęp pozwala wyświetlać aktywne alerty i sterować muzyką. Może ujawnić prywatne dane. Wybierzesz aplikacje osobno."
            )
            Pill("Wybierz źródła", Modifier.fillMaxWidth(), true) { open(Screen.Sources) }
            Pill("Pomiń", Modifier.fillMaxWidth(), onClick = ::back)
        } else {
            Option("Aplikacje i prywatność", "Wybrano: ${sources.size}", Icons.Rounded.Settings) {
                open(Screen.Sources)
            }
            Choices(listOf("Liczba", "Stosy", "Lista"), state.alertStyle) {
                save(state.copy(alertStyle = it))
            }
            when {
                !Live.connected -> Note("Usługa nie jest połączona. Sprawdź dostęp w Androidzie.")
                sources.isEmpty() -> Note("Wybierz aplikacje, których alerty chcesz zobaczyć.")
                alerts.isEmpty() -> Note("Brak bieżących powiadomień")
                state.alertStyle == 0 -> {
                    Text(
                        "${alerts.size}",
                        style = figures,
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Light,
                    )
                    Note("Liczba aktywnych powiadomień wybranych aplikacji")
                }
                else -> {
                    groups.forEach { (group, list) ->
                        val entry = apps[list.first().src]
                        if (list.size > 1) {
                            val first = list.first()
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(LocalContentColor.current.copy(.13f))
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
                                        fontWeight = FontWeight.Bold,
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
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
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
}

@Composable
private fun HomeActivity.AlertRow(alert: Alert, app: Entry?) {
    var actions by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(LocalContentColor.current.copy(.1f))
    ) {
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
                Text(
                    alert.title ?: app?.name ?: "Powiadomienie",
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
                if (alert.body != null)
                    Text(alert.body, maxLines = 4, overflow = TextOverflow.Ellipsis)
                Text(
                    Instant.ofEpochMilli(alert.time)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("HH:mm")),
                    fontSize = 12.sp,
                    color = LocalContentColor.current.copy(.68f),
                )
            }
            IconButton({ actions = !actions }) {
                Icon(Icons.Rounded.MoreVert, "Opcje powiadomienia")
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
