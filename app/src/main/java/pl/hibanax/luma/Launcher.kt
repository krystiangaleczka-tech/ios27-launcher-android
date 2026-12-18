package pl.hibanax.luma

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * Battery: the shared clock moves once a minute. Only a running timer, the charging badge or an
 * open panel with live values (controls, island, timer) needs it every second. The clock widget's
 * second hand redraws on its own. Its own scope: switching speed recomposes nothing else.
 */
@Composable
private fun HomeActivity.Clock() {
    val live =
        listOf(Screen.Tools, Screen.ToolDetails, Screen.Island, Screen.Timer)
    val fast by remember {
        derivedStateOf {
            state.remaining(time) > 0L || device.chargingUntil > time || layer?.screen in live
        }
    }
    LaunchedEffect(this, fast) {
        // Slowing down needs no fresh tick: one now would recompose the desktop in the middle of
        // the closing panel's slide.
        var skip = !fast
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                if (skip) skip = false else tick(audio = fast)
                val now = System.currentTimeMillis()
                delay(if (fast) 1000L - now % 1000L else 60_000L - now % 60_000L)
            }
        }
    }
}

@Composable
fun HomeActivity.Launcher() {
    val profile = state.profile
    val style = look
    val paper = if (rescue) Paper() else profile.pairing.home
    val dark = style.theme.dark()
    val scheme =
        if (dark) darkColorScheme(primary = Sky) else lightColorScheme(primary = Color(0xff6042c5))
    Clock()
    val lift = remember { Lift() }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalLift provides lift) {
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .background(Color(0xff1a1933))
                .pointerInput(lift) {
                    // Follows a lifted icon above everything: overlays may close under the finger.
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            if (lift.tile == null) continue
                            e.changes.forEach { it.consume() }
                            val c = e.changes.firstOrNull { it.pressed }
                            if (c != null) lift.point = c.position
                            else {
                                lift.tile = null
                                lift.dropped++
                            }
                        }
                    }
                }
        ) {
            val size = IntSize(constraints.maxWidth, constraints.maxHeight)
            val image by
                produceState<Backdrop?>(null, paper, size) {
                    value =
                        withContext(Dispatchers.Default) {
                            runCatching {
                                Pictures.render(this@Launcher, paper, size.width, size.height)
                            }
                                .getOrElse {
                                    Pictures.render(this@Launcher, Paper(), size.width, size.height)
                                }
                        }
                }
            image?.let {
                Image(
                    it.image.asImageBitmap(),
                    null,
                    Modifier.fillMaxSize().testTag("paper-" + it.source),
                    contentScale = ContentScale.FillBounds,
                )
            }
            Box(
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(.14f),
                                Color.Transparent,
                                Color.Black.copy(.14f),
                            )
                        )
                    )
            )
            CompositionLocalProvider(
                LocalLook provides style,
                LocalIconTime provides remember { { time } },
                LocalDisplay provides size,
                LocalBackdrop provides image,
                LocalDim provides dark,
                LocalContentColor provides White,
                LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = sans),
            ) {
                if (welcome) Welcome()
                else {
                    val current = layer
                    val overlay = current?.screen
                    // Notifications and controls are pulled down over the desktop. One value, 0
                    // hidden to 1 shown, moves the panel and sets the desktop blur and the frosted
                    // backdrop, so the icons sharpen while the panel slides away, with no wait.
                    val sliding = listOf(Screen.Tools, Screen.Alerts)
                    val reveal = remember { Animatable(0f) }
                    val fling = remember { floatArrayOf(0f) }
                    val last = remember { arrayOfNulls<Layer>(1) }
                    if (current != null) last[0] = current
                    val visible by remember { derivedStateOf { reveal.value > .001f } }
                    val panel =
                        current?.takeIf { it.screen in sliding }
                            ?: last[0]?.takeIf { current == null && it.screen in sliding && visible }
                    LaunchedEffect(current) {
                        when {
                            current?.screen in sliding ->
                                if (style.still) reveal.snapTo(1f)
                                else reveal.animateTo(1f, spring(dampingRatio = .84f, stiffness = 230f))
                            current == null && last[0]?.screen in sliding && !style.still -> {
                                var v = fling[0]
                                fling[0] = 0f
                                // Finish the slide even if something interrupts it.
                                while (isActive && reveal.value > .001f) {
                                    try {
                                        reveal.animateTo(
                                            0f,
                                            spring(
                                                dampingRatio = 1f,
                                                stiffness = if (v < 0f) 300f else 420f,
                                            ),
                                            initialVelocity = v,
                                        )
                                    } catch (e: CancellationException) {
                                        if (!isActive) throw e
                                    }
                                    v = 0f
                                }
                            }
                            else -> reveal.snapTo(0f)
                        }
                    }
                    val blur =
                        overlay != null &&
                            overlay !in sliding &&
                            overlay !in
                                listOf(
                                    Screen.Look,
                                    Screen.Glass,
                                    Screen.PickColor,
                                    Screen.Editor,
                                    Screen.IslandFit,
                                    Screen.Menu,
                                )
                    val radius = with(LocalDensity.current) { 13.dp.toPx() }
                    Box(
                        Modifier.fillMaxSize()
                            .then(if (blur && !style.solid) Modifier.blur(13.dp) else Modifier)
                            .then(
                                if (panel != null && !style.solid)
                                    Modifier.graphicsLayer {
                                        // A faint blur over the full screen costs the GPU the
                                        // most (no downscaling), so the radius eases out slowly
                                        // and stops as the panel's last tenth leaves.
                                        val v = reveal.value.coerceIn(0f, 1f)
                                        val r = radius * sqrt(v)
                                        renderEffect =
                                            if (v < .08f) null else BlurEffect(r, r, TileMode.Clamp)
                                    }
                                else Modifier
                            )
                            .then(
                                if (overlay != null) Modifier.clearAndSetSemantics {} else Modifier
                            )
                    ) {
                        Desktop()
                    }
                    if (current != null) {
                        // Keep empty space between panel controls from passing taps to the grid.
                        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitCancellation() })
                        BackHandler { back() }
                    }
                    if ((blur || panel != null) && image != null) {
                        val tools = (panel ?: current)?.screen.let { it == Screen.Tools || it == Screen.ToolDetails }
                        Image(
                            image!!.frostedImage,
                            null,
                            Modifier.fillMaxSize().graphicsLayer {
                                alpha =
                                    (if (tools) .94f else .62f) *
                                        if (panel != null) reveal.value.coerceIn(0f, 1f) else 1f
                            },
                            contentScale = ContentScale.FillBounds,
                        )
                    }
                    if (panel != null) {
                        val tint = if (panel.screen == Screen.Tools) .16f else .1f
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                alpha = reveal.value.coerceIn(0f, 1f)
                            }
                                .background(Color.Black.copy(tint))
                        )
                        key(panel) {
                            val scope = rememberCoroutineScope()
                            Box(
                                Modifier.fillMaxSize()
                                    // Once closed it only slides away: a touch on it must not
                                    // stop the slide and leave it stuck over the desktop.
                                    .pointerInput(current != null) {
                                        if (current != null)
                                            swipeAway(reveal, scope) { velocity ->
                                                fling[0] = velocity
                                                back()
                                            }
                                    }
                                    .graphicsLayer {
                                        val v = reveal.value
                                        // Above the rest position a pull resists like a rubber band.
                                        translationY =
                                            if (v <= 1f) (v - 1f) * size.height
                                            else (v - 1f) * size.height * .18f
                                    }
                            ) {
                                Overlay(panel)
                            }
                        }
                    } else if (current != null) {
                        key(current) {
                            val enter = remember { Animatable(if (style.still) 1f else 0f) }
                            LaunchedEffect(Unit) {
                                enter.animateTo(1f, tween(185, easing = LinearOutSlowInEasing))
                            }
                            Box(
                                Modifier.fillMaxSize().graphicsLayer {
                                    val progress = enter.value
                                    alpha = progress
                                    val startTop =
                                        current.screen in listOf(Screen.Island, Screen.Editor)
                                    translationY =
                                        (1f - progress) *
                                            if (startTop) -60.dp.toPx() else 24.dp.toPx()
                                    scaleX = .975f + .025f * progress
                                    scaleY = scaleX
                                }
                            ) {
                                Overlay(current)
                            }
                        }
                    }
                }
            }
        }
    }
}
    }

