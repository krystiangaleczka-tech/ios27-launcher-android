package pl.hibanax.luma

import android.app.TimePickerDialog
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import java.time.*
import kotlinx.coroutines.launch

@Composable
fun HomeActivity.Profiles(p: Layer) {
    val symbols = listOf("Dom", "Praca", "Noc", "Czas wolny", "Własny")
    val colors =
        listOf(Sky, Color(0xffbaa1ff), Color(0xffffb471), Color(0xff62daa6), Color(0xffff8891))
    if (p.screen == Screen.Profiles) {
        var expanded by remember { mutableStateOf("") }
        fun activate(id: String, end: Long = 0) {
            save(
                state.copy(
                    active = id,
                    until = end,
                    previous =
                        if (end == 0L) MAIN
                        else if (state.active == id) state.previous else state.active,
                )
            )
            desktop()
        }
        Sheet("Profile") {
            Note(
                "Profil zmienia strony, tapetę i kolory Luma. Dźwięki pozostają pod kontrolą Androida."
            )
            for (profile in state.profiles) {
                val selected = state.active == profile.id
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(colors[profile.tint].copy(.18f))
                        .clickable { activate(if (selected) MAIN else profile.id) }
                        .padding(start = 15.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        listOf(
                            Icons.Rounded.Home,
                            Icons.Rounded.Build,
                            Icons.Rounded.Star,
                            Icons.Rounded.Favorite,
                            Icons.Rounded.Person,
                        )[symbols.indexOf(profile.symbol).coerceAtLeast(0)],
                        null,
                    )
                    Column(Modifier.weight(1f).padding(13.dp)) {
                        Text(profile.name, fontWeight = FontWeight.Bold, maxLines = 2)
                        if (selected)
                            Text(
                                if (state.until > time) "Pozostało " + countdown(state.until, time)
                                else "Aktywny",
                                fontSize = 13.sp,
                            )
                    }
                    IconButton({ open(Screen.EditProfile, profile.id) }) {
                        Icon(Icons.Rounded.Edit, "Edytuj profil")
                    }
                    IconButton({ expanded = if (expanded == profile.id) "" else profile.id }) {
                        Icon(Icons.Rounded.MoreVert, "Czas działania")
                    }
                }
                if (expanded == profile.id) {
                    Option("Na godzinę") { activate(profile.id, time + 3_600_000) }
                    Option("Do wybranej godziny") {
                        val now = ZonedDateTime.now()
                        TimePickerDialog(
                                this@Profiles,
                                { _, h, m ->
                                    var end =
                                        now.withHour(h).withMinute(m).withSecond(0).withNano(0)
                                    if (!end.isAfter(now)) end = end.plusDays(1)
                                    activate(profile.id, end.toInstant().toEpochMilli())
                                },
                                now.hour,
                                now.minute,
                                true,
                            )
                            .show()
                    }
                }
            }
            Option("Nowy profil", icon = Icons.Rounded.Add) { open(Screen.EditProfile) }
            Option("Nie przeszkadzać", "Ustawienia systemowe") {
                launch(
                    Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS),
                    Settings.ACTION_SOUND_SETTINGS,
                )
            }
        }
        return
    }
    val original = state.profiles.find { it.id == p.key }
    var draft by remember {
        mutableStateOf(
            original
                ?: state.profile.copy(
                    id = id(),
                    name = "Praca",
                    symbol = "Praca",
                    tint = 1,
                    look = state.profile.look.copy(style = Style.Tint, hue = 201f),
                    pairing = state.profile.pairing.copy(home = Paper("tide")),
                )
        )
    }
    Sheet(
        if (original == null) "Nowy profil" else "Edytuj profil",
        done = {
            if (draft.name.isBlank()) message("Wpisz nazwę")
            else {
                save(
                    if (original == null) state.copy(profiles = state.profiles + draft)
                    else state.update(draft)
                )
                back()
            }
        },
    ) {
        Input(draft.name, "Nazwa profilu", search = false) { draft = draft.copy(name = it) }
        Choices(symbols, symbols.indexOf(draft.symbol)) { draft = draft.copy(symbol = symbols[it]) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            colors.forEachIndexed { i, c ->
                Box(
                    Modifier.size(48.dp)
                        .clickable { draft = draft.copy(tint = i) }
                        .padding(5.dp)
                        .background(c, CircleShape)
                        .semantics { contentDescription = "Kolor ${i+1}" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (i == draft.tint) Icon(Icons.Rounded.Done, null, tint = Ink)
                }
            }
        }
        Section("Widoczne strony")
        state.pages.forEachIndexed { i, key ->
            val hidden = key in draft.hidden
            Option("Strona ${i+1}", checked = !hidden) {
                if (hidden) draft = draft.copy(hidden = draft.hidden - key)
                else if (draft.hidden.size + 1 < state.pages.size)
                    draft = draft.copy(hidden = draft.hidden + key)
                else message("Pozostaw przynajmniej jedną stronę")
            }
        }
        Note("Po włączeniu profilu dostosuj jego ikony i parę tapet w ustawieniach Luma.")
        if (
            original != null &&
                original.id != MAIN &&
                original.id != state.active &&
                original.id != state.previous
        )
            Option("Usuń profil", danger = true) {
                save(state.copy(profiles = state.profiles - original))
                back()
            }
    }
}
