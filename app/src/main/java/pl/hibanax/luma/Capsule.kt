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
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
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

/** Keep the camera clear at every animation frame, including a change of priority. */
@Composable
internal fun HomeActivity.Capsule(frame: IslandFrame, safeTop: Dp) {
    val items = activities()
    val main = items.firstOrNull()
    val second = items.getOrNull(1)?.takeIf { frame.split }
    val pill = frame.height
    val target = frame.width(main != null, second != null)
    val animated by
        animateDpAsState(
            target,
            animationSpec =
                if (look.still) snap() else spring(stiffness = 650f, dampingRatio = .86f),
            label = "Kapsuła",
        )
    val width = animated.coerceIn(frame.minimum, frame.limit(second != null))
    val reach = maxOf(pill, safeTop + 48.dp - frame.top)
    val badge = pill * .58f
    fun expand() = open(Screen.Island, if (items.isEmpty()) "" else "active")
    Row(
        Modifier.absoluteOffset(x = frame.x - width / 2, y = frame.top),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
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
                .clearAndSetSemantics {
                    contentDescription = label
                    if (main != null)
                        customActions =
                            listOf(
                                CustomAccessibilityAction("Ustawienia Luma") {
                                    open(Screen.Settings)
                                    true
                                }
                            )
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .height(pill)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .padding(horizontal = pill * .3f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (main != null) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        Badge(main, badge)
                    }
                    Spacer(Modifier.width(frame.gap))
                    val text =
                        if (main == ActivityKey.Charging) "${device.battery}%" else summary(main)
                    val timed = main == ActivityKey.Timer
                    val side = (width - frame.gap) / 2 - pill * .3f
                    val clockSize = minOf(pill.value * .46f, side.value / (text.length * .65f))
                    Text(
                        text,
                        Modifier.weight(1f).clipToBounds(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = main.accent(),
                        style = if (main == ActivityKey.Timer) figures else LocalTextStyle.current,
                        fontSize = if (timed) clockSize.coerceIn(9f, 19f).sp else 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (second != null)
            Box(
                Modifier.width(48.dp)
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
                    .clearAndSetSemantics {
                        contentDescription = "${second.label()}, ${summary(second)}"
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    Modifier.size(pill).clip(CircleShape).background(Color.Black),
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
            // The expanded capsule is black behind its cards.
            is ActivityKey.Media ->
                CompositionLocalProvider(LocalBacking provides Backing(true, 1f)) {
                    Player(compact = true)
                }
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
        Modifier.fillMaxSize().background(Color.Black.copy(.24f)).pointerInput(Unit) {
            detectTapGestures { back() }
        }
    ) {
        // R36: the black panel grows sideways and down from the island; the camera
        // zone at its top stays empty.
        val frame = islandFrame(safeTop, maxHeight)
        val startWidth =
            remember(frame) { frame.width(items.isNotEmpty(), items.size > 1 && frame.split) }
        val still = look.still
        val reveal = remember { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(still) {
            if (still) reveal.snapTo(1f)
            else reveal.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        }
        Column(
            Modifier.padding(top = (frame.top - 6.dp).coerceAtLeast(0.dp))
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                    )
                )
                .padding(horizontal = 8.dp)
                .align(Alignment.TopCenter)
                .widthIn(max = 530.dp)
                .fillMaxWidth()
                .wrapContentHeight()
                .drawWithCache {
                    val path = Path()
                    val original = minOf(startWidth.toPx(), size.width)
                    val x = size.width / 2f + (frame.x - frame.screen / 2).toPx()
                    val y = minOf(6.dp.toPx(), frame.top.toPx())
                    val height = frame.height.toPx()
                    val radius = 42.dp.toPx()
                    onDrawWithContent {
                        val t = 1f - reveal.value
                        val left = (x - original / 2) * t
                        val top = y * t
                        val right = size.width + (x + original / 2 - size.width) * t
                        val bottom = size.height + (y + height - size.height) * t
                        val curve = CornerRadius(radius + (height / 2 - radius) * t)
                        path.reset()
                        path.addRoundRect(RoundRect(Rect(left, top, right, bottom), curve))
                        clipPath(path) {
                            drawRect(Color.Black)
                            this@onDrawWithContent.drawContent()
                        }
                    }
                }
                .graphicsLayer { alpha = ((reveal.value - .40f) / .60f).coerceIn(0f, 1f) }
                .pointerInput(Unit) { detectTapGestures {} }
                .swipeUpToClose(::back)
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = maxOf(frame.height + 12.dp, safeTop - frame.top + 10.dp),
                    bottom = 4.dp,
                )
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
                    Box(Modifier.size(36.dp, 5.dp).background(White.copy(.3f), CircleShape))
                }
                IconButton(::back) {
                    Icon(Icons.Rounded.KeyboardArrowUp, "Zamknij", tint = White.copy(.8f))
                }
            }
        }
    }
}

/** Dimensions in window dp, including the non-interactive area reserved for the camera. */
internal data class IslandFrame(
    val screen: Dp,
    val x: Dp,
    val top: Dp,
    val height: Dp,
    val gap: Dp,
) {
    // At least 64 dp for each corner button and the status icons above it.
    fun limit(second: Boolean): Dp =
        (minOf(x - 64.dp, screen - x - 64.dp - if (second) 51.dp else 0.dp) * 2).coerceIn(
            1.dp,
            270.dp,
        )

    val minimum
        get() = minOf(limit(false), maxOf(95.dp, gap + height * 2))

    val split
        get() = screen > 365.dp && limit(true) >= maxOf(minimum, gap + 125.dp)

    fun width(active: Boolean, second: Boolean): Dp {
        val ratio =
            when {
                !active -> .317f
                second -> .47f
                else -> .564f
            }
        return (screen * ratio).coerceIn(minimum, limit(second))
    }
}

internal fun measureIsland(
    screen: Dp,
    height: Dp,
    safeTop: Dp,
    hole: DpRect?,
): IslandFrame {
    val middle = screen / 2
    val nominal = (height * .042f).coerceIn(24.dp, 44.dp)
    if (hole == null) {
        val cy = if (safeTop > 0.dp) safeTop / 2 else height * .035f
        val pill = ((cy - height * .012f) * 2).coerceIn(24.dp, nominal)
        return IslandFrame(screen, middle, (cy - pill / 2).coerceAtLeast(0.dp), pill, 12.dp)
    }
    val cx = (hole.left + hole.right) / 2
    val cy = (hole.top + hole.bottom) / 2
    val gap = hole.right - hole.left + 10.dp
    val pill = maxOf(nominal, hole.bottom - hole.top + 4.dp)
    // An eccentric camera, wide notch or secondary display must not move actions into
    // the clock, system indicators or screen edge. Use the row just below the status bar.
    if (
        gap > 58.dp ||
            pill > 50.dp ||
            cx !in middle - 20.dp..middle + 20.dp ||
            minOf(cx, screen - cx) - 64.dp < gap / 2 + 56.dp ||
            hole.bottom > safeTop + 6.dp
    ) {
        return IslandFrame(screen, middle, safeTop + 3.dp, minOf(nominal, 38.dp), 12.dp)
    }
    val top = (cy - pill / 2).coerceIn(0.dp, safeTop + 48.dp - pill)
    return IslandFrame(screen, cx, top, pill, gap)
}

@Composable
internal fun islandFrame(safeTop: Dp, screenHeight: Dp): IslandFrame {
    val view = LocalView.current
    val density = LocalDensity.current
    val screen = LocalDisplay.current
    val cutout = view.rootWindowInsets?.displayCutout
    return with(density) {
        // A punch hole can start a few pixels below the top edge. Side and bottom
        // cutouts in landscape must not be interpreted as a front camera at the top.
        val rect =
            cutout?.boundingRectTop?.takeUnless { it.isEmpty }
                ?: cutout?.boundingRects?.firstOrNull {
                    it.top.toDp() <= safeTop &&
                        it.bottom < screen.height / 5 &&
                        it.left > 0 &&
                        it.right < screen.width
                }
        val hole = rect?.let {
            DpRect(it.left.toDp(), it.top.toDp(), it.right.toDp(), it.bottom.toDp())
        }
        measureIsland(screen.width.toDp(), screenHeight, safeTop, hole)
    }
}
