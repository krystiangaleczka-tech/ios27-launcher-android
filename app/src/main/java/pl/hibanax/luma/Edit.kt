package pl.hibanax.luma

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.unit.IntOffset
import kotlin.math.*

@Composable
fun HomeActivity.EditMenu() {
    val page = layer?.key ?: state.current
    Sheet("Edytuj", top = true) {
        Option("Dodaj widżet", icon = Icons.Rounded.AddCircle) { open(Screen.Gallery, page) }
        Option("Dostosuj", icon = Icons.Rounded.Edit) { open(Screen.Look) }
        Option("Tapety i blokada", icon = Icons.Rounded.Lock) { open(Screen.Wallpapers) }
        Option("Edytuj strony", icon = Icons.AutoMirrored.Rounded.List) { open(Screen.Pages) }
        Option("Ustawienia Luma", icon = Icons.Rounded.Settings) { open(Screen.Settings) }
    }
}

@Composable
fun HomeActivity.Pages() {
    var draft by remember { mutableStateOf(state) }
    // A page just added, while asking whether to put the apps that are on no page onto it.
    var ask by remember { mutableStateOf<String?>(null) }
    val missing =
        remember(entries, draft.tiles) {
            ranked(
                entries.values.filter { app ->
                    app.personal && draft.tiles.none { app.key in it.apps }
                }
            )
        }
    var selected by remember { mutableStateOf<String?>(null) }
    var delta by remember { mutableFloatStateOf(0f) }
    val itemH = 116.dp
    fun swap(from: Int, to: Int) {
        if (to !in draft.pages.indices || from !in draft.pages.indices) return
        val order = draft.pages.toMutableList()
        order.add(to, order.removeAt(from))
        draft = draft.copy(pages = order)
    }
    Sheet(
        "Strony",
        done = {
            // Apps placed on new pages join the tiles; nothing else in the layout changed here.
            val placed = draft.tiles.filter { it.page in draft.pages - state.pages.toSet() }
            save(
                state.copy(
                    pages = draft.pages,
                    profiles = draft.profiles,
                    tiles =
                        state.tiles +
                            placed.filter { t -> state.tiles.none { t.apps.first() in it.apps } },
                )
            )
            desktop()
        },
    ) {
        Note(
            "Przytrzymaj miniaturę, aby zmienić kolejność. Ukryte strony zostają w bieżącym profilu."
        )
        draft.pages.forEachIndexed { index, page ->
            key(page) {
                val visible = page in draft.visible
                val tiles = state.tiles.filter { it.page == page }
                Row(
                    Modifier.fillMaxWidth()
                        .height(108.dp)
                        .zIndex(if (selected == page) 1f else 0f)
                        .offset { IntOffset(0, if (selected == page) delta.roundToInt() else 0) }
                        .clip(RoundedCornerShape(18.dp))
                        .background(LocalContentColor.current.copy(.08f))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.width(64.dp)
                            .height(90.dp)
                            .alpha(if (visible) 1f else .36f)
                            .background(Ink, RoundedCornerShape(12.dp))
                            .pointerInput(page) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        selected = page
                                        delta = 0f
                                    },
                                    onDragEnd = {
                                        swap(
                                            index,
                                            (index + (delta / itemH.toPx()).roundToInt()).coerceIn(
                                                0,
                                                draft.pages.lastIndex,
                                            ),
                                        )
                                        selected = null
                                    },
                                    onDragCancel = { selected = null },
                                ) { c, d ->
                                    c.consume()
                                    delta += d.y
                                }
                            }
                    ) {
                        tiles.forEach { t ->
                            Box(
                                Modifier.offset((5 + t.column * 14).dp, (5 + t.row * 13).dp)
                                    .size((t.w * 14 - 3).dp, (t.h * 13 - 3).dp)
                                    .background(
                                        if (t.card == null) White.copy(.72f) else Sky,
                                        RoundedCornerShape(3.dp),
                                    )
                            )
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text("Strona ${index+1}", fontWeight = FontWeight.Bold, maxLines = 1)
                        Row {
                            if (index > 0)
                                IconButton({ swap(index, index - 1) }) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, "Wyżej")
                                }
                            if (index < draft.pages.lastIndex)
                                IconButton({ swap(index, index + 1) }) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, "Niżej")
                                }
                            if (tiles.isEmpty() && draft.pages.size > 1)
                                IconButton({ draft = draft.withoutPage(page) }) {
                                    Icon(Icons.Rounded.Delete, "Usuń pustą stronę")
                                }
                        }
                    }
                    Checkbox(
                        visible,
                        {
                            val hidden = draft.profile.hidden
                            draft =
                                draft.update(
                                    draft.profile.copy(
                                        hidden = if (visible) hidden + page else hidden - page
                                    )
                                )
                        },
                        enabled = !visible || draft.visible.size > 1,
                        modifier =
                            Modifier.semantics {
                                contentDescription = "Widoczna strona ${index+1}"
                            },
                    )
                }
            }
        }
        Option("Dodaj stronę", icon = Icons.Rounded.Add) {
            draft = draft.addPage()
            if (missing.isNotEmpty()) ask = draft.pages.last()
        }
        ask?.let { page ->
            FillPageQuestion(
                missing.size,
                onFill = {
                    draft = draft.fill(missing, page)
                    ask = null
                },
                onSkip = { ask = null },
            )
        }
    }
}

