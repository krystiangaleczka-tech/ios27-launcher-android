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
fun HomeActivity.Capsule() {
    val items = activities()
    val main = items.firstOrNull()
    val screen = LocalDisplay.current.width / LocalDensity.current.density
    val second = items.getOrNull(1)?.takeIf { screen > 365f }
    val width by
        animateDpAsState(
            (screen * if (main == null) .317f else .47f).coerceIn(95f, 245f).dp,
            animationSpec =
                if (look.still) snap() else spring(stiffness = 650f, dampingRatio = .86f),
            label = "Kapsuła",
        )
    fun expand() = open(Screen.Island, if (items.isEmpty()) "" else "active")
    Row(
        Modifier.height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        val label = if (main == null) "Ustawienia Luma" else "${main.label()}, ${summary(main)}"
        Box(
            Modifier.weight(1f, fill = false)
                .width(width)
                .height(48.dp)
                .testTag("capsule")
                .combinedClickable(
                    role = Role.Button,
                    onClick = { if (main == null) open(Screen.Settings) else visit(main) },
                    onLongClickLabel = "Rozwiń aktywności",
                    onLongClick = ::expand,
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .height(35.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .padding(horizontal = 11.dp)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (main != null) {
                    Badge(main, 21.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        summary(main),
                        Modifier.weight(1f, false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = main.accent(),
                        style = if (main == ActivityKey.Timer) figures else LocalTextStyle.current,
                        fontSize = if (main == ActivityKey.Timer) 17.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        if (second != null)
            Box(
                Modifier.size(48.dp)
                    .testTag("capsule-second")
                    .combinedClickable(
                        role = Role.Button,
                        onClick = { visit(second) },
                        onLongClickLabel = "Rozwiń aktywności",
                        onLongClick = ::expand,
                    )
                    .semantics { contentDescription = "${second.label()}, ${summary(second)}" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(37.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) {
                    Badge(second, 21.dp)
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
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(.24f))
            .pointerInput(Unit) { detectTapGestures { back() } }
            .safeDrawingPadding()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 530.dp)
                .fillMaxWidth()
                .wrapContentHeight()
                .clip(RoundedCornerShape(35.dp))
                .background(Color(0xff060608))
                .border(.7.dp, White.copy(.14f), RoundedCornerShape(35.dp))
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
                .padding(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("activities-handle"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton({ open(Screen.Settings) }) {
                    Icon(Icons.Rounded.Settings, "Ustawienia Luma", tint = White.copy(.76f))
                }
                Text(
                    "Aktywności",
                    Modifier.weight(1f),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(::back) { Icon(Icons.Rounded.Close, "Zamknij") }
            }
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
                Spacer(Modifier.height(1.dp))
            }
        }
    }
}
