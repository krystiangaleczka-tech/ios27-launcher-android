package pl.hibanax.luma

import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

internal val Amber = Color(0xffffb346)

@Composable
internal fun HomeActivity.TimerRing(size: Dp, color: Color = Amber) {
    val total = state.timerDuration
    val left = state.remaining(time)
    if (total == 0L) {
        ToolMark(Tool.Timer, size, color)
        return
    }
    Canvas(Modifier.size(size)) {
        val width = this.size.minDimension * .115f
        val style = Stroke(width, cap = StrokeCap.Round)
        val r = (this.size.minDimension - width) / 2
        drawCircle(color.copy(.22f), r, style = style)
        drawArc(
            color,
            -90f,
            360f * (left.toFloat() / total).coerceIn(0f, 1f),
            false,
            topLeft = androidx.compose.ui.geometry.Offset(width / 2, width / 2),
            size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
            style = style,
        )
        if (state.pausedMillis > 0) {
            for (sign in listOf(-1, 1)) {
                val x = center.x + sign * r * .20f
                drawLine(
                    color,
                    androidx.compose.ui.geometry.Offset(x, center.y - r * .27f),
                    androidx.compose.ui.geometry.Offset(x, center.y + r * .27f),
                    width * .84f,
                    StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
internal fun HomeActivity.RunningTimer() {
    val paused = state.pausedMillis > 0
    val left = state.remaining(time)
    val color = if (LocalContentColor.current == White) Amber else Color(0xff9a4700)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimerRing(56.dp, color)
        Column(Modifier.weight(1f)) {
            Text(
                countdown(left, 0),
                style = figures,
                color = color,
                fontSize = 38.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Text(
                if (paused) "Wstrzymano" else "Odliczanie",
                fontSize = 14.sp,
                color = LocalContentColor.current.copy(.75f),
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Pill(if (paused) "Wznów" else "Pauza", Modifier.weight(1f), true) {
            save(state.pauseOrResume(System.currentTimeMillis()))
        }
        if (left <= MAX_TIMER - 60000L)
            Pill("+1 min", Modifier.weight(1f)) {
                save(state.extendTimer(System.currentTimeMillis()))
            }
    }
    TextButton(
        onClick = {
            save(state.stopTimer())
            if (layer?.screen == Screen.Timer) back()
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            "Zatrzymaj minutnik",
            color = if (color == Amber) Color(0xffff8580) else Color(0xffa12638),
        )
    }
}

@Composable
private fun RowScope.TimeInput(name: String, digits: Int, text: String, set: (String) -> Unit) {
    Column(
        Modifier.weight(1f)
            .clip(RoundedCornerShape(21.dp))
            .background(LocalContentColor.current.copy(.1f))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val color = LocalContentColor.current
        BasicTextField(
            text,
            { input -> set(input.filter { it in '0'..'9' }.take(digits)) },
            Modifier.fillMaxWidth().heightIn(min = 50.dp).semantics { contentDescription = name },
            textStyle = figures.copy(textAlign = TextAlign.Center, color = color, fontSize = 36.sp),
            cursorBrush = SolidColor(color),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Text(name, fontSize = 14.sp, color = color.copy(.72f))
    }
}

@Composable
internal fun HomeActivity.TimerSheet() {
    var minutes by remember { mutableStateOf("5") }
    var seconds by remember { mutableStateOf("00") }
    fun begin(duration: Long) {
        save(state.startTimer(System.currentTimeMillis(), duration))
        tick()
        desktop()
    }
    Sheet("Minutnik") {
        if (state.remaining(time) > 0L) RunningTimer()
        else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeInput("Minuty", 3, minutes) { minutes = it }
                TimeInput("Sekundy", 2, seconds) { seconds = it }
            }
            Pill("Uruchom odliczanie", Modifier.fillMaxWidth(), true) {
                val sec = seconds.toLongOrNull() ?: 0L
                val duration = (minutes.toLongOrNull() ?: 0L) * 60000 + sec * 1000
                if (sec > 59) message("Wpisz od 0 do 59 sekund")
                else if (duration <= 0L) message("Wpisz czas odliczania") else begin(duration)
            }
            Section("Szybki start")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (n in listOf(1, 5, 15)) Pill("$n min", Modifier.weight(1f)) {
                    begin(n * 60000L)
                }
            }
        }
        Note(
            "Luma odlicza na pulpicie. Jeśli potrzebujesz alarmu przy zablokowanym telefonie, użyj aplikacji Zegar."
        )
        Option("Otwórz Zegar") { launch(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
    }
}
