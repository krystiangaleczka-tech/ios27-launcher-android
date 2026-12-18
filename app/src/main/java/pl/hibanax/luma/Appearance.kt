package pl.hibanax.luma

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import kotlin.math.*
import kotlinx.coroutines.launch

@Composable
fun HomeActivity.ArrangeSheet() {
    // Usage access is granted in system settings; read it again when the sheet comes back.
    var used by remember { mutableStateOf(usage() != null) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watch =
            androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) used = usage() != null
            }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch) }
    }
    Sheet("Ułóż aplikacje", max = .62f) {
        Note(
            "Dock, foldery i widżety zostają na miejscu. Pozostałe ikony trafią na kolejne strony, od pierwszej, tyle stron, ile trzeba."
        )
        Option(
            "Najczęściej używane",
            if (used) "Z ostatnich 30 dni" else "Wymaga dostępu do danych o użyciu",
            Icons.Rounded.Star,
        ) {
            if (used) arrange(0)
            else {
                message("Włącz Luma na liście, potem wróć tutaj")
                launch(
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                        .setData(android.net.Uri.parse("package:$packageName")),
                    Settings.ACTION_USAGE_ACCESS_SETTINGS,
                )
            }
        }
        Option("Najnowsze instalacje", "Ostatnio zainstalowane na początku", Icons.Rounded.Add) {
            arrange(1)
        }
        Option("Alfabetycznie", "Od A do Z", Icons.AutoMirrored.Rounded.List) { arrange(2) }
    }
}

@Composable
fun HomeActivity.SettingsSheet() {
    Sheet("Luma") {
        Section(if (isHome) "Ekran główny" else "Tryb podglądu")
        if (rescue)
            Note(
                "Tryb bezpieczny ogranicza efekty i widżety. Jeśli obie kopie są uszkodzone, wczytaj poprawny układ."
            )
        Option(
            if (isHome) "Wróć do One UI" else "Ustaw Luma jako ekran główny",
            "Wybór potwierdzisz w Androidzie",
            Icons.Rounded.Home,
            onClick = ::requestHome,
        )
        Option(
            "Ułóż aplikacje od nowa",
            "Wszystkie aplikacje na stronach, według użycia lub instalacji",
            Icons.Rounded.Refresh,
        ) {
            open(Screen.Arrange)
        }
        Option(
            "Nowe aplikacje na pulpicie",
            "Wyłącz, aby dodawać je tylko do biblioteki",
            checked = state.autoAdd,
        ) {
            save(state.copy(autoAdd = !state.autoAdd))
        }
        Section("Personalizacja")
        Option("Dostosuj ikony", "Rozmiar, styl i kolory", Icons.Rounded.Edit) { open(Screen.Look) }
        Option("Wygląd i szkło", "Motyw, przezroczystość i ruch", Icons.Rounded.Star) {
            open(Screen.Glass)
        }
        Option("Tapety i blokada", icon = Icons.Rounded.Lock) { open(Screen.Wallpapers) }
        Option(
            "Tryb poziomy",
            "Pulpit obraca się razem z telefonem. Domyślnie zostaje w pionie.",
            checked = landscape,
        ) {
            allowLandscape(!landscape)
        }
        Option("Strony i widżety", icon = Icons.AutoMirrored.Rounded.List) {
            desktop()
            editing = true
            open(Screen.Editor, state.current)
        }
        Option("Profile", state.profile.name, Icons.Rounded.Person) { open(Screen.Profiles) }
        Section("Prywatność i dostęp")
        Option(
            "Powiadomienia i multimedia",
            if (device.listener) "Wybierz aplikacje i widoczność treści" else "Dostęp wyłączony",
        ) {
            open(Screen.Sources)
        }
        Option(
            "Kapsuła nad aplikacjami",
            "Opcjonalna. Wymaga roli ekranu głównego i dostępu do alertów. Dłuższy dotyk wyłącza nakładkę.",
            checked = device.overlayOn,
        ) {
            when {
                device.overlayOn -> device.setOverlay(false)
                !isHome -> message("Najpierw wybierz Luma jako ekran główny")
                !device.listener -> open(Screen.Sources)
                !device.overlayAllowed ->
                    launch(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            "package:$packageName".toUri(),
                        )
                    )
                else -> device.setOverlay(true)
            }
        }
        Option("Uprawnienia Luma", icon = Icons.Rounded.Info) {
            launch(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:$packageName".toUri(),
                )
            )
        }
        Section("Układ")
        Note(
            "Kopia JSON zawiera nazwy pakietów, foldery i profile. Zdjęcia zostają na telefonie. Widżety Androida po imporcie wymagają ponownego połączenia."
        )
        Option("Eksportuj układ") { exportLayout.launch("Luma-uklad.json") }
        Option("Importuj układ") {
            importLayout.launch(
                arrayOf("application/json", "text/plain", "application/octet-stream")
            )
        }
        Option("Raport ikon", "Warstwy monochromatyczne i zamienniki") { open(Screen.Icons) }
        Note("Luma 0.3.0  •  kompilacja 3")
    }
}

@Composable
fun HomeActivity.ConfirmImport() {
    val imported = pendingImport ?: return
    Sheet("Zastąpić układ?") {
        Note(
            "Strony: ${imported.pages.size}   •   Profile: ${imported.profiles.size}\nPonowne powiązanie: ${imported.tiles.count { it.host }} widżetów."
        )
        Note("Zmiana zastąpi bieżące strony i ustawienia. Uprawnienia i zgody nie są importowane.")
        if (importing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Note("Trwa zapisywanie układu…")
        } else {
            Pill("Zastąp układ", Modifier.fillMaxWidth(), true) {
                save(imported, fromBackup = true)
            }
            Pill("Anuluj", Modifier.fillMaxWidth(), onClick = ::back)
        }
    }
}

