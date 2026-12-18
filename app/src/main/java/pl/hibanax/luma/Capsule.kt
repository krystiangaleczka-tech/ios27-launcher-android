package pl.hibanax.luma

import android.app.Notification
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
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

private val Mint = Color(0xff71e49f)

private fun HomeActivity.activities() =
    orderedActivities(
        state.remaining(time) > 0L,
        Live.music,
        Live.alerts,
        device.charging && device.battery >= 0 && device.chargingUntil > time,
        Live.pinned,
    )

private fun ActivityKey.link() =
    (this as? ActivityKey.Link)?.let { id ->
        Live.alerts.find { it.key == id.key && it.isLink() }
    }

private fun ActivityKey.label() =
    when (this) {
        ActivityKey.Timer -> "Minutnik"
        ActivityKey.Charging -> "Ładowanie"
        is ActivityKey.Media -> "Muzyka"
        is ActivityKey.Link ->
            if (link()?.category == Notification.CATEGORY_CALL) "Połączenie" else "Nawigacja"
    }

private fun ActivityKey.accent() =
    when (this) {
        ActivityKey.Timer -> Amber
        ActivityKey.Charging -> Mint
        is ActivityKey.Media -> Sky
        is ActivityKey.Link -> Mint
    }

private fun HomeActivity.visit(item: ActivityKey) {
    if (item !in activities()) return
    when (item) {
        ActivityKey.Timer -> open(Screen.Timer)
        ActivityKey.Charging -> open(Screen.Island, "active")
        is ActivityKey.Link -> item.link()?.let { followAlert(it) }
        is ActivityKey.Media -> {
            val m = Live.music ?: return
            if (m.open == null) open(Screen.ToolDetails, Tool.Music.name)
            else musicAction(m) { it.open?.send() }
        }
    }
}

@Composable
private fun HomeActivity.Badge(item: ActivityKey, size: Dp) {
    when (item) {
        ActivityKey.Timer -> TimerRing(size)
        is ActivityKey.Media -> Cover(Live.music, size)
        ActivityKey.Charging -> Icon(Icons.Rounded.Add, null, Modifier.size(size), tint = Mint)
        is ActivityKey.Link -> {
            val app = entries.values.firstOrNull { it.personal && it.pkg == item.link()?.src }
            if (app != null) AppArt(app, size)
            else Icon(Icons.Rounded.Notifications, null, Modifier.size(size), tint = Mint)
        }
    }
}

private fun HomeActivity.summary(item: ActivityKey) =
    when (item) {
        ActivityKey.Timer -> countdown(state.remaining(time), 0)
        ActivityKey.Charging -> "Ładowanie  ${device.battery}%"
        is ActivityKey.Media -> Live.music?.title ?: "Multimedia"
        is ActivityKey.Link -> item.label()
    }

@Composable
fun HomeActivity.capsuleWidth(): Dp {
    val main = activities().firstOrNull()
    val screen = LocalDisplay.current.width / LocalDensity.current.density
    val width by
        animateDpAsState(
            (screen * if (main == null) .317f else .47f).coerceIn(95f, 245f).dp +
                island.dw.dp,
            animationSpec =
                if (look.still) snap() else spring(stiffness = 650f, dampingRatio = .86f),
            label = "Kapsuła",
        )
    return width
}

/**
 * The island of R01 and R33. [pill] is the visible height, [reach] the height of the touch area
 * from the top of the pill. A second activity is a detached circle on the right (R35).
 */
