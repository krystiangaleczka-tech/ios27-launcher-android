package pl.hibanax.luma

import androidx.activity.compose.BackHandler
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

@Composable
fun HomeActivity.Launcher() {
    val profile = state.profile
    val style = look
    val paper = if (rescue) Paper() else profile.pairing.home
    val dark = style.theme.dark()
    val scheme =
        if (dark) darkColorScheme(primary = Sky) else lightColorScheme(primary = Color(0xff6042c5))
    LaunchedEffect(this) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                tick()
                delay(1000L - System.currentTimeMillis() % 1000L)
            }
        }
    }
    MaterialTheme(colorScheme = scheme) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xff1a1933))) {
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
                    val blur =
                        overlay != null &&
                            overlay !in
                                listOf(Screen.Look, Screen.Glass, Screen.PickColor, Screen.Editor)
                    // Full-screen panels have an opaque, prefiltered backdrop. Keep the pager
                    // mounted for Back but skip drawing and blurring the obscured desktop.
                    val panel =
                        overlay == Screen.GestureZones ||
                            overlay == Screen.Alerts ||
                            overlay == Screen.Tools ||
                            overlay == Screen.ToolDetails
                    Box(
                        Modifier.fillMaxSize()
                            .then(
                                when {
                                    panel -> Modifier.drawWithContent {}
                                    blur && !style.solid -> Modifier.blur(13.dp)
                                    else -> Modifier
                                }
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
                        if (panel) {
                            val centre = overlay == Screen.Tools || overlay == Screen.ToolDetails
                            PanelBackdrop(image, (if (centre) style.inCenter() else style).solid)
                        } else if (blur && image != null) {
                            Image(
                                image!!.frosted.asImageBitmap(),
                                null,
                                Modifier.fillMaxSize(),
                                contentScale = ContentScale.FillBounds,
                                alpha = .62f,
                            )
                        }
                        BackHandler { back() }
                        key(current) {
                            val slide = !style.still && overlay != Screen.Island
                            val enter = remember { Animatable(if (slide) 0f else 1f) }
                            LaunchedEffect(slide) {
                                if (slide)
                                    enter.animateTo(1f, tween(185, easing = LinearOutSlowInEasing))
                                else enter.snapTo(1f)
                            }
                            Box(
                                Modifier.fillMaxSize().graphicsLayer {
                                    val progress = enter.value
                                    alpha = progress
                                    val startTop =
                                        overlay in
                                            listOf(
                                                Screen.Tools,
                                                Screen.Island,
                                                Screen.Alerts,
                                                Screen.Editor,
                                            )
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

@Composable
private fun PanelBackdrop(image: Backdrop?, solid: Boolean) {
    Box(Modifier.fillMaxSize().background(Ink)) {
        if (image != null && !solid) {
            Image(
                image.frosted.asImageBitmap(),
                null,
                Modifier.fillMaxSize().testTag("panel-paper"),
                contentScale = ContentScale.FillBounds,
                filterQuality = FilterQuality.Low,
            )
            Box(
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Ink.copy(.47f), Ink.copy(.22f), Ink.copy(.15f), Ink.copy(.36f))
                        )
                    )
            )
        }
    }
}

@Composable
private fun HomeActivity.Overlay(p: Layer) {
    when (p.screen) {
        Screen.Settings -> SettingsSheet()
        Screen.Recovery -> Recovery()
        Screen.GestureZones -> GestureZones()
        Screen.Disconnect -> ConfirmDisconnect()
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
        Screen.ToolGallery -> {
            val look = LocalLook.current
            CompositionLocalProvider(
                LocalLook provides look.inCenter(),
                LocalPanelGlass provides look.panelGlass,
            ) {
                Tools(p)
            }
        }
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
    }
}

private data class Moving(val tile: Tile, val point: Offset, val start: Int, val anchor: Int)

private data class Target(val page: String, val slot: Int)

@Composable
private fun HomeActivity.Desktop() {
    val pages = state.visible
    // Keep the pager's page count, keys and content on a single snapshot. Adding a
    // page (resize, restore) otherwise lets an old key lambda see the new count.
    // A Home intent arriving mid-drag must cancel the old input stream and any
    // pending page preview. Start on the last committed page in this profile.
    key(pages, navigation) { DesktopPages(pages) }
}

@Composable
private fun HomeActivity.DesktopPages(pages: List<String>) {
    val pager =
        rememberPagerState(initialPage = pages.indexOf(state.current) + 1) { pages.size + 2 }
    val scope = rememberCoroutineScope()
    var pull by remember { mutableStateOf<Pull?>(null) }
    var scrubbing by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf<Moving?>(null) }
    var grid by remember { mutableStateOf(Rect.Zero) }
    var dock by remember { mutableStateOf(Rect.Zero) }
    val page = pages.getOrNull(pager.currentPage - 1)
    val stop = {
        val old = move
        move = null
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
    LaunchedEffect(pager) {
        pager.scrollToPage(pages.indexOf(state.current) + 1)
        snapshotFlow {
            if (move != null || editing || scrubbing || pager.isScrollInProgress) null
            else pages.getOrNull(pager.settledPage - 1)
        }
            .filterNotNull()
            .collect { save(state.select(it)) }
    }
    val drag = move
    val edge =
        when {
            drag == null -> 0
            drag.point.x < grid.left + grid.width * .04f -> -1
            drag.point.x > grid.right - grid.width * .04f -> 1
            else -> 0
        }
    LaunchedEffect(edge, pager.currentPage) {
        if (edge != 0 && move != null) {
            delay(550)
            val new = pager.currentPage + edge
            if (new in 1..pages.size) pager.scrollToPage(new)
        }
    }
    fun hit(p: Offset): Target? {
        val bar = dock.contains(p)
        if (pager.currentPage !in 1..pages.size) return null
        val frame = if (bar) dock else grid
        if (!frame.contains(p) || frame.width <= 0f) return null
        val x = ((p.x - frame.left) / frame.width * 4).toInt().coerceIn(0, 3)
        val y = if (bar) 0 else ((p.y - frame.top) / frame.height * 6).toInt().coerceIn(0, 5)
        val anchor = move?.anchor ?: 0
        if (x < anchor % 4 || y < anchor / 4) return null
        return Target(if (bar) DOCK else pages[pager.currentPage - 1], y * 4 + x - anchor)
    }
    val screen = LocalDisplay.current
    val density = LocalDensity.current
    val frameTop = WindowInsets.safeDrawing.getTop(density)
    val edges = gestureInsets().withMargin(with(density) { look.edgeGuard.dp.roundToPx() })
    val surface =
        Modifier.fillMaxSize().respectSystemEdges(edges).pointerInput(
            editing,
            pages,
            screen,
            edges,
        ) {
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
                    onDragEnd = {
                        move?.let { old ->
                            val to = hit(old.point)
                            val result =
                                if (to == null) state else state.drop(old.tile.id, to.page, to.slot)
                            if (result == state) stop()
                            else {
                                move = null
                                save(
                                    result.select(
                                        pages.getOrNull(pager.currentPage - 1) ?: state.current
                                    )
                                )
                            }
                        }
                    },
                ) { e, _ ->
                    if (move != null) {
                        e.consume()
                        move = move?.copy(point = e.position)
                    }
                }
            } else {
                pullPanels(
                    edges,
                    canSearch = { pager.currentPage in 1..pages.size },
                    busy = { pager.isScrollInProgress || layer != null || scrubbing },
                    preview = { pull = it },
                    release = { open(it) },
                )
            }
        }
    Box(surface, contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(
            Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                )
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val safeTop = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
            val safeBottom = with(density) { WindowInsets.safeDrawing.getBottom(this).toDp() }
            val m = homeMetrics(maxWidth, maxHeight, safeTop, safeBottom, look.large)
            val w = m.width
            val icon = m.icon
            val gs = minOf(w * .927f, maxWidth)
            val items = state.tiles
            val target = drag?.let { hit(it.point) }
            HorizontalPager(
                pager,
                Modifier.fillMaxSize(),
                userScrollEnabled = !editing && layer == null,
                flingBehavior =
                    if (look.still) PagerDefaults.flingBehavior(pager, snapAnimationSpec = snap())
                    else PagerDefaults.flingBehavior(pager),
                overscrollEffect = if (look.still) null else rememberOverscrollEffect(),
                key = { n ->
                    when (n) {
                        0 -> TODAY
                        pages.size + 1 -> "library"
                        else -> "grid-" + pages[n - 1]
                    }
                },
            ) { n ->
                when (n) {
                    0 ->
                        Box(Modifier.fillMaxSize().padding(bottom = safeBottom)) {
                            Today(w, m.gridTop)
                        }
                    pages.size + 1 ->
                        Box(Modifier.fillMaxSize().padding(bottom = safeBottom)) {
                            Library(w, m.gridTop - 6.dp)
                        }
                    else -> {
                        val key = pages[n - 1]
                        Box(
                            Modifier.fillMaxSize()
                                .padding(top = m.gridTop, bottom = maxHeight - m.gridBottom)
                                .combinedClickable(
                                    onClick = { editing = false },
                                    onLongClick = { editing = true },
                                ),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            BoxWithConstraints(
                                Modifier.width(gs).fillMaxHeight().onGloballyPositioned {
                                    if (pager.currentPage == n) grid = it.boundsInRoot()
                                }
                            ) {
                                val cw = maxWidth / 4
                                val ch = maxHeight / 6
                                if (target?.page == key)
                                    Box(
                                        Modifier.offset(
                                                cw * (target.slot % 4),
                                                ch * (target.slot / 4),
                                            )
                                            .size(cw, ch)
                                            .padding(5.dp)
                                            .background(White.copy(.25f), RoundedCornerShape(18.dp))
                                    )
                                items
                                    .filter { it.page == key }
                                    .forEach { tile ->
                                        key(tile.id) {
                                            Box(
                                                Modifier.offset(cw * tile.column, ch * tile.row)
                                                    .size(cw * tile.w, ch * tile.h)
                                                    .alpha(if (drag?.tile == tile) .2f else 1f)
                                            ) {
                                                TileView(
                                                    tile,
                                                    icon,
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
            val fade =
                (minOf(
                        pager.currentPage + pager.currentPageOffsetFraction,
                        pages.size + 1 - pager.currentPage - pager.currentPageOffsetFraction,
                    ))
                    .coerceIn(0f, 1f)
            if (fade > .01f) {
                PageHandle(pager, pages.size, m, fade) { scrubbing = it }
                Box(
                    Modifier.offset(y = m.dockTop)
                        .width(w * .942f)
                        .height(m.dockHeight)
                        .testTag("dock")
                        .alpha(fade)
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
                                    .alpha(if (drag != null && drag.tile == item) .18f else 1f),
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
            if (editing || rescue) Header(Modifier.offset(y = safeTop).width(w).height(52.dp), page)
            else Corners(safeTop)
            if (loading && entries.isEmpty())
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = White)
        }
        if (!rescue && !editing) Island(with(density) { frameTop.toDp() })
        pull?.let { PullHint(it, with(density) { frameTop.toDp() }, look.still) }
        if (drag != null)
            Box(
                Modifier.offset {
                        IntOffset(
                            drag.point.x.toInt() - 38.dp.roundToPx(),
                            drag.point.y.toInt() - 55.dp.roundToPx(),
                        )
                    }
                    .size(76.dp)
                    .graphicsLayer {
                        scaleX = 1.07f
                        scaleY = 1.07f
                    }
            ) {
                TileArt(drag.tile, 76.dp)
            }
    }
}

/** Both corners stay accessible below the status bar, even when their glyphs are hidden. */
@Composable
private fun HomeActivity.Corners(top: Dp) {
    val visible = look.panelButtons
    Row(Modifier.fillMaxWidth().offset(y = top), horizontalArrangement = Arrangement.SpaceBetween) {
        for (alerts in listOf(true, false)) {
            val name = if (alerts) "Powiadomienia" else "Narzędzia"
            Box(
                Modifier.size(64.dp, 48.dp)
                    .clickable(role = Role.Button) {
                        open(if (alerts) Screen.Alerts else Screen.Tools)
                    }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                if (visible) {
                    Box(
                        Modifier.size(34.dp).glass(CircleShape, .32f).testTag("corner-$name"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (alerts) Icons.Rounded.Notifications else Icons.Rounded.Settings,
                            null,
                            Modifier.size(19.dp),
                            tint = White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeActivity.Island(safeTop: Dp) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val frame = islandFrame(safeTop, maxHeight)
        Capsule(frame, safeTop)
    }
}

@Composable
private fun HomeActivity.Header(modifier: Modifier, page: String?) {
    Row(
        modifier.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (editing) {
            Pill("Edytuj") { open(Screen.Editor, page ?: TODAY) }
            Round(Icons.Rounded.Check, "Gotowe") {
                editing = false
                if (page != null) save(state.select(page))
            }
        } else {
            Pill("Tryb bezpieczny") { open(Screen.Settings) }
            if (store.unreadable) Pill("Wczytaj kopię") { chooseBackup() }
            else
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
) {
    val row: Dp
        get() = (gridBottom - gridTop) / 6
}

/**
 * Proportions of reference frame R01 (plan v2, p. 4–5): widgets start at 9.3% of the screen height,
 * six rows end at 78.9%, the search pill starts at 80.1% and the dock covers 85.8–98.6%. Widths
 * follow the screen width. System bars only push the grid and the dock inwards.
 */
internal fun homeMetrics(
    maxWidth: Dp,
    maxHeight: Dp,
    safeTop: Dp,
    safeBottom: Dp,
    large: Boolean,
): HomeMetrics {
    val h = maxHeight
    val w = minOf(maxWidth, h * .59f).coerceAtLeast(minOf(265.dp, maxWidth))
    val gridTop = maxOf(h * .093f, safeTop + 48.dp)
    val dockHeight = minOf(h * .128f, w * .29f).coerceAtLeast(50.dp)
    val dockTop = h - maxOf(h * .014f, safeBottom + 4.dp) - dockHeight
    val searchHeight = (h * .036f).coerceAtLeast(28.dp)
    val searchTop = dockTop - h * .021f - searchHeight
    val gridBottom = maxOf(searchTop - h * .012f, gridTop + 156.dp)
    val row = (gridBottom - gridTop) / 6
    val icon =
        minOf(row - if (large) 3.dp else 20.dp, w * if (large) .191f else .164f)
            .coerceAtLeast(26.dp)
    return HomeMetrics(w, gridTop, gridBottom, searchTop, searchHeight, dockTop, dockHeight, icon)
}