/**
 * An icon picked up by a long hold, on the desktop or in a folder. The launcher's root follows the
 * finger from then on, so closing the menu or the folder does not lose the gesture; the desktop
 * pages turn it into their drag and drop.
 */
@Stable
class Lift {
    var tile by mutableStateOf<Tile?>(null)
    var point by mutableStateOf(Offset.Zero)
    var dropped by mutableIntStateOf(0)

    fun start(t: Tile, at: Offset) {
        point = at
        tile = t
    }
}

val LocalLift = staticCompositionLocalOf<Lift?> { null }

/**
 * A press held past the long-press time and then moved lifts the item: [onLift] gets the finger in
 * window coordinates. Held still for 2 s, [onStill] runs (the desktop enters edit mode). Let go
 * after a hold without moving, [onRelease] runs.
 */
fun Modifier.liftOnHold(
    coords: () -> androidx.compose.ui.layout.LayoutCoordinates?,
    enabled: () -> Boolean,
    onStill: () -> Unit,
    onRelease: (() -> Unit)? = null,
    onLift: (Offset) -> Unit,
) =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!enabled()) return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            val press = viewConfiguration.longPressTimeoutMillis
            var waited = 0L
            var still = false
            while (true) {
                val held = waited >= press
                val limit = if (!held) press else if (!still) 2000L else -1L
                // Read before the clickable: after its long press it consumes every move.
                val e =
                    if (limit < 0) awaitPointerEvent(PointerEventPass.Initial)
                    else
                        withTimeoutOrNull(maxOf(1L, limit - waited)) {
                            awaitPointerEvent(PointerEventPass.Initial)
                        }
                if (e == null) {
                    waited = limit
                    if (waited >= 2000L && !still) {
                        still = true
                        onStill()
                    }
                    continue
                }
                val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (!c.pressed) {
                    if (maxOf(waited, c.uptimeMillis - down.uptimeMillis) >= press) onRelease?.invoke()
                    return@awaitEachGesture
                }
                if (c.isConsumed) return@awaitEachGesture
                waited = maxOf(waited, c.uptimeMillis - down.uptimeMillis)
                if ((c.position - down.position).getDistance() <= slop) continue
                // Moved before the hold: an ordinary scroll or swipe.
                if (waited < press) return@awaitEachGesture
                val at = coords()?.takeIf { it.isAttached } ?: return@awaitEachGesture
                c.consume()
                onLift(at.localToWindow(c.position))
                return@awaitEachGesture
            }
        }
    }

