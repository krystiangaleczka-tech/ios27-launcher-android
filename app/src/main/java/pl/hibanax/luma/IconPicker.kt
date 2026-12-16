package pl.hibanax.luma

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.graphics.withScale
import java.time.Instant
import java.time.ZoneId

internal val LocalIconTime = staticCompositionLocalOf<() -> Long> { { System.currentTimeMillis() } }

// Tangents taper to zero curvature where the corners meet each straight edge.
internal val iconShape = GenericShape { s, _ ->
    val w = s.width
    val h = s.height
    moveTo(.36f * w, 0f)
    lineTo(.64f * w, 0f)
    cubicTo(.775f * w, 0f, .84f * w, .005f * h, .899f * w, .044f * h)
    cubicTo(.988f * w, .102f * h, w, .18f * h, w, .36f * h)
    lineTo(w, .64f * h)
    cubicTo(w, .82f * h, .988f * w, .898f * h, .899f * w, .956f * h)
    cubicTo(.84f * w, .995f * h, .775f * w, h, .64f * w, h)
    lineTo(.36f * w, h)
    cubicTo(.225f * w, h, .16f * w, .995f * h, .101f * w, .956f * h)
    cubicTo(.012f * w, .898f * h, 0f, .82f * h, 0f, .64f * h)
    lineTo(0f, .36f * h)
    cubicTo(0f, .18f * h, .012f * w, .102f * h, .101f * w, .044f * h)
    cubicTo(.16f * w, .005f * h, .225f * w, 0f, .36f * w, 0f)
    close()
}

@Composable
internal fun FullColorIcon(art: Emblem) {
    val bitmap = remember(art) { IconArt.plate(art).asImageBitmap() }
    Image(
        bitmap,
        null,
        Modifier.fillMaxSize().testTag("emblem-" + art.name),
        filterQuality = FilterQuality.Medium,
    )
    if (art == Emblem.Calendar || art == Emblem.Clock) {
        val time = LocalIconTime.current
        Canvas(Modifier.fillMaxSize()) {
            val current = Instant.ofEpochMilli(time()).atZone(ZoneId.systemDefault())
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.withScale(size.width / 100f, size.height / 100f) {
                    IconPainter(c).live(art, current)
                }
            }
        }
    }
}

@Composable
fun HomeActivity.PickIcon(key: String) {
    val app = entries[key]
    if (app == null) {
        Sheet("Wybierz ikonę") { Note("Aplikacja jest teraz niedostępna.") }
        return
    }
    val start = state.profile.look
    var choice by remember(key) { mutableStateOf(start.iconChoices[key]) }
    var auto by remember(key) { mutableStateOf(key !in start.iconChoices) }
    val preview = start.copy(style = Style.Normal, lumaIcons = true).choose(key, choice, auto)
    Sheet(
        "Wybierz ikonę",
        done = {
            save(state.update(state.profile.copy(look = preview)))
            back()
            if (layer?.screen == Screen.Menu) back()
        },
        max = .94f,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppArt(app, 65.dp, style = preview)
            Column(Modifier.weight(1f)) {
                Text(app.name, style = MaterialTheme.typography.titleMedium)
                Note(preview.emblem(key, app.pkg)?.label ?: "Ikona aplikacji")
            }
        }
        if (start.style != Style.Normal || !start.lumaIcons)
            Note("Zapis włączy kolorowe ikony Luma dla bieżącego profilu.")
        Choices(
            listOf("Auto", "Z aplikacji"),
            when {
                auto -> 0
                choice == null -> 1
                else -> -1
            },
        ) {
            auto = it == 0
            choice = null
        }
        Emblem.entries.chunked(4).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                group.forEach { art ->
                    val picked = !auto && choice == art
                    Column(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(LocalContentColor.current.copy(if (picked) .18f else .0f))
                            .clickable(role = Role.RadioButton) {
                                auto = false
                                choice = art
                            }
                            .semantics { selected = picked }
                            .testTag("choose-" + art.name)
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(Modifier.size(51.dp).clip(iconShape)) { FullColorIcon(art) }
                        Text(
                            art.label,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