@Composable
fun HomeActivity.Capsule(width: Dp, pill: Dp, reach: Dp) {
    val items = activities()
    val main = items.firstOrNull()
    val screen = LocalDisplay.current.width / LocalDensity.current.density
    val second = items.getOrNull(1)?.takeIf { screen > 365f }
    val badge = pill * .58f
    fun expand() = open(Screen.Island, if (items.isEmpty()) "" else "active")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val label = if (main == null) "Ustawienia Luma" else "${main.label()}, ${summary(main)}"
        Box(
            Modifier.width(width)
                .height(reach)
                .testTag("capsule")
                .combinedClickable(
                    role = Role.Button,
                    indication = null,
                    interactionSource = null,
                    onClick = { if (main == null) open(Screen.Settings) else visit(main) },
                    onLongClickLabel = "Rozwiń aktywności",
                    onLongClick = ::expand,
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .height(pill)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .padding(horizontal = pill * .3f)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (main != null) {
                    Badge(main, badge)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        summary(main),
                        Modifier.weight(1f, false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = main.accent(),
                        style = if (main == ActivityKey.Timer) figures else LocalTextStyle.current,
                        fontSize = if (main == ActivityKey.Timer) (pill.value * .46f).sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (second != null)
            Box(
                Modifier.width(pill)
                    .height(reach)
                    .testTag("capsule-second")
                    .combinedClickable(
                        role = Role.Button,
                        indication = null,
                        interactionSource = null,
                        onClick = { visit(second) },
                        onLongClickLabel = "Rozwiń aktywności",
                        onLongClick = ::expand,
                    )
                    .semantics { contentDescription = "${second.label()}, ${summary(second)}" },
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    Modifier.size(pill)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) {
                    Badge(second, badge)
                }
            }
    }
}

@Composable
private fun HomeActivity.ActivityCard(item: ActivityKey, allowPin: Boolean) {
    val pinned = Live.pinned == item
    val color = item.accent()
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(color.copy(.15f), White.copy(.07f))))
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 34.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                item.label(),
                Modifier.weight(1f),
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = color,
            )
            if (allowPin || pinned) {
                val name = if (pinned) "Odepnij" else "Przypnij"
                Box(
                    Modifier.heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { Live.pin(if (pinned) null else item) }
                        .clearAndSetSemantics {
                            contentDescription = "$name • ${item.label()}"
                            role = Role.Button
                            onClick {
                                Live.pin(if (pinned) null else item)
                                true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.clip(CircleShape)
                            .background(if (pinned) color else White.copy(.12f))
                            .padding(vertical = 6.dp, horizontal = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (pinned) Icon(Icons.Rounded.Star, null, Modifier.size(14.dp), tint = Ink)
                        Text(
                            name,
                            fontSize = 13.sp,
                            color = if (pinned) Ink else White,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
        when (item) {
            ActivityKey.Timer -> RunningTimer()
            ActivityKey.Charging ->
                Text("${device.battery}%", style = figures, fontSize = 30.sp, color = Mint)
            is ActivityKey.Media -> Player(compact = true)
            is ActivityKey.Link ->
                item.link()?.let { alert ->
                    Option(sourceName(alert.src), "Otwórz aplikację") { followAlert(alert) }
                }
        }
    }
}

@Composable
fun HomeActivity.Activities(p: Layer) {
    if (p.screen == Screen.Timer) {
        TimerSheet()
        return
    }
    val items = activities()
    val finished = p.key == "active" && items.isEmpty()
    LaunchedEffect(finished) { if (finished && layer == p) back() }
    if (finished) return
    val safeTop = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(.24f))
            .pointerInput(Unit) { detectTapGestures { back() } }
    ) {
        // R36: the black panel grows sideways and down from the island; the camera
        // zone at its top stays empty.
        val frame = islandFrame(safeTop, maxHeight, island)
        Column(
            Modifier.padding(top = (frame.top - 6.dp).coerceAtLeast(0.dp))
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                )
                .padding(horizontal = 8.dp)
                .align(Alignment.TopCenter)
                .widthIn(max = 530.dp)
                .fillMaxWidth()
                .wrapContentHeight()
                .clip(RoundedCornerShape(42.dp))
                .background(Color.Black)
                .pointerInput(Unit) { detectTapGestures {} }
                .pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dy = 0f },
                        onDragEnd = { if (dy < -32.dp.toPx()) back() },
                        onDragCancel = { dy = 0f },
                    ) { e, d ->
                        e.consume()
                        dy += d
                    }
                }
                .padding(start = 12.dp, end = 12.dp, top = frame.height + 12.dp, bottom = 4.dp)
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items.forEach { item ->
                    key(item) { ActivityCard(item, items.size > 1 && item != ActivityKey.Charging) }
                }
                if (ActivityKey.Timer !in items)
                    Pill("Ustaw minutnik", Modifier.fillMaxWidth()) { open(Screen.Timer) }
                if (Live.music == null)
                    Option("Multimedia", "Wybierz źródła i sprawdź dostęp") { open(Screen.Sources) }
            }
            // Accessible collapse instead of a title bar; swipe up anywhere also closes.
            Row(
                Modifier.fillMaxWidth().testTag("activities-handle"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton({ open(Screen.Settings) }) {
                    Icon(Icons.Rounded.Settings, "Ustawienia Luma", tint = White.copy(.6f))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(36.dp, 5.dp).background(White.copy(.3f), CircleShape)
                    )
                }
                IconButton(::back) { Icon(Icons.Rounded.KeyboardArrowUp, "Zamknij", tint = White.copy(.8f)) }
            }
        }
    }
}

