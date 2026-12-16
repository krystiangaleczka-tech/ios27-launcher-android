package pl.hibanax.luma

import android.app.WallpaperManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.*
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
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*
import kotlinx.coroutines.launch

private val shortcuts = listOf("Latarka", "Aparat", "Zegar", "Brak")

@Composable
fun HomeActivity.WallpaperSheet() {
    val pair = pairDraft ?: return
    var which by remember { mutableIntStateOf(0) }
    val lock = which == 1
    val current = if (lock) pair.lock else pair.home
    fun update(next: Paper) {
        pairDraft = if (lock) pair.copy(lock = next) else pair.copy(home = next)
    }
    val saved = state.profile.pairing == pair
    Sheet(
        "Tapety i blokada",
        max = .98f,
        done = {
            save(state.update(state.profile.copy(pairing = pair)))
            desktop()
        },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) { i ->
                Box(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            if (i == which) 2.dp else 0.dp,
                            if (i == which) LocalContentColor.current else Color.Transparent,
                            RoundedCornerShape(22.dp),
                        )
                        .clickable { which = i }
                        .padding(4.dp)
                ) {
                    PaperPreview(pair, i == 1) { panX, panY, zoom ->
                        if (which == i) {
                            val latest = pairDraft ?: return@PaperPreview
                            val p = if (lock) latest.lock else latest.home
                            val changed =
                                p.copy(
                                    x = (p.x - panX).coerceIn(0f, 1f),
                                    y = (p.y - panY).coerceIn(0f, 1f),
                                    zoom = (p.zoom * zoom).coerceIn(1f, 4f),
                                )
                            pairDraft =
                                if (lock) latest.copy(lock = changed)
                                else latest.copy(home = changed)
                        }
                    }
                }
            }
        }
        Choices(listOf("Pulpit", "Blokada"), which) { which = it }
        Choices(listOf("Perła", "Zmierzch", "Laguna", "Piasek"), papers.indexOf(current.source)) {
            update(Paper(papers[it]))
        }
        Option("Zdjęcie z telefonu", "Luma zapisze lokalną kopię", Icons.Rounded.AddCircle) {
            pick(if (lock) "lock" else "home")
        }
        Text("Powiększenie   %.2f ×".format(current.zoom))
        GlassSlider(current.zoom, { update(current.copy(zoom = it)) }, valueRange = 1f..4f)
        if (!lock)
            Option("Rozmycie tapety", checked = current.blur) {
                update(current.copy(blur = !current.blur))
            }
        else {
            Section("Podgląd blokady")
            Note(
                "Zegar, widżet i skróty są tylko w podglądzie. Na telefonie skonfigurujesz je w One UI."
            )
            Choices(listOf("Prosty", "Szeryfowy"), if (pair.serif) 1 else 0) {
                pairDraft = pair.copy(serif = it == 1)
            }
            Text("Wysokość cyfr")
            GlassSlider(pair.tall, { pairDraft = pair.copy(tall = it) }, valueRange = .75f..2f)
            Option("Widżet baterii", checked = pair.battery) {
                pairDraft = pair.copy(battery = !pair.battery)
            }
            Text("Lewy skrót")
            Choices(shortcuts, pair.left) { pairDraft = pair.copy(left = it) }
            Text("Prawy skrót")
            Choices(shortcuts, pair.right) { pairDraft = pair.copy(right = it) }
        }
        if (!saved)
            Pill("Zapisz parę w Luma", Modifier.fillMaxWidth(), true) {
                save(state.update(state.profile.copy(pairing = pair)))
            }
        else {
            Section("Tapeta systemowa")
            Note("Do Androida trafi samo tło. Zmiana zastąpi poprzednią tapetę wybranego ekranu.")
            val home = WallpaperManager.FLAG_SYSTEM
            val keyguard = WallpaperManager.FLAG_LOCK
            if (wallpaperBusy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Note("Ustawianie tapety…")
            } else {
                Option("Ustaw na ekranie głównym") { applyWallpaper(listOf(home)) }
                Option("Ustaw na blokadzie") { applyWallpaper(listOf(keyguard)) }
                Option("Ustaw obie tapety") { applyWallpaper(listOf(home, keyguard)) }
            }
            if (wallpaperResults.isNotEmpty()) {
                Section("Wynik zapisu")
                for ((flag, result) in wallpaperResults) {
                    val name = if (flag == home) "Pulpit" else "Blokada"
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        val ok = result == WallpaperResult.Saved
                        Icon(
                            if (ok) Icons.Rounded.Check else Icons.Rounded.Info,
                            null,
                            tint = if (ok) Color(0xff219966) else Coral,
                        )
                        Text("$name — ${result.label}", fontSize = 15.sp)
                    }
                }
                val failed =
                    wallpaperResults
                        .filterValues {
                            it == WallpaperResult.Failed || it == WallpaperResult.NotAllowed
                        }
                        .keys
                if (!wallpaperBusy && failed.isNotEmpty())
                    Pill("Ponów nieudany zapis", Modifier.fillMaxWidth()) {
                        applyWallpaper(failed.toList())
                    }
            }
        }
        Option("Ustawienia ekranu blokady") { launch(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
    }
}

