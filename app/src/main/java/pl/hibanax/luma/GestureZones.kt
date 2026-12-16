package pl.hibanax.luma

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.*

private data class Trace(val start: Offset, val end: Offset, val result: String? = null)

/** Observe only touches that Android actually delivers. Never open a panel in the test area. */
private suspend fun PointerInputScope.probe(edges: GestureBounds, show: (Trace?) -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val p = down.position
        val target = edges.zone(p, size, cornerBand.toPx())
        var axis: SwipeAxis? = null
        show(Trace(p, p))
        var complete = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val point = event.changes.singleOrNull() ?: break
                if (point.id != down.id || point.isConsumed) break
                val delta = point.position - p
                if (!point.pressed) {
                    if (event.type != PointerEventType.Release) break
                    val label =
                        when {
                            target == null -> "Poza strefą Lumy"
                            axis == SwipeAxis.Horizontal &&
                                abs(delta.x) > viewConfiguration.touchSlop ->
                                if (delta.x < 0) "Ruch w lewo" else "Ruch w prawo"
                            axis != SwipeAxis.Down || delta.y < pullThreshold() ->
                                "Gest cofnięty lub za krótki"
                            target == Screen.Tools -> "Narzędzia"
                            target == Screen.Alerts -> "Powiadomienia"
                            else -> "Szukaj"
                        }
                    show(Trace(p, point.position, label))
                    complete = true
                    break
                }
                if (axis == null && delta.getDistance() > viewConfiguration.touchSlop)
                    axis = delta.swipeAxis()
                show(Trace(p, point.position))
            }
        } finally {
            if (!complete) show(null)
        }
    }
}

