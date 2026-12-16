package pl.hibanax.luma

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.core.content.edit
import androidx.core.net.toUri

// The previous layout belongs to this phone. Reuse an ID only if the corresponding
// widget is still present, owned by this host and bound to that very provider.
internal fun Layout.recoverFrom(
    snapshot: Layout,
    now: Long,
    connected: (Tile) -> Boolean,
): Layout {
    val existing = tiles.filter { it.widgetId != null }.associateBy { it.id }
    val restored = snapshot.expire(now)
    return restored.copy(
        tiles =
            restored.tiles.map { tile ->
                if (!tile.host) tile
                else {
                    val kept =
                        existing[tile.id]?.takeIf {
                            it.provider == tile.provider &&
                                it.widgetId == tile.widgetId &&
                                connected(it)
                        }
                    tile.copy(widgetId = kept?.widgetId)
                }
            },
        // Restoring icons must not resurrect old timers, searches or temporary profile rules.
        timer = timer,
        timerDuration = timerDuration,
        pausedMillis = pausedMillis,
        recent = recent,
        until = 0L,
        previous = MAIN,
    )
}

internal fun HomeActivity.appPermissions() {
    launch(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()),
        Settings.ACTION_SETTINGS,
    )
}

internal fun HomeActivity.overlayPermission() {
    launch(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:$packageName".toUri()),
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
    )
}

private fun HomeActivity.disconnectLocal() {
    prefs.edit {
        remove("sources")
        remove("reveal")
        remove("overlayPaused")
    }
    device.setOverlay(false)
    Live.publish(emptyList(), emptyList())
    message("Odłączono źródła i nakładkę w Luma")
}

private fun status(allowed: Boolean) = if (allowed) "Dostęp przyznany" else "Brak dostępu"

@Composable
internal fun HomeActivity.Recovery() {
    var snapshot by remember { mutableStateOf<Layout?>(null) }
    var checking by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        store.snapshot(backup = true) {
            snapshot = it?.takeIf { backup -> backup.initialized }
            checking = false
        }
    }
    Sheet("Odzyskiwanie") {
        Section("Ekran główny")
        Option(
            "Zmień ekran główny",
            if (isHome) "Wybrano Luma" else "Luma działa w podglądzie",
            Icons.Rounded.Home,
        ) {
            launch(Intent(Settings.ACTION_HOME_SETTINGS), Settings.ACTION_SETTINGS)
        }
        Note("Na Samsungu wybierz „Ekran startowy One UI”. Twój układ w Luma zostanie zachowany.")
        Section("Kopia na tym telefonie")
        val backup = snapshot
        when {
            checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
            backup == null ->
                Note("Brak poprawnego poprzedniego zapisu. Możesz wczytać plik z eksportu.")
            else -> {
                Option("Poprzedni zapis", backup.summary(), Icons.Rounded.Refresh) {
                    pendingImport = backup
                    open(Screen.ConfirmImport, "local")
                }
                Note(
                    "Każdy zapis zastępuje poprzednią kopię. Przed przywróceniem zobaczysz podsumowanie."
                )
            }
        }
        Option("Wczytaj z pliku") { chooseBackup() }
        Section("Dostęp w Androidzie")
        Option("Powiadomienia i multimedia", status(device.listener)) {
            launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), Settings.ACTION_SETTINGS)
        }
        Option("Wyświetlanie nad aplikacjami", status(device.overlayAllowed)) {
            overlayPermission()
        }
        Option("Aparat do latarki", status(device.cameraAllowed)) { appPermissions() }
        Note(
            "Dotknij uprawnienia, aby zmienić je w Androidzie. Odłączenie w Luma usuwa wybór źródeł i wyłącza nakładkę. Zgody systemowe zostają bez zmian."
        )
        Option("Odłącz w Luma", "Powiadomienia, multimedia i nakładka", danger = true) {
            open(Screen.Disconnect)
        }
        Section("Dostępność")
        Option("Ustawienia dostępności", "TalkBack, powiększenie i ruch") {
            launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), Settings.ACTION_SETTINGS)
        }
        Option("Wygląd i szkło", "Skróty w rogach i ograniczenie efektów") { open(Screen.Glass) }
    }
}

private fun Layout.summary(): String {
    val widgets = tiles.count { it.cards.isNotEmpty() }
    fun count(n: Int, one: String, few: String, many: String): String {
        val word =
            when {
                n == 1 -> one
                n % 10 in 2..4 && n % 100 !in 12..14 -> few
                else -> many
            }
        return "$n $word"
    }
    return listOf(
            count(pages.size, "strona", "strony", "stron"),
            count(widgets, "widżet", "widżety", "widżetów"),
            count(profiles.size, "profil", "profile", "profili"),
        )
        .joinToString("  ·  ")
}

@Composable
internal fun HomeActivity.RestorePrevious(snapshot: Layout) {
    Sheet("Przywrócić układ?") {
        Section("Teraz")
        Note(state.summary())
        Section("Poprzedni zapis")
        Note(snapshot.summary())
        Note(
            "Zastąpisz strony, wygląd i profile. Bieżący minutnik i uprawnienia zostaną zachowane. Usunięte widżety Androida trzeba połączyć ponownie."
        )
        if (importing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Note("Trwa przywracanie…", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        } else {
            Pill("Przywróć układ", Modifier.fillMaxWidth(), true) {
                val restored =
                    state.recoverFrom(snapshot, System.currentTimeMillis()) {
                        boundProvider(it) != null
                    }
                save(restored, fromBackup = true)
            }
            Pill("Anuluj", Modifier.fillMaxWidth(), onClick = ::back)
        }
    }
}

@Composable
internal fun HomeActivity.ConfirmDisconnect() {
    Sheet("Odłączyć źródła?") {
        Note(
            "Luma zapomni wybór aplikacji, ukryje treść alertów i wyłączy kapsułę nad aplikacjami. Powiadomienia w telefonie oraz zgody Androida zostaną zachowane."
        )
        Pill("Odłącz źródła i nakładkę", Modifier.fillMaxWidth(), true) {
            disconnectLocal()
            back()
        }
        Pill("Anuluj", Modifier.fillMaxWidth(), onClick = ::back)
    }
}
