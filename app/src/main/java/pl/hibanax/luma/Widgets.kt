package pl.hibanax.luma

import android.appwidget.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.*
import kotlinx.coroutines.*
import androidx.lifecycle.repeatOnLifecycle

internal fun AppWidgetProviderInfo.safeName(pm: android.content.pm.PackageManager): String =
    runCatching { loadLabel(pm) }.getOrNull()?.takeIf { it.isNotBlank() } ?: provider.packageName

internal fun HomeActivity.widgetProviders(): List<AppWidgetProviderInfo> = runCatching {
    widgets.installedProviders
}
    .getOrNull()
    .orEmpty()
    .filter {
        runCatching {
                it.profile == android.os.Process.myUserHandle() &&
                    it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0
            }
            .getOrDefault(false)
    }

@Composable
fun HomeActivity.WidgetContent(tile: Tile, provider: AppWidgetProviderInfo?) {
    val now = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    val dark = (look.style == Style.Dark || look.style != Style.Normal && look.tone.dark())
    val color =
        if (look.style == Style.Tint) Color.hsv(look.hue, look.saturation, if (dark) 1f else .58f)
        else if (dark) White else Ink
    val accent = if (look.style == Style.Tint) color else Coral
    val background =
        if (look.style == Style.Clear) Modifier.glass(RoundedCornerShape(24.dp), .25f, dark = dark)
        else Modifier.background(if (dark) Color(0xff17171c) else Color(0xfffafafd))
    BoxWithConstraints(
        Modifier.fillMaxSize().then(background),
        contentAlignment = Alignment.Center,
    ) {
        val unit = minOf(maxWidth, maxHeight)
        val compact = unit < 111.dp
        when (tile.card) {
            Card.Clock -> {
                // The blue face belongs to the colourful style only. Glass and dark styles draw
                // the dial in the icon colour on the same surface as the other widgets.
                val face =
                    when (look.style) {
                        Style.Normal ->
                            Modifier.background(
                                Brush.linearGradient(listOf(Color(0xff3d76b0), Color(0xff0c203f)))
                            )
                        Style.Tint ->
                            Modifier.background(
                                Brush.linearGradient(
                                    listOf(color.copy(alpha = .55f), Color(0xff0c203f))
                                )
                            )
                        else -> Modifier
                    }
                val ink = if (look.style == Style.Normal || look.style == Style.Tint) White else color
                Box(Modifier.fillMaxSize().then(face)) {
                    val radius = unit * .44f
                    // Own one-second clock, read only while drawing: the second hand redraws
                    // this dial and nothing else, and stops when Luma is not on screen.
                    val clock = remember { mutableLongStateOf(System.currentTimeMillis()) }
                    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                    val onScreen = LocalOnScreen.current
                    LaunchedEffect(owner, onScreen) {
                        if (!onScreen) return@LaunchedEffect
                        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                            while (isActive) {
                                clock.longValue = System.currentTimeMillis()
                                delay(1000L - System.currentTimeMillis() % 1000L)
                            }
                        }
                    }
                    Canvas(
                        Modifier.size(radius * 2)
                            .align(if (tile.w > tile.h) Alignment.CenterStart else Alignment.Center)
                    ) {
                        val r = size.minDimension / 2
                        drawCircle(ink.copy(.08f))
                        for (i in 0..59) rotate(i * 6f) {
                            drawLine(
                                ink.copy(if (i % 5 == 0) .94f else .45f),
                                Offset(r, r * .07f),
                                Offset(r, r * if (i % 5 == 0) .17f else .105f),
                                r * .022f,
                                StrokeCap.Round,
                            )
                        }
                        fun hand(angle: Float, length: Float, width: Float, c: Color) {
                            rotate(angle) {
                                drawLine(
                                    c,
                                    Offset(r, r * 1.08f),
                                    Offset(r, r * (1 - length)),
                                    r * width,
                                    StrokeCap.Round,
                                )
                            }
                        }
                        val at = Instant.ofEpochMilli(clock.longValue).atZone(ZoneId.systemDefault())
                        hand(at.hour * 30f + at.minute * .5f, .49f, .07f, ink)
                        hand(at.minute * 6f + at.second * .1f, .73f, .045f, ink)
                        hand(at.second * 6f, .83f, .018f, if (ink == White) Color(0xffffb45c) else accent)
                        drawCircle(ink, r * .046f)
                    }
                    if (tile.w > tile.h)
                        Text(
                            now.format(DateTimeFormatter.ofPattern("HH:mm")),
                            Modifier.align(Alignment.CenterEnd).padding(end = 20.dp),
                            fontSize = 30.sp,
                            color = ink,
                            style = figures,
                        )
                }
            }
            Card.Calendar ->
                if (tile.w >= 4 && tile.h >= 4) {
                    val month = YearMonth.from(now)
                    Column(
                        Modifier.fillMaxSize().padding(19.dp),
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Text(
                            now.format(DateTimeFormatter.ofPattern("LLLL yyyy", polish))
                                .replaceFirstChar { it.titlecase(polish) },
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = color,
                        )
                        Row {
                            listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach {
                                Text(
                                    it,
                                    Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    fontSize = 14.sp,
                                    color = accent,
                                )
                            }
                        }
                        repeat(6) { row ->
                            Row {
                                repeat(7) { col ->
                                    val day = row * 7 + col + 2 - month.atDay(1).dayOfWeek.value
                                    val today = day == now.dayOfMonth
                                    Text(
                                        if (day in 1..month.lengthOfMonth()) "$day" else "",
                                        Modifier.weight(1f)
                                            .background(
                                                if (today) accent else Color.Transparent,
                                                CircleShape,
                                            )
                                            .padding(vertical = 4.dp),
                                        textAlign = TextAlign.Center,
                                        color = if (today) White else color,
                                        fontSize = 17.sp,
                                    )
                                }
                            }
                        }
                    }
                } else
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            now.format(DateTimeFormatter.ofPattern("EEEE", polish))
                                .uppercase(polish),
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 10.sp else 13.sp,
                            maxLines = 1,
                        )
                        val size = (unit.value * .49f).coerceIn(28f, 88f)
                        Text(
                            "${now.dayOfMonth}",
                            style = figures,
                            color = color,
                            fontSize = size.sp,
                            lineHeight = (size * 1.05f).sp,
                            fontWeight = FontWeight.Light,
                        )
                        if (tile.w > tile.h)
                            Text(
                                now.format(DateTimeFormatter.ofPattern("LLLL yyyy", polish)),
                                color = color,
                            )
                    }
            Card.Battery -> {
                val value = device.battery
                val green = if (value in 0..15) Coral else Color(0xff29c776)
                Canvas(Modifier.size(unit * .76f)) {
                    val stroke = Stroke(width = size.width * .07f, cap = StrokeCap.Round)
                    drawCircle(color.copy(.085f), style = stroke)
                    drawArc(green, -90f, value.coerceAtLeast(0) * 3.6f, false, style = stroke)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (value < 0) "—" else "$value%",
                        style = figures,
                        color = color,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (device.charging) Text("Ładuje", fontSize = 12.sp, color = color)
                }
            }
            Card.Photo -> {
                val key = tile.photo ?: state.profile.pairing.home.source
                val pic by
                    produceState<android.graphics.Bitmap?>(null, key) {
                        value =
                            withContext(Dispatchers.IO) {
                                runCatching { Pictures.source(this@WidgetContent, key) }.getOrNull()
                            }
                    }
                pic?.let {
                    Image(
                        it.asImageBitmap(),
                        "Zdjęcie",
                        Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } ?: Text("Wybierz zdjęcie", color = color)
            }
            Card.Host ->
                if (provider != null && !editing) {
                    val id = requireNotNull(tile.widgetId)
                    val sizes = listOf(android.util.SizeF(maxWidth.value, maxHeight.value))
                    key(id, provider.provider) {
                        AndroidView<android.view.View>(
                            factory = { context ->
                                runCatching {
                                    host.createView(context, id, provider).apply {
                                        setPadding(0, 0, 0, 0)
                                    }
                                }
                                    .getOrElse {
                                        android.widget.TextView(context).apply {
                                            setText(R.string.reconnect_widget)
                                            setTextColor(color.toArgb())
                                            gravity = android.view.Gravity.CENTER
                                            setOnClickListener { open(Screen.Gallery, tile.id) }
                                        }
                                    }
                            },
                            modifier = Modifier.fillMaxSize(),
                            update = {
                                if (it is AppWidgetHostView && it.tag != sizes) {
                                    runCatching {
                                        it.updateAppWidgetSize(android.os.Bundle(), sizes)
                                        it.tag = sizes
                                    }
                                }
                            },
                        )
                    }
                } else
                    Text(
                        if (provider != null) provider.safeName(packageManager)
                        else "Połącz widżet",
                        color = color,
                        modifier = Modifier.padding(10.dp),
                        textAlign = TextAlign.Center,
                    )
            null -> Unit
        }
    }
}