/** False while a pager page is entirely off screen: its clocks stop ticking. */
val LocalOnScreen = compositionLocalOf { true }

/**
 * Follows a swipe up that no control inside the panel took (sliders, lists, cards). [reveal] is 1
 * with the panel down. A long or fast swipe closes it, carrying the finger's speed; a short one
 * springs it back.
 */
private suspend fun PointerInputScope.swipeAway(
    reveal: Animatable<Float, AnimationVector1D>,
    scope: CoroutineScope,
    onClose: (velocity: Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        val slop = viewConfiguration.touchSlop
        val height = size.height.toFloat().coerceAtLeast(1f)
        var dragging = false
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Final)
            val c = e.changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPosition(c.uptimeMillis, c.position)
            val d = c.position - down.position
            if (!dragging) {
                if (!c.pressed || c.isConsumed) break
                if (abs(d.x) > slop && abs(d.x) > abs(d.y)) break
                if (d.y < -slop) dragging = true else continue
            }
            val velocity = tracker.calculateVelocity().y / height
            if (!c.pressed) {
                if (reveal.value < 1f - 72.dp.toPx() / height || velocity < -.9f)
                    onClose(minOf(velocity, -1.2f))
                else
                    scope.launch {
                        reveal.animateTo(
                            1f,
                            spring(dampingRatio = .72f, stiffness = 340f),
                            initialVelocity = velocity,
                        )
                    }
                break
            }
            c.consume()
            scope.launch { reveal.snapTo(1f + (d.y + slop) / height) }
        }
    }
}

@Composable
private fun HomeActivity.Overlay(p: Layer) {
    when (p.screen) {
        Screen.Settings -> SettingsSheet()
        Screen.Editor -> EditMenu()
        Screen.Pages -> Pages()
        Screen.Look,
        Screen.Glass -> Appearance(p.screen == Screen.Look)
        Screen.Wallpapers -> WallpaperSheet()
        Screen.PickColor -> Eyedropper()
        Screen.Folder -> Folder(p.key)
        Screen.Menu -> TileMenu(p)
        Screen.Search,
        Screen.LibraryList -> Search(p.screen == Screen.LibraryList)
        Screen.Category -> Category(p.key)
        Screen.Gallery,
        Screen.WidgetSize -> WidgetGallery(p)
        Screen.Tools,
        Screen.ToolDetails,
        Screen.ToolGallery -> Tools(p)
        Screen.Profiles,
        Screen.EditProfile -> Profiles(p)
        Screen.Alerts,
        Screen.Sources -> Notifications(p)
        Screen.Island,
        Screen.Timer -> Activities(p)
        Screen.ConfirmImport -> ConfirmImport()
        Screen.Icons -> IconsReport()
        Screen.PickIcon -> PickIcon(p.key)
        Screen.Stack -> StackEditor(p.key)
        Screen.Remove -> RemoveTile(p.key)
        Screen.IslandFit -> IslandFitSheet()
        Screen.Arrange -> ArrangeSheet()
    }
}

private data class Moving(val tile: Tile, val point: Offset, val start: Int, val anchor: Int)

/** A cell under the finger; [center] when over the middle of it (a folder, not a shift). */
private data class Target(val page: String, val slot: Int, val center: Boolean = false)

/** Where a held icon stands among the others, and the icon it would make a folder with. */
private data class Intent(val room: Layout, val join: String? = null)

@Composable
private fun HomeActivity.Desktop() {
    val pages = state.visible
    // Keep the pager's page count, keys and content on a single snapshot. Adding a
    // page (resize, restore) otherwise lets an old key lambda see the new count.
    key(pages) { DesktopPages(pages) }
}