@Composable
fun HomeActivity.IconsReport() {
    val fallback = entries.values.filterNot { it.nativeSymbol }
    val match =
        entries.values.count { look.copy(style = Style.Normal).emblem(it.key, it.pkg) != null }
    Sheet("Raport ikon") {
        Section("Styl domyślny")
        Note("Luma • $match     Z aplikacji • ${entries.size-match}")
        Section("Pozostałe style")
        Note(
            "Własną warstwę monochromatyczną udostępnia ${entries.size-fallback.size} z ${entries.size} aplikacji."
        )
        Section("Zamienniki • ${fallback.size}")
        fallback.forEach { app ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AppArt(app, 38.dp, style = Look(lumaIcons = false))
                AppArt(app, 38.dp, style = look.copy(style = Style.Tint))
                Text(app.name)
            }
        }
    }
}

@Composable
fun HomeActivity.Appearance(icons: Boolean) {
    val draft = appearance ?: state.profile.look
    fun apply(value: Look) {
        appearance = value
    }
    Sheet(
        if (icons) "Dostosuj" else "Wygląd",
        done = {
            save(state.update(state.profile.copy(look = draft)))
            desktop()
        },
        max = if (icons) .54f else .59f,
    ) {
        if (icons) {
            Choices(listOf("Małe z podpisami", "Duże bez etykiet"), if (draft.large) 1 else 0) {
                apply(draft.copy(large = it == 1))
            }
            val app = entries.values.firstOrNull()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Style.entries.forEach { mode ->
                    val selected = draft.style == mode
                    Column(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(17.dp))
                            .clickable { apply(draft.copy(style = mode)) }
                            .background(LocalContentColor.current.copy(if (selected) .15f else 0f))
                            .semantics { this.selected = selected }
                            .padding(vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AppArt(app, 43.dp, style = draft.copy(style = mode))
                        Text(
                            mode.title,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (draft.style == Style.Normal) {
                Section("Kolorowe ikony")
                Choices(listOf("Luma", "Z aplikacji"), if (draft.lumaIcons) 0 else 1) {
                    apply(draft.copy(lumaIcons = it == 0))
                }
                Note(
                    "Przytrzymaj ikonę na pulpicie i wybierz „Wybierz ikonę”, aby zmienić ją osobno."
                )
            }
            if (draft.style in listOf(Style.Tint, Style.Clear)) {
                Choices(Tone.entries.map { it.title }, draft.tone.ordinal) {
                    apply(draft.copy(tone = Tone.entries[it]))
                }
            }
            if (draft.style == Style.Tint) {
                val hue = draft.hue
                ColorTrack("Odcień", hue / 360f, (0..12).map { Color.hsv(it * 30f, .9f, 1f) }) {
                    apply(draft.copy(hue = it * 360f))
                }
                ColorTrack("Nasycenie", draft.saturation, listOf(White, Color.hsv(hue, 1f, 1f))) {
                    apply(draft.copy(saturation = it))
                }
                Pill("Pobierz kolor z tapety", Modifier.fillMaxWidth()) { open(Screen.PickColor) }
            }
        } else {
            Choices(Tone.entries.map { it.title }, draft.theme.ordinal) {
                apply(draft.copy(theme = Tone.entries[it]))
            }
            Text("Krycie szkła   ${(draft.opacity*100).roundToInt()}%")
            Slider(
                draft.opacity,
                { apply(draft.copy(opacity = it)) },
                Modifier.semantics { contentDescription = "Krycie szkła" },
                enabled = !draft.solid,
            )
            Option("Ogranicz przezroczystość", checked = draft.solid) {
                apply(draft.copy(solid = !draft.solid))
            }
            Option("Ogranicz ruch", checked = draft.still) {
                apply(draft.copy(still = !draft.still))
            }
        }
    }
}

@Composable
private fun ColorTrack(label: String, value: Float, colors: List<Color>, onValue: (Float) -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(13.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(colors))
        )
        Slider(
            value,
            onValue,
            Modifier.semantics { contentDescription = label },
            colors =
                SliderDefaults.colors(
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    thumbColor = White,
                ),
        )
    }
}

@Composable
fun HomeActivity.Eyedropper() {
    val source = LocalBackdrop.current
    var where by remember { mutableStateOf(Offset(.5f, .5f)) }
    val color = source?.sample(where.x, where.y)
    Box(Modifier.fillMaxSize().background(Ink)) {
        if (source != null && color != null) {
            Image(
                source.image.asImageBitmap(),
                "Dotknij wybranego koloru",
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var event = down
                        while (event.pressed) {
                            event.consume()
                            where =
                                Offset(
                                    (event.position.x / size.width).coerceIn(0f, 1f),
                                    (event.position.y / size.height).coerceIn(0f, 1f),
                                )
                            event = awaitPointerEvent().changes.first()
                        }
                    }
                },
                contentScale = ContentScale.FillBounds,
            )
            Canvas(Modifier.fillMaxSize()) {
                val at = Offset(size.width * where.x, size.height * where.y)
                drawCircle(Color(color), 27.dp.toPx(), at)
                drawCircle(White, 27.dp.toPx(), at, style = Stroke(4.dp.toPx()))
            }
        }
        Row(
            Modifier.safeDrawingPadding().align(Alignment.BottomCenter).padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Pill("Anuluj", onClick = ::back)
            if (color != null)
                Pill("Użyj #%06X".format(color and 0xffffff), primary = true) {
                    val hsv = FloatArray(3)
                    android.graphics.Color.colorToHSV(color, hsv)
                    appearance = appearance?.copy(hue = hsv[0], saturation = hsv[1])
                    back()
                }
        }
    }
}