@Composable
fun HomeActivity.Today(width: Dp, header: Dp) {
    val items = state.tiles.filter { it.page == TODAY }
    val count = items.maxOfOrNull { it.row + it.h } ?: 0
    Column(
        Modifier.fillMaxSize()
            .padding(top = header)
            .verticalScroll(rememberScrollState())
            .combinedClickable(onClick = { editing = false }, onLongClick = { editing = true }),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Dzisiaj",
            Modifier.width(width * .88f).padding(vertical = 15.dp),
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
        )
        val cw = width * .23f
        val ch = cw + 12.dp
        Box(Modifier.width(cw * 4).height(ch * count)) {
            for (tile in items) key(tile.id) {
                Box(
                    Modifier.offset(cw * tile.column, ch * tile.row).size(cw * tile.w, ch * tile.h)
                ) {
                    TileView(tile, cw * .72f, cw * tile.w, ch * tile.h)
                }
            }
        }
        // Room between the last widget and the button, so a tap on one does not hit the other.
        Spacer(Modifier.height(24.dp))
        Pill("Dodaj widżet") { open(Screen.Gallery, TODAY) }
        Spacer(Modifier.height(32.dp))
    }
}

private fun HomeActivity.formats(type: Card, info: AppWidgetProviderInfo?): List<Pair<Int, Int>> {
    val sizes = listOf(2 to 2, 4 to 2, 4 to 4, 4 to 6)
    if (type != Card.Host)
        return when (type) {
            Card.Calendar -> sizes
            Card.Photo -> sizes.take(3)
            else -> sizes.take(2)
        }
    info ?: return emptyList()
    val dm = resources.displayMetrics
    val rect = windowManager.currentWindowMetrics.bounds
    val unit = min(rect.width() * .23f, rect.height() * .108f)
    val horizontal = info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
    val vertical = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
    val minW =
        if (horizontal && info.minResizeWidth > 0) min(info.minWidth, info.minResizeWidth)
        else info.minWidth
    val minH =
        if (vertical && info.minResizeHeight > 0) min(info.minHeight, info.minResizeHeight)
        else info.minHeight
    val options =
        (1..4)
            .flatMap { x -> (1..6).map { y -> x to y } }
            .filter { (x, y) ->
                val w = unit * x - 14 * dm.density
                val h = unit * y - 20 * dm.density
                w >= minW &&
                    h >= minH &&
                    (!horizontal || info.maxResizeWidth <= 0 || w <= info.maxResizeWidth) &&
                    (!vertical || info.maxResizeHeight <= 0 || h <= info.maxResizeHeight)
            }
    return options.filter { (x, y) ->
        (horizontal || x == options.minOf { it.first }) &&
            (vertical || y == options.minOf { it.second })
    }
}

