package pl.hibanax.luma

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

internal data class GestureBounds(val top: Int, val left: Int, val right: Int, val bottom: Int)

internal data class Pull(val screen: Screen, val amount: Float)

/** Keep the initial axis and side. Children (stacks, lists and host views) get first refusal. */
internal suspend fun PointerInputScope.pullPanels(
    edges: GestureBounds,
    canSearch: () -> Boolean,
    busy: () -> Boolean,
    preview: (Pull?) -> Unit,
    release: (Screen) -> Unit,
) {
    awaitEachGesture {
        val start = awaitFirstDown(requireUnconsumed = false)
        val p = start.position
        if (
            p.y < edges.top ||
                p.y >= size.height - edges.bottom ||
                p.x < edges.left ||
                p.x >= size.width - edges.right ||
                busy()
        )
            return@awaitEachGesture
        val top = p.y < edges.top + 72.dp.toPx()
        val target =
            when {
                top && p.x < size.width * .38f -> Screen.Alerts
                top && p.x > size.width * .62f -> Screen.Tools
                canSearch() -> Screen.Search
                else -> return@awaitEachGesture
            }
        var claimed = false
        val threshold = maxOf(54.dp.toPx(), viewConfiguration.touchSlop * 2f)
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.singleOrNull() ?: break
                if (change.id != start.id || change.isConsumed || busy()) break
                val distance = change.position - p
                if (!change.pressed) {
                    if (
                        claimed && event.type == PointerEventType.Release && distance.y >= threshold
                    ) {
                        change.consume()
                        release(target)
                    }
                    break
                }
                if (!claimed) {
                    if (distance.getDistance() <= viewConfiguration.touchSlop) continue
                    if (distance.y <= abs(distance.x)) break
                    claimed = true
                }
                change.consume()
                preview(Pull(target, (distance.y / threshold).coerceIn(0f, 1f)))
            }
        } finally {
            if (claimed) preview(null)
        }
    }
}

@Composable
internal fun PullHint(pull: Pull, safeTop: Dp, still: Boolean) {
    val (alignment, icon) =
        when (pull.screen) {
            Screen.Alerts -> Alignment.TopStart to Icons.Rounded.Notifications
            Screen.Tools -> Alignment.TopEnd to Icons.Rounded.Settings
            else -> Alignment.TopCenter to Icons.Rounded.Search
        }
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = alignment) {
        Box(
            Modifier.offset(y = safeTop + if (still) 48.dp else 12.dp + 36.dp * pull.amount)
                .size(42.dp)
                .alpha(pull.amount)
                .background(Ink.copy(.88f), CircleShape)
                .testTag("panel-pull")
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                { pull.amount },
                Modifier.fillMaxSize(),
                color = White,
                strokeWidth = 2.dp,
            )
            Icon(icon, null, Modifier.size(20.dp))
        }
    }
}

/** Show a moving window even when a profile has more than twelve pages. */
internal fun indicatorRange(page: Int, count: Int): IntRange {
    val visible = min(count, 12)
    val start = (page - visible / 2).coerceIn(1, count - visible + 1)
    return start until start + visible
}

@Composable
internal fun HomeActivity.PageHandle(
    pager: PagerState,
    count: Int,
    metrics: HomeMetrics,
    fade: Float,
    preview: (Boolean) -> Unit,
) {
    val page = pager.currentPage.coerceIn(1, count)
    var scrubbing by remember { mutableStateOf(false) }
    val edit = editing
    val enabled = !edit && count > 1
    val swipe =
        if (!enabled) Modifier
        else
            Modifier.pointerInput(count) {
                var origin = 1
                var delta = 0f
                fun end(cancel: Boolean) {
                    if (cancel) pager.requestScrollToPage(origin)
                    scrubbing = false
                    preview(false)
                }
                detectHorizontalDragGestures(
                    onDragStart = {
                        origin = pager.currentPage.coerceIn(1, count)
                        delta = 0f
                        scrubbing = true
                        preview(true)
                    },
                    onDragCancel = { end(true) },
                    onDragEnd = { end(false) },
                ) { change, dx ->
                    change.consume()
                    delta += dx
                    val destination =
                        (origin + (delta / 28.dp.toPx()).roundToInt()).coerceIn(1, count)
                    if (destination != pager.currentPage) pager.requestScrollToPage(destination)
                }
            }
    val dots = edit || scrubbing || pager.isScrollInProgress
    val ink = if (look.solid) Ink else White
    Box(
        Modifier.offset(y = metrics.searchTop + metrics.searchHeight / 2 - 24.dp)
            .height(48.dp)
            .widthIn(min = 88.dp)
            .alpha(fade)
            .testTag("page-handle")
            .then(swipe)
            .clickable(role = Role.Button) { open(if (edit) Screen.Pages else Screen.Search) }
            .semantics {
                stateDescription = "Strona $page z $count"
                if (enabled) {
                    customActions = buildList {
                        if (page > 1)
                            add(
                                CustomAccessibilityAction("Poprzednia strona") {
                                    pager.requestScrollToPage(page - 1)
                                    true
                                }
                            )
                        if (page < count)
                            add(
                                CustomAccessibilityAction("Następna strona") {
                                    pager.requestScrollToPage(page + 1)
                                    true
                                }
                            )
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(metrics.searchHeight)
                .widthIn(min = metrics.width * .2f)
                .glass(CircleShape, .02f, dark = false)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        ) {
            if (dots) {
                for (i in indicatorRange(page, count)) {
                    Box(
                        Modifier.size(7.dp)
                            .background(ink.copy(if (page == i) 1f else .4f), CircleShape)
                    )
                }
                if (edit) Text("Strony", color = ink, fontSize = 13.sp)
            } else {
                Icon(Icons.Rounded.Search, null, Modifier.size(14.dp), tint = ink)
                Text(
                    "Szukaj",
                    color = ink,
                    fontSize = 13.sp,
                    style = captionStyle.copy(shadow = null),
                )
            }
        }
    }
}