@Composable
private fun HomeActivity.DesktopPages(pages: List<String>) {
    val pager =
        rememberPagerState(initialPage = pages.indexOf(state.current) + 1) { pages.size + 2 }
    val scope = rememberCoroutineScope()
    var move by remember { mutableStateOf<Moving?>(null) }
    var grid by remember { mutableStateOf(Rect.Zero) }
    var dock by remember { mutableStateOf(Rect.Zero) }
    // While an icon is held: the arrangement it made room in, kept until the finger rests on
    // another cell (so the icons never flick back while it moves within one), and the icon it
    // would make or fill a folder with.
    var shown by remember { mutableStateOf<Layout?>(null) }
    var join by remember { mutableStateOf<String?>(null) }
    val page = pages.getOrNull(pager.currentPage - 1)
    val stop = {
        val old = move
        move = null
        shown = null
        join = null
        if (old != null) scope.launch { pager.scrollToPage(old.start) }
    }
    BackHandler(enabled = layer == null) {
        when {
            move != null -> stop()
            editing -> editing = false
            page == null -> scope.launch { pager.scrollToPage(pages.indexOf(state.current) + 1) }
            !isHome -> moveTaskToBack(true)
            else -> scope.launch { pager.scrollToPage(1) }
        }
    }
    LaunchedEffect(navigation, pages) {
        pager.scrollToPage(pages.indexOf(state.current) + 1)
        snapshotFlow { pager.settledPage }
            .collect { n ->
                if (move == null && !editing) pages.getOrNull(n - 1)?.let { save(state.select(it)) }
            }
    }
    val drag = move
    // Held near a side of the screen, a dragged icon turns the page. The band is wide enough to
    // reach without touching the system back gesture at the very edge.
    val screenWidth = LocalDisplay.current.width
    val edge =
        when {
            drag == null -> 0
            drag.point.x < screenWidth * .11f -> -1
            drag.point.x > screenWidth * .89f -> 1
            else -> 0
        }
    LaunchedEffect(edge, pager.currentPage) {
        if (edge != 0 && move != null) {
            delay(480)
            val new = pager.currentPage + edge
            if (new in 1..pages.size) pager.scrollToPage(new)
        }
    }
    val screen = LocalDisplay.current
    val wideScreen = screen.width > screen.height
    // Landscape (iPadOS-like): rows 1–3 of a page on the left half, rows 4–6 on the right half.
    // A page with a tile across that seam keeps the portrait 4 × 6 grid.
    fun folded(key: String) =
        wideScreen && state.tiles.none { it.page == key && it.row < 3 && it.row + it.h > 3 }
    fun hit(p: Offset): Target? {
        val bar = dock.contains(p)
        if (pager.currentPage !in 1..pages.size) return null
        val frame = if (bar) dock else grid
        if (!frame.contains(p) || frame.width <= 0f) return null
        val fold = !bar && folded(pages[pager.currentPage - 1])
        val cols = if (fold) 8 else 4
        val rows = if (fold) 3 else 6
        val fx = (p.x - frame.left) / frame.width * cols
        val fy = if (bar) .5f else (p.y - frame.top) / frame.height * rows
        val vx = fx.toInt().coerceIn(0, cols - 1)
        val vy = fy.toInt().coerceIn(0, rows - 1)
        val center = abs(fx - vx - .5f) < .27f && abs(fy - vy - .5f) < .3f
        val x = vx % 4
        val y = vy + 3 * (vx / 4)
        val anchor = move?.anchor ?: 0
        if (x < anchor % 4 || y < anchor / 4) return null
        return Target(if (bar) DOCK else pages[pager.currentPage - 1], y * 4 + x - anchor, center)
    }
    fun small(t: Tile) = t.w == 1 && t.h == 1 && t.apps.isNotEmpty()
    // Read against what is on screen: over the middle of an icon an app joins it in a folder,
    // elsewhere on an icon the icons make room, over its own place or a widget nothing changes.
    fun intent(d: Moving): Intent? {
        if (!small(d.tile)) return null
        val base = shown ?: state
        val t = hit(d.point) ?: return Intent(base)
        val there =
            base.tiles.find {
                it.page == t.page &&
                    t.slot % 4 in it.column until it.column + it.w &&
                    t.slot / 4 in it.row until it.row + it.h
            }
        fun room(): Intent {
            val r = state.place(d.tile.id, t.page, t.slot)
            return Intent(if (r === state) base else r)
        }
        return when {
            there == null -> room()
            there.id == d.tile.id || !small(there) -> Intent(base)
            t.center && t.page != DOCK && d.tile.isApp -> Intent(base, there.id)
            else -> room()
        }
    }
    // The icons move once the finger rests a moment, as on iOS, not while it passes over them.
    LaunchedEffect(drag != null) {
        if (move == null) return@LaunchedEffect
        snapshotFlow { move?.let { intent(it) } }
            .distinctUntilChanged()
            .collectLatest { i ->
                if (i == null || i.room == (shown ?: state) && i.join == join) return@collectLatest
                delay(if (i.join != null) 260 else 180)
                shown = i.room.takeIf { it != state }
                join = i.join
            }
    }
    fun finish() {
        val old = move ?: return
        // Released: where the finger is now, whether or not the icons had moved yet.
        val result =
            if (!small(old.tile))
                hit(old.point)?.let { state.drop(old.tile.id, it.page, it.slot) }
                    ?: state
            else {
                val i = intent(old) ?: Intent(shown ?: state)
                val with = i.join?.let { id -> i.room.tiles.find { it.id == id } }
                if (with != null) i.room.drop(old.tile.id, with.page, with.slot) else i.room
            }
        shown = null
        join = null
        if (result == state) stop()
        else {
            move = null
            save(result.select(pages.getOrNull(pager.currentPage - 1) ?: state.current))
        }
    }
    // An icon lifted by a long hold (here or from a folder) becomes this page's drag.
    val lift = LocalLift.current
    if (lift != null) {
        LaunchedEffect(lift.tile) {
            val t = lift.tile ?: return@LaunchedEffect
            val at = hit(lift.point)
            val anchor = if (at != null && at.page == t.page) (at.slot - t.slot).coerceAtLeast(0) else 0
            move = Moving(t, lift.point, pager.currentPage, anchor)
            snapshotFlow { lift.point }.collect { p -> move = move?.copy(point = p) }
        }
        val drops = lift.dropped
        LaunchedEffect(drops) { if (drops > 0) finish() }
    }
    val density = LocalDensity.current
    // System bars and the camera cut-out, without the keyboard: the search keyboard must not
    // re-lay the desktop out on every frame while it slides in under the blurred overlay.
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val frameTop = bars.getTop(density)
    val frameLeft = WindowInsets.systemGestures.getLeft(density, LayoutDirection.Ltr)
    val frameRight = WindowInsets.systemGestures.getRight(density, LayoutDirection.Ltr)
    // Up: search on grid pages. Down: notifications on the left 30%, controls elsewhere.
    fun pull(down: Boolean, x: Float, width: Int): Screen? =
        when {
            !down -> if (pager.currentPage in 1..pages.size) Screen.Search else null
            x < width * .3f -> Screen.Alerts
            else -> Screen.Tools
        }
    val surface =
        Modifier.fillMaxSize()
            .pointerInput(editing, pages) {
                // While pages are still settling the pager takes any touch at once as a drag, so
                // a pull down would wait for it to stop. Here the gesture is read before the
                // pager sees it: a mostly vertical move opens the panel and the pages settle
                // underneath.
                if (editing) return@pointerInput
                awaitEachGesture {
                    val start =
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!pager.isScrollInProgress || layer != null) return@awaitEachGesture
                    val p = start.position
                    if (p.y < frameTop || p.x < frameLeft || p.x > size.width - frameRight)
                        return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    val reach = 36.dp.toPx()
                    var claimed = false
                    while (true) {
                        val c =
                            awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull {
                                it.id == start.id
                            } ?: break
                        if (!c.pressed) break
                        if (claimed) {
                            c.consume()
                            continue
                        }
                        val d = c.position - p
                        if (abs(d.x) > slop * 2 && abs(d.x) > abs(d.y) * 1.2f) break
                        if (abs(d.y) > reach && abs(d.y) > abs(d.x)) {
                            val which = pull(d.y > 0, p.x, size.width) ?: break
                            c.consume()
                            claimed = true
                            open(which)
                        }
                    }
                }
            }
            .pointerInput(editing, pages, screen) {
            if (editing) {
                detectDragGestures(
                    onDragStart = { point ->
                        val target = hit(point)
                        val from =
                            state.tiles.find {
                                target != null &&
                                    it.page == target.page &&
                                    target.slot % 4 in it.column until it.column + it.w &&
                                    target.slot / 4 in it.row until it.row + it.h
                            }
                        if (from != null)
                            move = Moving(from, point, pager.currentPage, target!!.slot - from.slot)
                    },
                    onDragCancel = { stop() },
                    onDragEnd = { finish() },
                ) { e, _ ->
                    if (move != null) {
                        e.consume()
                        move = move?.copy(point = e.position)
                    }
                }
            } else {
                // Wait for children (notably vertical widget stacks) to claim their gesture first.
                awaitEachGesture {
                    val start = awaitFirstDown(requireUnconsumed = false)
                    val p = start.position
                    if (p.y < frameTop || p.x < frameLeft || p.x > size.width - frameRight)
                        return@awaitEachGesture
                    val reach = 36.dp.toPx()
                    while (true) {
                        val c =
                            awaitPointerEvent().changes.firstOrNull { it.id == start.id } ?: break
                        if (!c.pressed || c.isConsumed) break
                        val delta = c.position - p
                        if (
                            abs(delta.x) > viewConfiguration.touchSlop &&
                                abs(delta.x) >= abs(delta.y)
                        )
                            break
                        if (abs(delta.y) > reach && !pager.isScrollInProgress && layer == null) {
                            val which = pull(delta.y > 0, p.x, size.width)
                            if (which != null) {
                                c.consume()
                                open(which)
                            }
                            break
                        }
                    }
                }
            }
        }
    Box(surface, contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(
            Modifier.windowInsetsPadding(
                    bars.only(WindowInsetsSides.Horizontal)
                )
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val safeTop = with(density) { bars.getTop(this).toDp() }
            val safeBottom = with(density) { bars.getBottom(this).toDp() }
            val m = homeMetrics(maxWidth, maxHeight, safeTop, safeBottom, look.large)
            val w = m.width
            val icon = m.icon
            val fullHeight = maxHeight
            val gs = if (m.landscape) m.gridWidth else minOf(w * .927f, maxWidth)
            // A held widget shows the cell it would go to; a held icon moves the others instead.
            val target = drag?.takeIf { !small(it.tile) }?.let { hit(it.point) }
            val items = (shown ?: state).tiles
            val joining = join?.let { id -> items.find { it.id == id } }
            fun held(t: Tile?) =
                if (drag == null || t == null || drag.tile.id != t.id) 1f
                else if (small(drag.tile)) 0f
                else .2f
            // Editing: the grid shrinks from its bottom edge so the Edit and Done buttons above
            // never cover the first row of icons or widgets.
            val clear = safeTop + 52.dp + 6.dp
            val gridHeight = m.gridBottom - m.gridTop
            val squeeze by
                animateFloatAsState(
                    if (editing && clear > m.gridTop && gridHeight > 0.dp)
                        ((m.gridBottom - clear) / gridHeight).coerceIn(.7f, 1f)
                    else 1f,
                    spring(dampingRatio = .86f, stiffness = 380f),
                    label = "Edycja",
                )
            // The pager takes a gesture only after twice the usual sideways move, so a pull down
            // that drifts a little to the side still opens notifications or controls. Pages
            // get the usual configuration back for their own taps and scrolls.
            val config = LocalViewConfiguration.current
            val wide =
                remember(config) {
                    object : ViewConfiguration by config {
                        override val touchSlop = config.touchSlop * 2f
                    }
                }
            CompositionLocalProvider(LocalViewConfiguration provides wide) {
            HorizontalPager(
                pager,
                Modifier.fillMaxSize(),
                // Neighbouring pages are built before the swipe reaches them, not during it.
                beyondViewportPageCount = 1,
                userScrollEnabled = !editing,
                key = { n ->
                    when (n) {
                        0 -> TODAY
                        pages.size + 1 -> "library"
                        else -> "grid-" + pages[n - 1]
                    }
                },
            ) { n ->
                // Pages kept ready off screen stay hidden from TalkBack until they are shown.
                val hidden by remember { derivedStateOf { pager.settledPage != n } }
                // Off-screen pages stop their clocks, so nothing redraws while out of sight.
                val onScreen by remember {
                    derivedStateOf {
                        abs(pager.currentPage - n + pager.currentPageOffsetFraction) < 1f
                    }
                }
                CompositionLocalProvider(
                    LocalOnScreen provides onScreen,
                    LocalViewConfiguration provides config,
                ) {
                Box(
                    Modifier.fillMaxSize()
                        .then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier)
                ) {
                when (n) {
                    0 -> Box(Modifier.fillMaxSize().padding(bottom = safeBottom)) { Today(w, m.gridTop) }
                    pages.size + 1 ->
                        Box(Modifier.fillMaxSize().padding(bottom = safeBottom)) {
                            Library(w, m.gridTop - 6.dp)
                        }
                    else -> {
                        val key = pages[n - 1]
                        Box(
                            // Long press anywhere on the page, above or below the icons too.
                            Modifier.fillMaxSize()
                                .combinedClickable(
                                    interactionSource = null,
                                    indication = null,
                                    onClick = { editing = false },
                                    onLongClick = { editing = true },
                                )
                                .padding(top = m.gridTop, bottom = fullHeight - m.gridBottom),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            val fold = folded(key)
                            BoxWithConstraints(
                                Modifier.width(if (m.landscape && !fold) minOf(gs, w) else gs)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        scaleX = squeeze
                                        scaleY = squeeze
                                        transformOrigin = TransformOrigin(.5f, 1f)
                                    }
                                    .onGloballyPositioned {
                                        if (pager.currentPage == n) grid = it.boundsInRoot()
                                    }
                            ) {
                                val cw = maxWidth / if (fold) 8 else 4
                                val ch = maxHeight / if (fold) 3 else 6
                                val art = minOf(icon, ch - if (look.large) 3.dp else 18.dp)
                                // Logical 4 × 6 cell to its place on screen.
                                fun at(column: Int, row: Int) =
                                    if (fold) DpOffset(cw * (column + 4 * (row / 3)), ch * (row % 3))
                                    else DpOffset(cw * column, ch * row)
                                val mark =
                                    target?.takeIf { it.page == key }?.slot
                                        ?: joining?.takeIf { it.page == key }?.slot
                                if (mark != null) {
                                    val o = at(mark % 4, mark / 4)
                                    Box(
                                        Modifier.offset(o.x, o.y)
                                            .size(cw, ch)
                                            .padding(5.dp)
                                            .background(White.copy(.25f), RoundedCornerShape(18.dp))
                                    )
                                }
                                items
                                    .filter { it.page == key }
                                    .forEach { tile ->
                                        key(tile.id) {
                                            val o = at(tile.column, tile.row)
                                            // Icons glide to the places a held icon makes.
                                            val ox by animateDpAsState(o.x, spring(.82f, 520f), label = "x")
                                            val oy by animateDpAsState(o.y, spring(.82f, 520f), label = "y")
                                            // The icon a held app would join grows a little.
                                            val grow by
                                                animateFloatAsState(
                                                    if (join == tile.id) 1.1f else 1f,
                                                    spring(.7f, 600f),
                                                    label = "Folder",
                                                )
                                            Box(
                                                Modifier.offset { IntOffset(ox.roundToPx(), oy.roundToPx()) }
                                                    .size(cw * tile.w, ch * tile.h)
                                                    .graphicsLayer {
                                                        scaleX = grow
                                                        scaleY = grow
                                                    }
                                                    .alpha(held(tile))
                                            ) {
                                                TileView(
                                                    tile,
                                                    art,
                                                    maxWidth = cw * tile.w,
                                                    maxHeight = ch * tile.h,
                                                )
                                            }
                                        }
                                    }
                            }
                        }
                    }
                }
                }
                }
            }
            }
            // Read while drawing only, so a page swipe does not recompose the whole desktop.
            fun fade() =
                minOf(
                        pager.currentPage + pager.currentPageOffsetFraction,
                        pages.size + 1 - pager.currentPage - pager.currentPageOffsetFraction,
                    )
                    .coerceIn(0f, 1f)
            val shown by remember(pages) { derivedStateOf { fade() > .01f } }
            val scrolling by remember { derivedStateOf { pager.isScrollInProgress } }
            // Page dots while swiping; the search label returns 2 s after the pages settle.
            var dots by remember { mutableStateOf(false) }
            LaunchedEffect(scrolling) {
                if (scrolling) dots = true
                else if (dots) {
                    delay(2000)
                    dots = false
                }
            }
            if (shown) {
                // A 48 dp touch target around the small R01 search pill.
                Box(
                    Modifier.offset(y = m.searchTop + m.searchHeight / 2 - 24.dp)
                        .height(48.dp)
                        .widthIn(min = 88.dp)
                        .graphicsLayer { alpha = fade() }
                        .clickable { open(if (editing) Screen.Pages else Screen.Search) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.height(m.searchHeight)
                            .widthIn(min = w * .2f)
                            .glass(CircleShape, .02f, dark = false)
                            .animateContentSize(if (look.still) snap() else tween(320))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            editing || dots,
                            transitionSpec = {
                                if (look.still) EnterTransition.None togetherWith ExitTransition.None
                                else
                                    fadeIn(tween(420, delayMillis = 90)) togetherWith
                                        fadeOut(tween(200))
                            },
                            contentAlignment = Alignment.Center,
                            label = "Szukaj",
                        ) { pagesMode ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement =
                                    Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                            ) {
                                if (pagesMode) {
                                    repeat(pages.size.coerceAtMost(12)) { i ->
                                        Box(
                                            Modifier.size(7.dp)
                                                .background(
                                                    White.copy(
                                                        if (pager.currentPage == i + 1) 1f else .4f
                                                    ),
                                                    CircleShape,
                                                )
                                        )
                                    }
                                    if (editing) Text("Strony", fontSize = 13.sp)
                                } else {
                                    Icon(
                                        Icons.Rounded.Search,
                                        null,
                                        Modifier.size(14.dp),
                                        tint = White.copy(.86f),
                                    )
                                    Text(
                                        "Szukaj",
                                        color = White.copy(.86f),
                                        fontSize = 13.sp,
                                        style = captionStyle.copy(shadow = null),
                                    )
                                }
                            }
                        }
                    }
                }
                Box(
                    Modifier.offset(y = m.dockTop)
                        .width(w * .942f)
                        .height(m.dockHeight)
                        .graphicsLayer { alpha = fade() }
                        .glass(RoundedCornerShape(39), strength = .1f, dark = false, depth = 6.dp)
                        .combinedClickable(
                            onClick = { editing = false },
                            onLongClick = { editing = true },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.fillMaxHeight().width(w * .88f).onGloballyPositioned {
                            dock = it.boundsInRoot()
                        }
                    ) {
                        repeat(4) { slot ->
                            val item = items.find { it.page == DOCK && it.slot == slot }
                            Box(
                                Modifier.weight(1f)
                                    .fillMaxHeight()
                                    .alpha(held(item)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (target == Target(DOCK, slot))
                                    Box(
                                        Modifier.size(icon)
                                            .background(White.copy(.36f), RoundedCornerShape(23))
                                    )
                                if (item != null)
                                    TileView(
                                        item,
                                        minOf(icon, m.dockHeight - 6.dp),
                                        w * .22f,
                                        m.dockHeight,
                                    )
                            }
                        }
                    }
                }
            }
            // Edit and Done fade in and out with the edit mode.
            AnimatedVisibility(
                editing,
                Modifier.offset(y = safeTop),
                enter = fadeIn(tween(220)) + scaleIn(tween(260), initialScale = .9f),
                exit = fadeOut(tween(200)) + scaleOut(tween(220), targetScale = .9f),
            ) {
                Header(Modifier.width(w).height(52.dp), page, edit = true)
            }
            if (rescue && !editing)
                Header(Modifier.offset(y = safeTop).width(w).height(52.dp), page, edit = false)
            if (!editing && !rescue) Corners(safeTop, (m.gridTop - safeTop).coerceAtMost(48.dp))
            if (loading && entries.isEmpty())
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = White)
        }
        if (drag != null)
            Box(
                // From the window's corner, under the finger (the surface centres its children).
                Modifier.align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            drag.point.x.toInt() - 34.dp.roundToPx(),
                            drag.point.y.toInt() - 44.dp.roundToPx(),
                        )
                    }
                    .size(68.dp)
                    .graphicsLayer {
                        scaleX = 1.07f
                        scaleY = 1.07f
                    }
            ) {
                TileArt(drag.tile, 68.dp)
            }
    }
}