@Composable
private fun HomeActivity.PaperPreview(
    pair: Pairing,
    lock: Boolean,
    change: (Float, Float, Float) -> Unit,
) {
    val p = if (lock) pair.lock else pair.home
    val size = LocalDisplay.current
    val image by
        produceState<Backdrop?>(null, p, size) {
            value =
                withContext(Dispatchers.Default) {
                    runCatching {
                        Pictures.render(
                            this@PaperPreview,
                            p,
                            360,
                            (360f * size.height / size.width).toInt(),
                        )
                    }
                        .getOrNull()
                }
        }
    val onMove by rememberUpdatedState(change)
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .aspectRatio(size.width.toFloat() / size.height)
            .clip(RoundedCornerShape(18.dp))
            .background(Ink)
            .pointerInput(lock) {
                detectTransformGestures { _, pan, zoom, _ ->
                    onMove(pan.x / this.size.width, pan.y / this.size.height, zoom)
                }
            }
    ) {
        (image ?: LocalBackdrop.current)?.let {
            Image(
                it.image.asImageBitmap(),
                null,
                Modifier.fillMaxSize()
                    .testTag(
                        if (image == null) "loading" else if (lock) "lock-ready" else "home-ready"
                    ),
                contentScale = ContentScale.Crop,
            )
        }
        if (!Pictures.exists(this@PaperPreview, p.source)) {
            Text(
                "Wybierz zdjęcie ponownie",
                color = White,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (lock) {
            val now = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
            Text(
                now.format(DateTimeFormatter.ofPattern("EEE, d MMM", polish)),
                color = White,
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .065f),
            )
            Text(
                now.format(DateTimeFormatter.ofPattern("HH:mm")),
                style = figures,
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .padding(top = maxHeight * .15f)
                        .graphicsLayer { scaleY = pair.tall },
                fontFamily = if (pair.serif) FontFamily.Serif else FontFamily.SansSerif,
                color = White.copy(.9f),
                fontWeight = FontWeight.Bold,
                fontSize = (maxWidth.value * .29f).sp,
                maxLines = 1,
            )
            if (pair.battery && device.battery >= 0)
                Text(
                    "${device.battery}%",
                    color = White,
                    fontSize = 12.sp,
                    modifier =
                        Modifier.align(Alignment.Center)
                            .background(Ink.copy(.35f), CircleShape)
                            .padding(6.dp),
                )
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                for (s in listOf(pair.left, pair.right)) Box(
                    Modifier.size(28.dp)
                        .background(if (s == 3) Color.Transparent else Ink.copy(.5f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (s != 3)
                        ToolMark(listOf(Tool.Flash, Tool.Camera, Tool.Clock)[s], 16.dp, White)
                }
            }
        } else {
            val cw = maxWidth / 4.4f
            val ch = maxHeight * .116f
            state.tiles
                .filter { it.page == state.current || it.page == DOCK }
                .forEach { t ->
                    Box(
                        Modifier.offset(
                                maxWidth * .06f + cw * t.column,
                                if (t.page == DOCK) maxHeight * .86f
                                else maxHeight * .10f + ch * t.row,
                            )
                            .size(cw * t.w - 5.dp, ch * t.h - 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (t.card != null)
                            Box(
                                Modifier.fillMaxSize()
                                    .background(White.copy(.6f), RoundedCornerShape(10.dp))
                            )
                        else AppArt(entries[t.apps.first()], cw * .73f)
                    }
                }
        }
    }
}