/** Offsets in dp added to the automatic island frame (Luma settings → Wyspa nad aparatem). */
data class IslandFit(val dy: Float = 0f, val dh: Float = 0f, val dw: Float = 0f)

/** Island position on this screen: the camera cut-out when Android reports it, else R01. */
internal class IslandFrame(val x: Dp, val y: Dp, val height: Dp) {
    val top: Dp
        get() = y - height / 2
}

@Composable
internal fun islandFrame(safeTop: Dp, screenHeight: Dp, fit: IslandFit = IslandFit()): IslandFrame {
    val view = LocalView.current
    val density = LocalDensity.current
    val screen = LocalDisplay.current
    val hole =
        view.rootWindowInsets?.displayCutout?.boundingRects?.firstOrNull {
            it.top <= 0 && it.bottom < view.height / 4
        }
    val cy =
        with(density) {
            hole?.exactCenterY()?.toDp()?.plus(2.dp)
                ?: if (safeTop > 0.dp) safeTop / 2 else screenHeight * .035f
        }
    val cx = with(density) { hole?.exactCenterX()?.toDp() ?: (screen.width / 2f).toDp() }
    // The lens sits low in the reported cut-out, so the pill covers most of its height.
    val pill =
        if (hole != null) with(density) { (hole.height() * .86f).toDp() }.coerceIn(26.dp, 44.dp)
        else (2 * (cy - screenHeight * .012f)).coerceIn(24.dp, maxOf(24.dp, screenHeight * .042f))
    return IslandFrame(cx, cy + fit.dy.dp, (pill + fit.dh.dp).coerceAtLeast(16.dp))
}

/** Live calibration: the island on the desktop follows the sliders. */
@Composable
fun HomeActivity.IslandFitSheet() {
    val fit = island
    fun change(next: IslandFit) {
        islandDraft = next
    }
    fun step(v: Float) = kotlin.math.round(v * 2f) / 2f
    fun label(v: Float) = (if (v > 0f) "+" else "") + "%.1f".format(v) + " dp"
    Sheet(
        "Wyspa nad aparatem",
        done = {
            saveIslandFit(fit)
            back()
        },
        max = .5f,
    ) {
        Note("Przesuń suwaki tak, żeby wyspa zakryła obiektyw przedniego aparatu.")
        Text("Położenie w pionie   ${label(fit.dy)}")
        Slider(
            fit.dy,
            { change(fit.copy(dy = step(it))) },
            Modifier.semantics { contentDescription = "Położenie wyspy w pionie" },
            valueRange = -12f..12f,
        )
        Text("Wysokość   ${label(fit.dh)}")
        Slider(
            fit.dh,
            { change(fit.copy(dh = step(it))) },
            Modifier.semantics { contentDescription = "Wysokość wyspy" },
            valueRange = -12f..16f,
        )
        Text("Szerokość   ${label(fit.dw)}")
        Slider(
            fit.dw,
            { change(fit.copy(dw = step(it))) },
            Modifier.semantics { contentDescription = "Szerokość wyspy" },
            valueRange = -60f..80f,
        )
        Pill("Przywróć automatyczne", Modifier.fillMaxWidth()) { change(IslandFit()) }
    }
}
