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
                LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = roboto),
            ) {
                if (welcome) Welcome()
                else {
                    val current = layer
                    val overlay = current?.screen
                    val blur =
                        overlay != null &&
                            overlay !in
                                listOf(Screen.Look, Screen.Glass, Screen.PickColor, Screen.Editor)
                    Box(
                        Modifier.fillMaxSize()
                            .then(if (blur && !style.solid) Modifier.blur(13.dp) else Modifier)
                            .then(
                                if (overlay != null) Modifier.clearAndSetSemantics {} else Modifier
                            )
                    ) {
                        Desktop()
                    }
                    if (current != null) {
                        // Keep empty space between panel controls from passing taps to the grid.
                        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitCancellation() })
                        if (blur && image != null) {
                            Image(
                                image!!.frosted.asImageBitmap(),
                                null,
                                Modifier.fillMaxSize(),
                                contentScale = ContentScale.FillBounds,
                                alpha = if (overlay == Screen.Tools) .94f else .62f,
                            )
                        }
                        BackHandler { back() }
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
    }
}

private data class Moving(val tile: Tile, val point: Offset, val start: Int, val anchor: Int)

private data class Target(val page: String, val slot: Int)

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
    LaunchedEffect(navigation, pages) {
        pager.scrollToPage(pages.indexOf(state.current) + 1)
        snapshotFlow { pager.settledPage }
            .collect { n ->
                if (move == null && !editing) pages.getOrNull(n - 1)?.let { save(state.select(it)) }
            }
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
    val frameLeft = WindowInsets.systemGestures.getLeft(density, LayoutDirection.Ltr)
    val frameRight = WindowInsets.systemGestures.getRight(density, LayoutDirection.Ltr)
    val surface =
        Modifier.fillMaxSize().pointerInput(editing, pages, screen) {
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
                // Wait for children (notably vertical widget stacks) to claim their gesture first.
                awaitEachGesture {
                    val start = awaitFirstDown(requireUnconsumed = false)
                    val p = start.position
                    if (p.y < frameTop || p.x < frameLeft || p.x > size.width - frameRight)
                        return@awaitEachGesture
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
                        if (delta.y < -viewConfiguration.touchSlop) break
                        if (delta.y > 44.dp.toPx() && !pager.isScrollInProgress && layer == null) {
                            val top = p.y < frameTop + 72.dp.toPx()
                            val which =
                                when {
                                    top && p.x < size.width * .38f -> Screen.Alerts
                                    top && p.x > size.width * .62f -> Screen.Tools
                                    pager.currentPage in 1..pages.size -> Screen.Search
                                    else -> null
                                }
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
            Modifier.safeDrawingPadding().fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val w = minOf(maxWidth, maxHeight * .59f).coerceAtLeast(minOf(265.dp, maxWidth))
            val bar = if (maxHeight > 540.dp) 52.dp else 48.dp
            val dockH = minOf(w * .273f, maxHeight * .145f).coerceAtLeast(50.dp)
            val bottom = 8.dp
            val search = 48.dp
            val icon =
                minOf(
                        (maxHeight - bar - dockH - search - bottom) / 6 -
                            (if (look.large) 3.dp else 20.dp),
                        w * if (look.large) .191f else .164f,
                    )
                    .coerceAtLeast(26.dp)
            val gs = minOf(w * .927f, maxWidth)
            val items = state.tiles
            val target = drag?.let { hit(it.point) }
            HorizontalPager(
                pager,
                Modifier.fillMaxSize(),
                userScrollEnabled = !editing,
                key = { n ->
                    when (n) {
                        0 -> TODAY
                        pages.size + 1 -> "library"
                        else -> "grid-" + pages[n - 1]
                    }
                },
            ) { n ->
                when (n) {
                    0 -> Today(w, bar)
                    pages.size + 1 -> Library(w, bar)
                    else -> {
                        val key = pages[n - 1]
                        Box(
                            Modifier.fillMaxSize()
                                .padding(top = bar, bottom = dockH + search + bottom)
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
            if (fade > .01f)
                Column(
                    Modifier.width(w)
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottom)
                        .alpha(fade),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.height(search).widthIn(min = 88.dp).clickable {
                            open(if (editing) Screen.Pages else Screen.Search)
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            Modifier.liquidTouch(CircleShape)
                                .glass(CircleShape, .36f)
                                .padding(horizontal = 13.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (editing || pager.isScrollInProgress) {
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
                                Icon(Icons.Rounded.Search, null, Modifier.size(15.dp))
                                Text("Szukaj", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Box(
                        Modifier.width(w * .942f)
                            .height(dockH)
                            .liquidTouch(RoundedCornerShape(39))
                            .glass(
                                RoundedCornerShape(39),
                                strength = .045f,
                                dark = false,
                                depth = 6.dp,
                            )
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
                                                .background(
                                                    White.copy(.36f),
                                                    RoundedCornerShape(23),
                                                )
                                        )
                                    if (item != null)
                                        TileView(item, minOf(icon, dockH - 6.dp), w * .22f, dockH)
                                }
                            }
                        }
                    }
                }
            Header(Modifier.width(w).height(bar), page)
            if (loading && entries.isEmpty())
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = White)
        }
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
        } else if (rescue) {
            Pill("Tryb bezpieczny") { open(Screen.Settings) }
            Pill("Wznów") {
                rescue = false
                runCatching { host.startListening() }
            }
        } else {
            Round(Icons.Rounded.Notifications, "Powiadomienia", sample = true) {
                open(Screen.Alerts)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Capsule() }
            Round(Icons.Rounded.Settings, "Narzędzia", sample = true) { open(Screen.Tools) }
        }
    }
}