/**
 * Accessible second path to the panels (plan p. 33). The R01 frame shows no buttons here, so the
 * targets stay invisible below the status bar and keep their names for TalkBack.
 */
@Composable
private fun HomeActivity.Corners(top: Dp, height: Dp) {
    if (height < 24.dp) return
    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier.offset(y = top)
                .size(64.dp, height)
                .clickable(role = Role.Button) { open(Screen.Alerts) }
                .semantics { contentDescription = "Powiadomienia" }
        )
        Box(
            Modifier.align(Alignment.TopEnd)
                .offset(y = top)
                .size(64.dp, height)
                .clickable(role = Role.Button) { open(Screen.Tools) }
                .semantics { contentDescription = "Narzędzia" }
        )
    }
}

@Composable
private fun HomeActivity.Header(modifier: Modifier, page: String?, edit: Boolean) {
    Row(
        modifier.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (edit) {
            Pill("Edytuj") { open(Screen.Editor, page ?: TODAY) }
            Round(Icons.Rounded.Check, "Gotowe") {
                editing = false
                if (page != null) save(state.select(page))
            }
        } else {
            Pill("Tryb bezpieczny") { open(Screen.Settings) }
            Pill("Wznów") {
                rescue = false
                runCatching { host.startListening() }
            }
        }
    }
}

