package pl.hibanax.luma

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

private fun HomeActivity.groups(): Map<String, List<Entry>> {
    val all = entries.values.toList()
    val suggested = (state.recent.mapNotNull { entries[it] } + all).distinctBy { it.key }.take(7)
    return linkedMapOf(
        "Sugestie" to suggested,
        "Ostatnio dodane" to
            all.sortedByDescending {
                    runCatching { it.info.firstInstallTime }.getOrDefault(0)
                }
                .take(7),
    ) + all.groupBy { it.category }.toList().sortedByDescending { it.second.size }
}

@Composable
private fun HomeActivity.LibraryIcon(app: Entry, side: Dp, label: Boolean = false) {
    Column(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(
                onClick = { launchApp(app.key) },
                onLongClick = { open(Screen.Menu, extra = app.key) },
            )
            .semantics { contentDescription = app.name }
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppArt(app, side)
        if (label && !look.large)
            Text(
                app.title,
                style = captionStyle,
                modifier = Modifier.padding(top = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
    }
}

@Composable
fun HomeActivity.Library(width: Dp, header: Dp) {
    val groups = remember(entries, state.recent) { groups().toList() }
    val side = width * .414f
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.width(width * .88f).fillMaxHeight().padding(top = header + 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(54.dp).glass(CircleShape, .2f).clickable {
                    open(Screen.LibraryList)
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Search, null)
                Text("Biblioteka aplikacji", Modifier.padding(start = 7.dp), fontSize = 18.sp)
            }
            LazyVerticalGrid(
                GridCells.Fixed(2),
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(width * .05f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                items(groups.size) { i ->
                    val (name, apps) = groups[i]
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(side)
                                .glass(RoundedCornerShape(22), .1f, dark = false)
                                .clickable { open(Screen.Category, name) }
                        ) {
                            apps.take(if (apps.size > 4) 3 else 4).forEachIndexed { index, app ->
                                Box(
                                    Modifier.offset(
                                            side * (.06f + index % 2 * .46f),
                                            side * (.06f + index / 2 * .46f),
                                        )
                                        .size(side * .41f)
                                ) {
                                    LibraryIcon(app, side * .38f)
                                }
                            }
                            if (apps.size > 4)
                                Box(Modifier.offset(side * .54f, side * .54f).size(side * .36f)) {
                                    apps.drop(3).take(4).forEachIndexed { index, app ->
                                        Box(
                                            Modifier.offset(
                                                side * (index % 2 * .195f),
                                                side * (index / 2 * .195f),
                                            )
                                        ) {
                                            AppArt(app, side * .165f)
                                        }
                                    }
                                }
                        }
                        Text(
                            name,
                            style = captionStyle,
                            modifier = Modifier.padding(top = 5.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeActivity.Category(name: String) {
    val items = groups()[name].orEmpty()
    Sheet(name) {
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { app -> Box(Modifier.weight(1f)) { LibraryIcon(app, 60.dp, true) } }
                if (row.size < 3) Spacer(Modifier.weight(3f - row.size))
            }
        }
    }
}

@Composable
fun HomeActivity.Search(all: Boolean) {
    var input by remember { mutableStateOf("") }
    val q = input.indexKey()
    val profiles =
        remember(entries) {
            entries.values.filterNot { it.personal }.map { it.profileName }.distinct()
        }
    var scope by remember(profiles) { mutableIntStateOf(0) }
    val filtered =
        remember(entries, scope) {
            entries.filterValues { scope == 0 || it.personal == (scope == 1) }
        }
    val results =
        remember(q, filtered, all, state.recent) {
            val apps = filtered.values.filter { q in it.search }
            when {
                all -> apps
                q.isEmpty() ->
                    (state.recent.mapNotNull { filtered[it] } + apps).distinctBy { it.key }.take(8)
                else -> apps.sortedByDescending { it.search.startsWith(q) }
            }
        }
    val shortcuts =
        remember(filtered, q) {
            if (q.isEmpty()) emptyList()
            else
                filtered.values
                    .flatMap { app ->
                        app.shortcuts
                            .filter { q in it.shortLabel.toString().indexKey() }
                            .map { app to it }
                    }
                    .take(8)
        }
    Column(
        Modifier.fillMaxSize()
            .background(Color(0xc5171726))
            .safeDrawingPadding()
            .imePadding()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f)) {
                Input(input, if (all) "Biblioteka aplikacji" else "Szukaj aplikacji", true) {
                    input = it
                }
            }
            Round(Icons.Rounded.Close, "Zamknij", ::back)
        }
        if (profiles.isNotEmpty())
            Choices(
                listOf("Wszystkie", "Osobiste", profiles.singleOrNull() ?: "Inne profile"),
                scope,
            ) {
                scope = it
            }
        Text(
            when {
                results.isEmpty() && shortcuts.isEmpty() -> "Brak wyników"
                all -> "Aplikacje A–Z"
                q.isBlank() -> "Sugestie"
                else -> "Najlepsze trafienia"
            },
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
        )
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(results, key = { it.key }) { app ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(White.copy(.08f))
                        .combinedClickable(
                            onClick = { launchApp(app.key) },
                            onLongClick = { open(Screen.Menu, extra = app.key) },
                        )
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AppArt(app, 47.dp)
                    Text(
                        app.name,
                        Modifier.weight(1f),
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton({ open(Screen.Menu, extra = app.key) }) {
                        Icon(Icons.Rounded.MoreVert, "Opcje ${app.name}")
                    }
                }
            }
            if (shortcuts.isNotEmpty()) item { Section("Skróty") }
            items(shortcuts) { (app, s) ->
                Option(s.shortLabel.toString(), app.name) { launchApp(app.key, shortcut = s.id) }
            }
        }
    }
}

@Composable
fun HomeActivity.Folder(key: String) {
    val f = state.tiles.firstOrNull { it.id == key && it.folder != null }
    if (f == null) {
        LaunchedEffect(Unit) { back() }
        return
    }
    var rename by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf(f.folder!!) }
    val pages = f.apps.chunked(9)
    val pager = rememberPagerState { pages.size }
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(.35f))
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = ::back,
            )
            .safeDrawingPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 428.dp)
                .fillMaxWidth(.88f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 15.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (rename)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Input(title, "Nazwa folderu", true, false) { title = it }
                    }
                    Round(Icons.Rounded.Done, "Zapisz nazwę") {
                        if (title.isNotBlank()) {
                            save(state.replace(f.copy(folder = title.trim())))
                            rename = false
                        }
                    }
                }
            else
                Text(
                    f.folder!!,
                    Modifier.clickable { rename = true }.padding(9.dp),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Medium,
                )
            HorizontalPager(
                pager,
                Modifier.fillMaxWidth().glass(RoundedCornerShape(42.dp), .17f).padding(18.dp),
            ) { page ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val list = pages[page]
                    repeat(3) { row ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 83.dp)) {
                            repeat(3) { col ->
                                val appKey = list.getOrNull(row * 3 + col)
                                Box(Modifier.weight(1f)) {
                                    if (appKey != null) {
                                        val app = entries[appKey]
                                        val lift = LocalLift.current
                                        val place = remember {
                                            arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1)
                                        }
                                        Column(
                                            Modifier.fillMaxWidth()
                                                .onGloballyPositioned { place[0] = it }
                                                .then(
                                                    if (lift == null) Modifier
                                                    else
                                                        // Held and moved: out of the folder, onto
                                                        // the desktop under the finger.
                                                        Modifier.liftOnHold(
                                                            coords = { place[0] },
                                                            enabled = { true },
                                                            onStill = {},
                                                            // The options open on release: they
                                                            // replace the folder, and with it the
                                                            // icon under a finger still down.
                                                            onRelease = {
                                                                open(Screen.Menu, f.id, appKey)
                                                            },
                                                            onLift = { at ->
                                                                val next = state.extract(f, appKey)
                                                                val out =
                                                                    next.tiles.find {
                                                                        it.isApp &&
                                                                            it.apps == listOf(appKey)
                                                                    }
                                                                if (out != null) {
                                                                    save(next)
                                                                    desktop()
                                                                    editing = true
                                                                    lift.start(out, at)
                                                                }
                                                            },
                                                        )
                                                )
                                                .combinedClickable(
                                                    onClick = { launchApp(appKey) },
                                                    onLongClick =
                                                        if (lift == null) {
                                                            { open(Screen.Menu, f.id, appKey) }
                                                        } else {
                                                            {}
                                                        },
                                                )
                                                .semantics {
                                                    contentDescription = app?.name ?: "Niedostępna"
                                                },
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            AppArt(app, 60.dp)
                                            if (!look.large)
                                                Text(
                                                    app?.title ?: "Niedostępna",
                                                    style = captionStyle,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text("${pager.currentPage+1} / ${pages.size}", style = captionStyle)
        }
    }
}
