package pl.hibanax.luma

import android.content.Intent
import android.provider.AlarmClock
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
import androidx.core.graphics.get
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
    fun stepCard(by: Int): Boolean {
        val current = state.tiles.firstOrNull { it.id == tile.id } ?: return false
        if (editing || current.cards.size <= 1) return false
        val index = Math.floorMod(current.index + by, current.cards.size)
        save(state.replace(current.copy(index = index)))
        return true
    }
    val events =
        if (provider != null && !editing)
            Modifier.semantics {
                customActions =
                    listOf(
                        CustomAccessibilityAction("Opcje widżetu $label") {
                            menu()
                            true
                        }
                    )
            }
        else
            Modifier.combinedClickable(
                    role = Role.Button,
                    onClick = ::activate,
                    onLongClickLabel = "Opcje",
                    onLongClick = ::menu,
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = desc
                    if (!editing && tile.cards.size > 1) {
                        stateDescription = "Karta ${tile.index + 1} z ${tile.cards.size}"
                        customActions =
                            listOf(
                                CustomAccessibilityAction("Następna karta") { stepCard(1) },
                                CustomAccessibilityAction("Poprzednia karta") { stepCard(-1) },
                            )
                    }
                }
    val stack =
        if (tile.cards.size <= 1 || editing) Modifier
        else
            Modifier.pointerInput(tile.id, tile.cards, tile.index) {
                var dy = 0f
                detectVerticalDragGestures(
                    onDragStart = { dy = 0f },
                    onDragEnd = {
                        if (abs(dy) > 24.dp.toPx()) {
                            stepCard(if (dy > 0) -1 else 1)
                        }
                    },
                ) { e, y ->
                    e.consume()
                    dy += y
                }
            }
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .then(stack)
            .then(events),
        // R01: a labelled icon or widget starts at the top of its cell, the spare
        // height of the row stays under the label.
        contentAlignment = if (show) Alignment.TopCenter else Alignment.Center,
    ) {
        Column(
            Modifier.graphicsLayer { rotationZ = tilt },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (card == null) Box(Modifier.testTag("icon-" + tile.id)) { TileArt(tile, icon) }
            else {
                val height =
                    if (tile.w == tile.h) itemSize else maxHeight - (if (show) 22.dp else 5.dp)
                val width = if (tile.w == tile.h) itemSize else maxWidth - 14.dp
                Box(
                    Modifier.size(width.coerceAtLeast(1.dp), height.coerceAtLeast(1.dp))
                        .clip(RoundedCornerShape(minOf(27.dp, itemSize * .2f)))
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
                WallpaperCaption(
                    label,
                    Modifier.testTag("label-" + tile.id)
                        .padding(top = 2.dp, start = 1.dp, end = 1.dp)
                        .clearAndSetSemantics {},
                )
        }
        if (editing) {
            Box(
                Modifier.align(Alignment.TopStart)
                    .size(43.dp)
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

// Sample the actual cropped wallpaper at the label, independently of the icon palette.
// The cached thumbnail smooths fine detail, so a single bright pixel cannot flip the text.
internal fun Backdrop.darkCaption(x: Float, y: Float, radius: Float): Boolean {
    val row = (y * frosted.height).toInt().coerceIn(0, frosted.height - 1)
    val scrim = 1f - .14f * abs(2f * y - 1f).coerceIn(0f, 1f)
    var light = 0
    for (i in -2..2) {
        val col = ((x + radius * i / 2f) * frosted.width).toInt().coerceIn(0, frosted.width - 1)
        val c = Color(frosted[col, row])
        val background = Color(c.red * scrim, c.green * scrim, c.blue * scrim).luminance()
        val darkContrast = (background + .05f) / (Ink.luminance() + .05f)
        val lightContrast = 1.05f / (background + .05f)
        if (darkContrast > lightContrast) light++
    }
    return light >= 3
}

@Composable
internal fun WallpaperCaption(label: String, modifier: Modifier) {
    val backdrop = LocalBackdrop.current
    val screen = LocalDisplay.current
    val tone = LocalLook.current.captions
    var dark by remember(backdrop, screen, tone) { mutableStateOf(tone == Tone.Dark) }
    val sample =
        if (tone != Tone.Auto || backdrop == null) Modifier
        else
            Modifier.onGloballyPositioned { layout ->
                val area = layout.boundsInRoot()
                if (!area.isEmpty) {
                    dark =
                        backdrop.darkCaption(
                            area.center.x / screen.width,
                            area.center.y / screen.height,
                            area.width / (2f * screen.width),
                        )
                }
            }
    Text(
        label,
        modifier.then(sample),
        style =
            if (dark)
                captionStyle.copy(
                    color = Ink,
                    shadow =
                        Shadow(White.copy(.58f), androidx.compose.ui.geometry.Offset(0f, 1f), 3f),
                )
            else captionStyle,
        lineHeight = 15.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