/** Centred question after adding a page: put the apps that are on no page yet onto it? */
@Composable
private fun HomeActivity.FillPageQuestion(count: Int, onFill: () -> Unit, onSkip: () -> Unit) {
    val dim = LocalDim.current
    androidx.compose.ui.window.Dialog(onDismissRequest = onSkip) {
        Column(
            Modifier.widthIn(max = 300.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(if (dim) Color(0xf2262630) else Color(0xf7f4f2f7))
                .padding(top = 20.dp, start = 18.dp, end = 18.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides if (dim) White else Ink) {
                Text(
                    "Przenieść pozostałe aplikacje?",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    when (count) {
                        1 -> "Jednej aplikacji nie ma jeszcze na żadnej stronie."
                        else -> "$count aplikacji nie ma jeszcze na żadnej stronie."
                    } + " Luma ułoży je na nowej stronie, a gdy się nie zmieszczą, na kolejnych.",
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    color = LocalContentColor.current.copy(.72f),
                )
                Spacer(Modifier.height(6.dp))
                Pill("Przenieś aplikacje", Modifier.fillMaxWidth(), true, onFill)
                Pill("Zostaw pustą stronę", Modifier.fillMaxWidth(), onClick = onSkip)
            }
        }
    }
}

@Composable
fun HomeActivity.TileMenu(p: Layer) {
    val tile = state.tiles.find { it.id == p.key }
    val key = p.extra.ifBlank { tile?.apps?.singleOrNull().orEmpty() }
    val app = entries[key]
    val inFolder = tile?.folder != null && p.extra.isNotEmpty()
    val fromGrid = p.at != Offset.Zero
    val display = LocalDisplay.current
    val above = p.at.y > display.height * .5f
    val title =
        if (!inFolder && tile?.folder != null) tile.folder
        else app?.name ?: tile?.card?.title ?: "Niedostępna"
    val canAdd = tile == null && state.tiles.none { key in it.apps }
    val dim = LocalDim.current
    val density = LocalDensity.current
    val safeTop = WindowInsets.safeDrawing.getTop(density)
    val safeBottom = WindowInsets.safeDrawing.getBottom(density)
    // A bubble beside the pressed icon, as on iOS: the desktop stays sharp, a tap outside closes.
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(.12f))
            .clickable(interactionSource = null, indication = null, onClick = ::back)
            .semantics { contentDescription = "Zamknij" }
    ) {
        Column(
            Modifier.layout { measurable, constraints ->
                    val margin = 12.dp.roundToPx()
                    val width = minOf(constraints.maxWidth - margin * 2, 264.dp.roundToPx())
                    val gap = 44.dp.roundToPx()
                    val top = safeTop + margin
                    val bottom = constraints.maxHeight - safeBottom - margin
                    val room =
                        when {
                            !fromGrid -> bottom - top
                            above -> p.at.y.toInt() - gap - top
                            else -> bottom - p.at.y.toInt() - gap
                        }.coerceAtLeast(140.dp.roundToPx())
                    val box = measurable.measure(Constraints(width, width, 0, room))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val x =
                            if (fromGrid)
                                (p.at.x.toInt() - width / 2).coerceIn(
                                    margin,
                                    constraints.maxWidth - width - margin,
                                )
                            else (constraints.maxWidth - width) / 2
                        val y =
                            when {
                                !fromGrid -> (constraints.maxHeight - box.height) / 2
                                above -> p.at.y.toInt() - gap - box.height
                                else -> p.at.y.toInt() + gap
                            }.coerceIn(top, maxOf(top, bottom - box.height))
                        box.place(x, y)
                    }
                }
                .glass(strength = .76f, dark = dim, depth = 12.dp)
                .verticalScroll(rememberScrollState())
                .clickable(interactionSource = null, indication = null) {}
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides if (dim) White else Ink) {
                Text(
                    title,
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (inFolder) {
                    Option("Wyjmij na pulpit") {
                        save(state.extract(tile, key))
                        desktop()
                    }
                } else if (tile != null) {
                    if (tile.card != null) {
                        if (tile.host) Option("Wybierz ponownie") { open(Screen.Gallery, tile.id) }
                        if (tile.cards.size == 1)
                            Option("Zmień rozmiar") {
                                open(Screen.WidgetSize, tile.id, tile.provider ?: tile.card!!.name)
                            }
                        if (tile.card == Card.Photo)
                            Option("Wybierz zdjęcie") {
                                pick(tile.id)
                                back()
                            }
                        if (
                            !tile.host &&
                                (tile.cards.size > 1 ||
                                    state.tiles.any { it.page == tile.page && tile.accepts(it) })
                        ) {
                            Option(if (tile.cards.size > 1) "Edytuj stos" else "Połącz w stos") {
                                back()
                                open(Screen.Stack, tile.id)
                            }
                        }
                    } else if (
                        tile.isApp &&
                            tile.page != DOCK &&
                            app?.personal == true &&
                            widgetProviders().any { it.provider.packageName == app.pkg }
                    ) {
                        Option("Zamień na widżet") { open(Screen.Gallery, tile.id) }
                    }
                    if (tile.folder != null)
                        Option("Otwórz folder") {
                            back()
                            open(Screen.Folder, tile.id)
                        }
                    if (tile.page == TODAY) {
                        Option("Przenieś na początek") {
                            val others =
                                state.tiles
                                    .filter { it.page == TODAY && it.id != tile.id }
                                    .sortedBy { it.slot }
                            val base =
                                state.copy(tiles = state.tiles.filterNot { it.page == TODAY })
                            val next =
                                (listOf(tile) + others).fold(base) { result, item ->
                                    result.insert(item, TODAY)
                                }
                            if (next.tiles.size == state.tiles.size) save(next)
                            back()
                        }
                    } else {
                        Option("Edytuj ekran główny", icon = Icons.Rounded.Edit) {
                            back()
                            editing = true
                        }
                        if (tile.isApp && tile.page != DOCK)
                            Option("Przenieś do docka") {
                                val next = state.insert(tile, DOCK)
                                if (next == state) message("Dock jest pełny")
                                else {
                                    save(next)
                                    back()
                                }
                            }
                        if (tile.page == DOCK)
                            Option("Przenieś na pulpit") {
                                save(state.insert(tile))
                                back()
                            }
                        if (tile.page != DOCK)
                            Option("Przenieś na nową stronę") {
                                val next = state.addPage()
                                save(next.insert(tile))
                                desktop()
                            }
                    }
                    Option("Usuń z widoku", danger = true, icon = Icons.Rounded.Delete) {
                        open(Screen.Remove, tile.id)
                    }
                } else if (canAdd && app != null)
                    Option("Dodaj na pulpit", icon = Icons.Rounded.Add) {
                        save(state.insert(Tile(apps = listOf(key))))
                        desktop()
                    }
                if (app != null && (tile?.folder == null || inFolder)) {
                    Option("Wybierz ikonę", icon = Icons.Rounded.Edit) {
                        open(Screen.PickIcon, app.key)
                    }
                    app.shortcuts.take(4).forEach { s ->
                        Option(s.shortLabel.toString()) { launchApp(app.key, shortcut = s.id) }
                    }
                    Option("Informacje o aplikacji", icon = Icons.Rounded.Info) {
                        runCatching {
                            catalog.launcher.startAppDetailsActivity(
                                app.info.componentName,
                                app.info.user,
                                null,
                                null,
                            )
                        }
                            .onFailure { message("Opcja niedostępna") }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeActivity.RemoveTile(key: String) {
    val t = state.tiles.find { it.id == key }
    Sheet("Usunąć z widoku?") {
        Note("Aplikacje pozostaną zainstalowane i dostępne w bibliotece.")
        Option(
            if (t?.folder != null) "Usuń folder i jego skróty" else "Usuń z widoku",
            danger = true,
        ) {
            if (t != null) save(state.remove(t))
            back()
            if (layer?.screen == Screen.Menu) back()
        }
        Pill("Anuluj", Modifier.fillMaxWidth(), true, ::back)
    }
}

@Composable
fun HomeActivity.StackEditor(key: String) {
    val source = state.tiles.find { it.id == key } ?: return
    var draft by remember(key) { mutableStateOf(source) }
    var joined by remember(key) { mutableStateOf(emptySet<String>()) }
    val others =
        state.tiles
            .filter { it.page == source.page && it.id !in joined && draft.accepts(it) }
            .sortedBy { it.slot }
    fun applyStack(position: Int? = null) {
        val stateBeforeStackPage = state.current
        val stateBeforeStackCount = state.pages.size
        val updated = state.copy(tiles = state.tiles.filterNot { it.id in joined }).replace(draft)
        val next = if (position == null) updated else updated.separate(key, position)
        if (position != null && next == updated) {
            message("Brak wolnego miejsca na widżet")
            return
        }
        save(next)
        back()
        if (next.current != stateBeforeStackPage || next.pages.size > stateBeforeStackCount)
            desktop()
    }
    Sheet("Edytuj stos", done = { applyStack() }) {
        Note(if (source.page == TODAY) "Dzisiaj" else "Ekran główny")
        draft.cards.forEachIndexed { index, card ->
            val active = draft.index == index
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(LocalContentColor.current.copy(if (active) .15f else .06f))
                    .clickable { draft = draft.copy(index = index) }
                    .semantics { selected = active }
                    .padding(start = 12.dp, end = 3.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(card.title, fontWeight = FontWeight.SemiBold)
                    if (active) Note("Na wierzchu")
                }
                IconButton({ draft = draft.moveCard(index, index - 1) }, enabled = index > 0) {
                    Icon(Icons.Rounded.KeyboardArrowUp, "Przenieś wyżej, pozycja ${index+1}")
                }
                IconButton(
                    { draft = draft.moveCard(index, index + 1) },
                    enabled = index < draft.cards.lastIndex,
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Przenieś niżej, pozycja ${index+1}")
                }
            }
        }
        if (draft.cards.size > 1) {
            Option("Odwróć kolejność") {
                draft =
                    draft.copy(
                        cards = draft.cards.reversed(),
                        index = draft.cards.lastIndex - draft.index,
                    )
            }
            Option("Wyjmij ze stosu", "Zapisze zmiany i wydzieli kartę „${draft.card?.title}”") {
                applyStack(draft.index)
            }
        }
        if (others.isNotEmpty()) {
            Section("Dołącz z tego widoku")
            for (other in others) {
                Option(
                    other.cards.joinToString(" + ") { it.title },
                    "Wiersz ${other.row+1}, kolumna ${other.column+1}",
                    Icons.Rounded.AddCircle,
                ) {
                    draft =
                        draft.copy(
                            cards = draft.cards + other.cards,
                            photo = draft.photo ?: other.photo,
                        )
                    joined = joined + other.id
                }
            }
        }
    }
}