@Composable
fun HomeActivity.WidgetGallery(p: Layer) {
    var query by remember { mutableStateOf("") }
    val old = state.tiles.find { it.id == p.key }
    val where = old?.page ?: p.key.takeIf { it == TODAY || it in state.pages } ?: state.current
    val providers =
        remember(entries, widgetRevision) {
            widgetProviders().sortedBy { it.safeName(packageManager) }
        }
    if (p.screen == Screen.Gallery) {
        val app = if (old?.isApp == true) entries[old.apps.first()] else null
        Sheet("Widżety") {
            if (old?.host == true && boundProvider(old) == null) {
                val match = providers.find { it.provider.flattenToString() == old.provider }
                Section("Połącz widżet")
                if (match == null) {
                    Note("Dostawca jest niedostępny. Zainstaluj aplikację lub wybierz inny widżet.")
                } else if (old.w to old.h in formats(Card.Host, match)) {
                    Option(
                        "Połącz ponownie",
                        "${match.safeName(packageManager)} • ${old.w} × ${old.h}",
                    ) {
                        bind(old, match)
                    }
                } else {
                    Option("Wybierz nowy rozmiar", match.safeName(packageManager)) {
                        open(Screen.WidgetSize, old.id, old.provider!!)
                    }
                }
                Note("Anulowanie zachowa miejsce na widżet.")
            }
            Input(query, "Znajdź widżet") { query = it }
            if (app == null)
                Card.entries
                    .filter { it != Card.Host && query.indexKey() in it.title.indexKey() }
                    .forEach { card ->
                        Option(card.title, icon = Icons.Rounded.AddCircle) {
                            open(Screen.WidgetSize, p.key, card.name)
                        }
                    }
            Section("Z aplikacji")
            val choices = providers.filter {
                (app == null || it.provider.packageName == app.pkg) &&
                    query.indexKey() in it.safeName(packageManager).indexKey()
            }
            if (choices.isEmpty()) Note("Brak pasujących dostawców")
            for (provider in choices) {
                Option(provider.safeName(packageManager), provider.provider.packageName) {
                    open(Screen.WidgetSize, p.key, provider.provider.flattenToString())
                }
            }
        }
    } else {
        val type = Card.entries.firstOrNull { it.name == p.extra } ?: Card.Host
        val info = providers.find { it.provider.flattenToString() == p.extra }
        val sizes = formats(type, info)
        val same =
            old != null &&
                old.card == type &&
                (type != Card.Host || old.provider == p.extra && boundProvider(old) != null)
        Sheet(info?.safeName(packageManager) ?: type.title) {
            Note(
                if (where == TODAY) "Miejsce • Dzisiaj"
                else "Strona ${state.pages.indexOf(where)+1}"
            )
            if (sizes.isEmpty()) Note("Ten dostawca nie obsługuje dostępnego rozmiaru.")
            sizes.forEach { (w, h) ->
                val base =
                    if (same) old!!
                    else
                        Tile.card(type, page = where)
                            .copy(id = old?.id ?: id(), slot = old?.slot ?: 0)
                val tile = base.copy(w = w, h = h)
                val newPage = state.firstFree(tile, where) == null
                Option(
                    "$w × $h",
                    if (newPage) "Dodaj na nowej stronie"
                    else if (old == null) "Dodaj widżet" else "Zastosuj rozmiar",
                ) {
                    if (type == Card.Host && !same && info != null) bind(tile, info)
                    else {
                        val next =
                            if (old != null && state.free(tile)) state.replace(tile)
                            else state.insert(tile, where)
                        save(next)
                        afterAdding(tile.id)
                    }
                }
            }
        }
    }
}