@Composable
internal fun HomeActivity.GestureZones() {
    val profile = state.profile
    var guard by remember(profile.id) { mutableIntStateOf(profile.look.edgeGuard) }
    val density = LocalDensity.current
    val insets = gestureInsets()
    val edges = insets.withMargin(with(density) { guard.dp.roundToPx() })
    val size = LocalDisplay.current
    var trace by remember(edges, guard, size) { mutableStateOf<Trace?>(null) }
    val current = trace
    fun dp(px: Int) = with(density) { px.toDp().value.roundToInt() }

    BoxWithConstraints(
        Modifier.fillMaxSize().testTag("zone-map").semantics { paneTitle = "Strefy gestów" }
    ) {
        val left = with(density) { edges.left.toDp() }
        val right = with(density) { edges.right.toDp() }
        val top = with(density) { edges.top.toDp() }
        val bottom = with(density) { edges.bottom.toDp() }
        val band = cornerBand
        val screenWidth = maxWidth
        val maxPanel = maxHeight * .63f
        Canvas(
            Modifier.fillMaxSize().pointerInput(edges, guard, size) { probe(edges) { trace = it } }
        ) {
            val x = edges.left.toFloat()
            val y = edges.top.toFloat()
            val w = this.size.width
            val h = this.size.height
            val area =
                Size(
                    (w - x - edges.right).coerceAtLeast(0f),
                    (h - y - edges.bottom).coerceAtLeast(0f),
                )
            drawRect(Color(0xff090a12).copy(.82f))
            drawRect(
                Brush.verticalGradient(listOf(Color(0xff30365a), Color(0xff192033), Ink)),
                Offset(x, y),
                area,
            )
            val interval = 24.dp.toPx()
            var row = y + band.toPx() + interval
            while (row < y + area.height) {
                for (column in 1 until (area.width / interval).toInt()) drawCircle(
                    White.copy(.14f),
                    1.dp.toPx(),
                    Offset(x + column * interval, row),
                )
                row += interval
            }
            val a = (w * LEFT_END).coerceIn(x, x + area.width)
            val b = (w * RIGHT_START).coerceIn(a, x + area.width)
            val height = minOf(band.toPx(), area.height)
            fun zone(start: Float, end: Float, color: Color) {
                val pad = 3.dp.toPx()
                if (end - start <= pad * 2 || height <= pad * 2) return
                val at = Offset(start + pad, y + pad)
                val rect = Size(end - start - pad * 2, height - pad * 2)
                val curve = CornerRadius(19.dp.toPx())
                drawRoundRect(
                    Brush.verticalGradient(
                        listOf(color.copy(.52f), color.copy(.26f)),
                        y,
                        y + height,
                    ),
                    at,
                    rect,
                    curve,
                )
                drawRoundRect(color.copy(.58f), at, rect, curve, style = Stroke(1.dp.toPx()))
            }
            zone(x, a, Color(0xff39cfa1))
            zone(a, b, Color(0xffa285ff))
            zone(b, x + area.width, Color(0xff4095ff))
            if (current != null) {
                drawLine(White.copy(.82f), current.start, current.end, 3.dp.toPx(), StrokeCap.Round)
                drawCircle(White, 7.dp.toPx(), current.start)
                drawCircle(White.copy(.3f), 18.dp.toPx(), current.end)
                drawCircle(White, 6.dp.toPx(), current.end)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = top).height(band)) {
            listOf(
                    Triple(
                        (screenWidth * LEFT_END - left).coerceAtLeast(0.dp),
                        Icons.Rounded.Notifications,
                        "Powiadomienia",
                    ),
                    Triple(screenWidth * (RIGHT_START - LEFT_END), Icons.Rounded.Search, "Szukaj"),
                    Triple(
                        (screenWidth * (1f - RIGHT_START) - right).coerceAtLeast(0.dp),
                        Icons.Rounded.Settings,
                        "Narzędzia",
                    ),
                )
                .forEachIndexed { index, (width, icon, label) ->
                    if (index == 0) Spacer(Modifier.width(left))
                    Box(
                        Modifier.width(width).fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, label, Modifier.size(24.dp), tint = White)
                    }
                }
        }
        if (maxHeight > 530.dp && (current == null || current.end.y < size.height * .25f)) {
            Row(
                Modifier.padding(top = maxHeight * .28f)
                    .align(Alignment.TopCenter)
                    .background(Ink.copy(.5f), RoundedCornerShape(24.dp))
                    .padding(vertical = 9.dp, horizontal = 14.dp)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = Sky)
                Text("Zmiana strony", color = White.copy(.86f), fontSize = 14.sp)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Sky)
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter)
                .padding(
                    start = maxOf(12.dp, left),
                    end = maxOf(12.dp, right),
                    bottom = bottom + 12.dp,
                )
                .widthIn(max = 530.dp)
                .fillMaxWidth()
                .heightIn(max = maxPanel)
                .glass(RoundedCornerShape(30.dp), .9f, dark = true, interactive = false)
                .pointerInput(Unit) { detectTapGestures {} }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Round(Icons.Rounded.Close, "Zamknij", ::back)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        "Strefy gestów",
                        Modifier.semantics { heading() },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Round(Icons.Rounded.Check, "Zapisz") {
                    save(state.update(profile.copy(look = profile.look.copy(edgeGuard = guard))))
                    back()
                }
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .background(White.copy(.09f), RoundedCornerShape(18.dp))
                        .padding(14.dp)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                ) {
                    Text(
                        current?.result ?: "Wypróbuj gest",
                        fontWeight = FontWeight.SemiBold,
                        color = Sky,
                    )
                    val point = current?.start
                    Text(
                        if (point == null)
                            "Przeciągnij z kolorowego pola w dół lub przesuń palcem w bok nad kartą."
                        else
                            "Od lewej ${dp(point.x.roundToInt())} dp  ·  Od góry ${dp(point.y.roundToInt())} dp",
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                    )
                }
                Note(
                    "Marginesy Androida w dp\nLewy ${dp(insets.left)}  ·  Prawy ${dp(insets.right)}  ·  Góra ${dp(insets.top)}  ·  Dół ${dp(insets.bottom)}"
                )
                Text(
                    "Minimalny margines po bokach",
                    Modifier.padding(horizontal = 5.dp),
                    fontWeight = FontWeight.Medium,
                )
                CompositionLocalProvider(
                    LocalBacking provides Backing(true, LocalLook.current.coverage(.9f))
                ) {
                    Choices(
                        edgeOptions.map { if (it == 0) "Auto" else "$it dp" },
                        edgeOptions.indexOf(guard),
                    ) {
                        guard = edgeOptions[it]
                    }
                }
                Note(
                    "Ciemne pasy pozostają dla systemu. Jeśli Wstecz koliduje ze zmianą strony, zwiększ margines. Luma widzi tylko dotyk przekazany przez Androida."
                )
            }
        }
    }
}