/** Vertical layout of the home screen in dp, measured from the top of the window. */
internal data class HomeMetrics(
    val width: Dp,
    val gridTop: Dp,
    val gridBottom: Dp,
    val searchTop: Dp,
    val searchHeight: Dp,
    val dockTop: Dp,
    val dockHeight: Dp,
    val icon: Dp,
    /** Landscape: the grid spans [gridWidth] as 8 columns × 3 rows (iPadOS-like). */
    val landscape: Boolean = false,
    val gridWidth: Dp = width,
) {
    val row: Dp
        get() = (gridBottom - gridTop) / if (landscape) 3 else 6
}

/** The grid sits this much above the R01 position, where the screen had spare room. */
internal val LIFT = 14.dp

/**
 * Proportions of reference frame R01 (plan v2, p. 4–5): six rows end at 78.9%, the search pill
 * starts at 80.1% and the dock covers 85.8–98.6%. The grid starts [LIFT] above the 9.3% of R01 and
 * keeps the R01 row pitch. Widths follow the screen width. System bars only push the grid and the
 * dock inwards.
 */
internal fun homeMetrics(
    maxWidth: Dp,
    maxHeight: Dp,
    safeTop: Dp,
    safeBottom: Dp,
    large: Boolean,
): HomeMetrics {
    val h = maxHeight
    if (maxWidth > maxHeight) return landscapeMetrics(maxWidth, h, safeTop, safeBottom, large)
    val w = minOf(maxWidth, h * .59f).coerceAtLeast(minOf(265.dp, maxWidth))
    val base = maxOf(h * .093f, safeTop + 10.dp)
    val dockHeight = minOf(h * .128f, w * .29f).coerceAtLeast(50.dp)
    val dockTop = h - maxOf(h * .014f, safeBottom + 4.dp) - dockHeight
    val searchHeight = (h * .036f).coerceAtLeast(28.dp)
    val searchTop = dockTop - h * .021f - searchHeight
    val row = (maxOf(searchTop - h * .012f, base + 156.dp) - base) / 6
    val gridTop = maxOf(base - LIFT, safeTop + 6.dp)
    val gridBottom = gridTop + row * 6
    val icon =
        minOf(row - if (large) 3.dp else 20.dp, w * if (large) .191f else .164f)
            .coerceAtLeast(26.dp)
    return HomeMetrics(w, gridTop, gridBottom, searchTop, searchHeight, dockTop, dockHeight, icon)
}

/** Landscape like iPadOS: a wide 8 × 3 grid, a compact dock and search pill centred below it. */
private fun landscapeMetrics(
    maxWidth: Dp,
    h: Dp,
    safeTop: Dp,
    safeBottom: Dp,
    large: Boolean,
): HomeMetrics {
    val w = minOf(maxWidth, 460.dp)
    val gridWidth = maxWidth * .92f
    val gridTop = safeTop + 6.dp
    val dockHeight = (h * .19f).coerceIn(56.dp, 84.dp)
    val dockTop = h - maxOf(safeBottom + 4.dp, 8.dp) - dockHeight
    val searchHeight = 28.dp
    val searchTop = dockTop - 6.dp - searchHeight
    val gridBottom = maxOf(searchTop - 4.dp, gridTop + 120.dp)
    val row = (gridBottom - gridTop) / 3
    val icon =
        minOf(row - if (large) 3.dp else 20.dp, gridWidth / 8 * .64f, w * .164f)
            .coerceAtLeast(26.dp)
    return HomeMetrics(
        w,
        gridTop,
        gridBottom,
        searchTop,
        searchHeight,
        dockTop,
        dockHeight,
        icon,
        landscape = true,
        gridWidth = gridWidth,
    )
}
