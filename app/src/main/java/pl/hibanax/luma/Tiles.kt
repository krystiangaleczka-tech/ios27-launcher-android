package pl.hibanax.luma

import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.animation.*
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import kotlin.math.*
import kotlinx.coroutines.launch

@Composable
fun AppArt(app: Entry?, size: Dp, count: Int = 0, style: Look = LocalLook.current) {
    val shape = iconShape
    val art = app?.let { style.emblem(it.key, it.pkg) }
    val dark = style.style == Style.Dark || style.tone.dark()
    val tinted = style.style == Style.Tint
    val clear = style.style == Style.Clear
    val shade =
        if (tinted) Color.hsv(style.hue, style.saturation, if (dark) .914f else .51f)
        else if (dark) White else Ink
    val surface =
        if (tinted)
            Color.hsv(
                style.hue,
                style.saturation * if (dark) .58f else .28f,
                if (dark) .155f else 1f,
            )
        else if (dark) Color(0xff17171a) else White
    Box(Modifier.size(size)) {
        Box(
            Modifier.fillMaxSize()
                .then(if (size >= 44.dp && !style.solid) Modifier.shadow(3.dp, shape) else Modifier)
                .clip(shape)
                .then(
                    when {
                        app == null -> Modifier.glass(shape, .45f, false)
                        style.style == Style.Normal -> Modifier
                        clear -> Modifier.glass(shape, .14f, size >= 44.dp, dark)
                        else ->
                            Modifier.background(
                                Brush.verticalGradient(listOf(lerp(surface, White, .075f), surface))
                            )
                    }
                )
                .border(
                    .65.dp,
                    Brush.linearGradient(
                        listOf(White.copy(.38f), White.copy(.015f), White.copy(.19f))
                    ),
                    shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                app == null -> Icon(Icons.Rounded.Info, null, Modifier.fillMaxSize(.5f), White)
                art != null -> FullColorIcon(art)
                style.style == Style.Normal ->
                    Image(
                        app.icon.asImageBitmap(),
                        null,
                        Modifier.fillMaxSize(),
                        filterQuality = FilterQuality.Medium,
                    )
                else ->
                    Image(
                        app.symbol.asImageBitmap(),
                        null,
                        Modifier.fillMaxSize(.96f),
                        colorFilter = ColorFilter.tint(shade),
                        filterQuality = FilterQuality.Medium,
                    )
            }
        }
        if (app?.personal == false && size >= 32.dp)
            Icon(
                Icons.Rounded.Person,
                app.profileName,
                Modifier.align(Alignment.BottomEnd)
                    .size(18.dp)
                    .background(Color(0xff1962c9), CircleShape),
                White,
            )
        if (count > 0)
            Box(
                Modifier.align(Alignment.TopEnd)
                    .offset(5.dp, (-5).dp)
                    .testTag("badge-" + app?.key)
                    .background(Color(0xffff3735), CircleShape)
                    .sizeIn(minWidth = 21.dp, minHeight = 21.dp)
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (count > 99) "99+" else count.toString(),
                    color = White,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
    }
}

@Composable
fun HomeActivity.TileArt(tile: Tile, size: Dp) {
    if (tile.folder != null) {
        Box(Modifier.size(size).glass(iconShape, .08f, dark = false)) {
            val s = size * .25f
            tile.apps.take(9).forEachIndexed { index, key ->
                Box(
                    Modifier.offset(
                        size * (.085f + (index % 3) * .29f),
                        size * (.085f + (index / 3) * .29f),
                    )
                ) {
                    AppArt(entries[key], s)
                }
            }
        }
    } else if (tile.card != null) {
        Box(
            Modifier.size(size).glass(RoundedCornerShape(24)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.DateRange, tile.card?.title)
        }
    } else {
        val app = entries[tile.apps.firstOrNull()]
        val count = if (app?.personal == true) Live.alerts.count { it.src == app.pkg } else 0
        AppArt(app, size, count)
    }
}

@Composable
fun HomeActivity.TileView(tile: Tile, icon: Dp, maxWidth: Dp, maxHeight: Dp) {
    val app = entries[tile.apps.firstOrNull()]
    val card = tile.card
    val provider =
        if (tile.host && !rescue)
            remember(tile.widgetId, tile.provider, entries, widgetRevision) {
                boundProvider(tile)
            }
        else null
    val label =
        tile.folder
            ?: provider?.safeName(packageManager)
            ?: card?.title
            ?: app?.name
            ?: "Niedostępna"
    val desc =
        if (tile.folder != null) "$label, aplikacji: ${tile.apps.size}"
        else if (card != null) "Widżet $label" else label
    val show = tile.page != DOCK && !look.large && maxHeight >= 54.dp
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val jiggle = editing && layer == null && !look.still
    val tilt =
        if (jiggle) {
            val anim = rememberInfiniteTransition(label = "Edycja")
            val degree by
                anim.animateFloat(
                    -1.3f,
                    1.3f,
                    infiniteRepeatable(tween(118), RepeatMode.Reverse),
                    label = "Ruch",
                )
            degree * if (tile.slot % 2 == 0) 1f else -1f
        } else 0f
    val itemSize =
        if (card == null) icon else minOf(maxWidth * .892f, maxHeight - (if (show) 20.dp else 4.dp))
    fun menu() {
        open(Screen.Menu, tile.id, at = bounds.center)
    }
    fun activate() {
        when {
            editing -> menu()
            tile.folder != null -> open(Screen.Folder, tile.id)
            card == Card.Clock -> launch(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            card == Card.Calendar ->
                launch(
                    Intent(
                        Intent.ACTION_VIEW,
                        "content://com.android.calendar/time/$time".toUri(),
                    )
                )
            card == Card.Battery ->
                launch(Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS))
            card == Card.Photo -> pick(tile.id)
            card == Card.Host && provider == null && !rescue -> open(Screen.Gallery, tile.id)
            card != null || app == null -> menu()
            else ->
                launchApp(
                    app.key,
                    android.graphics.Rect(
                        bounds.left.toInt(),
                        bounds.top.toInt(),
                        bounds.right.toInt(),
                        bounds.bottom.toInt(),
                    ),
                )
        }
    }
    val events =
        if (provider != null && !editing) Modifier
        else
            Modifier.combinedClickable(
                    role = Role.Button,
                    onClick = ::activate,
                    onLongClickLabel = "Opcje",
                    onLongClick = ::menu,
                )
                .semantics(mergeDescendants = true) { contentDescription = desc }
    // Held, then moved: the icon is picked up and follows the finger, also to other pages.
    val lift = LocalLift.current
    val place = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val current by rememberUpdatedState(tile)
    val hold =
        if (lift == null || tile.page == TODAY || provider != null) Modifier
        else
            Modifier.liftOnHold(
                coords = { place[0] },
                enabled = { !editing && layer == null },
                onStill = {
                    if (layer?.screen == Screen.Menu) back()
                    editing = true
                },
                onLift = { at ->
                    if (layer?.screen == Screen.Menu) back()
                    editing = true
                    lift.start(current, at)
                },
            )
    val stack =
        if (tile.cards.size <= 1 || editing) Modifier
        else
            Modifier.pointerInput(tile.id, tile.cards, tile.index) {
                var dy = 0f
                detectVerticalDragGestures(
                    onDragStart = { dy = 0f },
                    onDragEnd = {
                        if (abs(dy) > 24.dp.toPx()) {
                            val index =
                                Math.floorMod(tile.index + if (dy > 0) -1 else 1, tile.cards.size)
                            save(state.replace(tile.copy(index = index)))
                        }
                    },
                ) { e, y ->
                    e.consume()
                    dy += y
                }
            }
    // Editing: the icon itself opens its options; a tap beside it, on the wallpaper, ends editing.
    val leave =
        if (!editing) events
        else Modifier.pointerInput(Unit) { detectTapGestures { editing = false } }
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned {
                bounds = it.boundsInWindow()
                place[0] = it
            }
            .then(stack)
            .then(hold)
            .then(leave),
        // R01: a labelled icon or widget starts at the top of its cell, the spare
        // height of the row stays under the label.
        contentAlignment = if (show) Alignment.TopCenter else Alignment.Center,
    ) {
        Column(
            Modifier.graphicsLayer { rotationZ = tilt },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Editing: only the picture itself takes taps, not the width of a long label.
            val own = if (editing) events else Modifier
            if (card == null)
                Box(Modifier.testTag("icon-" + tile.id).then(own)) { TileArt(tile, icon) }
            else {
                val height =
                    if (tile.w == tile.h) itemSize else maxHeight - (if (show) 22.dp else 5.dp)
                val width = if (tile.w == tile.h) itemSize else maxWidth - 14.dp
                Box(
                    Modifier.size(width.coerceAtLeast(1.dp), height.coerceAtLeast(1.dp))
                        .clip(RoundedCornerShape(minOf(27.dp, itemSize * .2f)))
                        .then(own)
                ) {
                    WidgetContent(tile, provider)
                    if (tile.cards.size > 1)
                        Column(
                            Modifier.align(Alignment.CenterEnd).padding(5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            tile.cards.indices.forEach { i ->
                                Box(
                                    Modifier.size(5.dp)
                                        .background(
                                            Color.Gray.copy(if (tile.index == i) 1f else .38f),
                                            CircleShape,
                                        )
                                )
                            }
                        }
                }
            }
            if (show)
                Text(
                    label,
                    Modifier.testTag("label-" + tile.id)
                        .padding(top = 2.dp, start = 1.dp, end = 1.dp)
                        .clearAndSetSemantics {},
                    style = captionStyle,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
        }
        AnimatedVisibility(
            editing,
            Modifier.align(Alignment.TopStart),
            enter = fadeIn(tween(200)) + scaleIn(tween(240), initialScale = .4f),
            exit = fadeOut(tween(180)) + scaleOut(tween(200), targetScale = .4f),
        ) {
            Box(
                Modifier.size(43.dp)
                    .clickable { open(Screen.Remove, tile.id) }
                    .padding(start = 4.dp, top = 1.dp)
            ) {
                Box(
                    Modifier.background(White, CircleShape).size(22.dp).semantics {
                        contentDescription = "Usuń $label"
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.width(11.dp).height(2.dp).background(Ink))
                }
            }
        }
    }
}
