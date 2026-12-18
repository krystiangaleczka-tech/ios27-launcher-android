package pl.hibanax.luma

import android.content.Intent
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import kotlin.math.*
import kotlinx.coroutines.launch

private data class Cell(val control: Control, val x: Int, val y: Int, val h: Int)

private fun pack(list: List<Control>): List<Cell> {
    val occupied = mutableSetOf<Int>()
    return list.map { item ->
        val w = item.span
        val h =
            when (item.tool) {
                Tool.Bright,
                Tool.Sound -> if (w == 1) 2 else 3
                Tool.Music,
                Tool.Network -> w
                else -> 1
            }
        fun slots(n: Int) =
            (0 until h).flatMap { row -> (0 until w).map { col -> n + row * 4 + col } }
        val slot = (0..100).first { n -> n % 4 + w <= 4 && slots(n).none { it in occupied } }
        occupied.addAll(slots(slot))
        Cell(item, slot % 4, slot / 4, h)
    }
}

private fun HomeActivity.trigger(tool: Tool) {
    when (tool) {
        Tool.Plane ->
            launch(
                Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS),
                Settings.ACTION_WIRELESS_SETTINGS,
            )
        Tool.Wifi -> launch(Intent(Settings.Panel.ACTION_WIFI), Settings.ACTION_WIFI_SETTINGS)
        Tool.Bluetooth ->
            launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), Settings.ACTION_WIRELESS_SETTINGS)
        Tool.Data ->
            launch(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS), Settings.ACTION_WIRELESS_SETTINGS)
        Tool.Camera -> launch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        Tool.Flash -> flashlight()
        Tool.Timer -> open(Screen.Timer)
        Tool.Clock -> launch(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        Tool.Focus -> open(Screen.Profiles)
        Tool.Settings -> launch(Intent(Settings.ACTION_SETTINGS))
        Tool.Home -> open(Screen.Settings)
        Tool.Alerts -> open(Screen.Alerts)
        else -> open(Screen.ToolDetails, tool.name)
    }
}

@Composable
fun HomeActivity.Tools(p: Layer) {
    if (p.screen == Screen.ToolDetails) {
        Detail(Tool.valueOf(p.key))
        return
    }
    var group by remember { mutableIntStateOf(toolGroup) }
    SideEffect { toolGroup = group }
    var edit by remember { mutableStateOf(false) }
    var gallery by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Tool?>(null) }
    val controls = state.controls
    val current = controls.filter {
        it.group == group && (device.flashSupported || it.tool != Tool.Flash)
    }
    val cells = pack(current)
    val rows = cells.maxOfOrNull { it.y + it.h } ?: 0
    var drag by remember { mutableStateOf<Tool?>(null) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    fun set(list: List<Control>) {
        save(state.copy(controls = list))
    }
    val groups = (controls.map { it.group } + 0 + group).distinct().sorted()
    val nav = if (edit) (0..3).toList() else groups
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(.16f)).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 530.dp)
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // One header row: edit on the left; battery, Luma settings and close on the right.
            Row(
                Modifier.fillMaxWidth().padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Round(
                    if (edit) Icons.Rounded.Done else Icons.Rounded.Add,
                    if (edit) "Gotowe" else "Edytuj narzędzia",
                ) {
                    edit = !edit
                    selected = null
                }
                if (edit)
                    Text(
                        "Edytuj narzędzia",
                        Modifier.weight(1f).padding(start = 6.dp),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                else Spacer(Modifier.weight(1f))
                Text(
                    if (device.battery < 0) "Bateria"
                    else "${device.battery}%" + if (device.charging) " • ładowanie" else "",
                    Modifier.padding(end = 4.dp),
                    color = White.copy(.86f),
                    fontSize = 14.sp,
                    style = figures.copy(letterSpacing = 0.sp),
                )
                Round(Icons.Rounded.Settings, "Ustawienia Luma") { open(Screen.Settings) }
            }
            // The grid is centred; the group rail sits in the right margin beside it.
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                // Narrow margins: the grid takes most of the width, the rail a slim right edge.
                val rail = 24.dp
                val gridWidth = minOf(maxWidth - rail * 2, 440.dp)
                val scroll = rememberScrollState()
                BoxWithConstraints(
                    Modifier.align(Alignment.TopCenter)
                        .width(gridWidth)
                        .fillMaxHeight()
                        // Only scroll when the tools overflow, so a swipe up can close the panel.
                        .verticalScroll(scroll, enabled = drag == null && scroll.maxValue > 0)
                ) {
                    val cell = maxWidth / 4
                    val pixels = with(LocalDensity.current) { cell.toPx() }
                    fun destination(c: Cell, d: Offset): Control? {
                        val x = c.x + (d.x / pixels).roundToInt()
                        val y = c.y + (d.y / pixels).roundToInt()
                        return cells
                            .find {
                                x in it.x until it.x + it.control.span &&
                                    y in it.y until it.y + it.h
                            }
                            ?.control
                    }
                    val moving = cells.find { it.control.tool == drag }
                    val to = moving?.let { destination(it, offset) }
                    Box(Modifier.fillMaxWidth().height(cell * max(4, rows))) {
                        for (c in cells) key(c.control.tool) {
                            val item = c.control
                            val tool = item.tool
                            val picked = drag == tool
                            val highlight = selected == tool || item == to
                            val shape =
                                if (item.span == 1 && c.h == 1) CircleShape
                                else RoundedCornerShape(31.dp)
                            val move =
                                if (!edit) Modifier
                                else
                                    Modifier.pointerInput(c, controls) {
                                        detectDragGestures(
                                            onDragStart = {
                                                drag = tool
                                                offset = Offset.Zero
                                            },
                                            onDragCancel = { drag = null },
                                            onDragEnd = {
                                                val target = destination(c, offset)
                                                if (target != null && target != item) {
                                                    val copy = controls.toMutableList()
                                                    val dest = copy.indexOf(target)
                                                    copy.remove(item)
                                                    copy.add(dest, item)
                                                    set(copy)
                                                }
                                                drag = null
                                            },
                                        ) { e, d ->
                                            e.consume()
                                            offset += d
                                        }
                                    }
                            Box(
                                Modifier.offset(cell * c.x, cell * c.y)
                                    .zIndex(if (picked) 1f else 0f)
                                    .offset {
                                        if (picked)
                                            IntOffset(offset.x.roundToInt(), offset.y.roundToInt())
                                        else IntOffset.Zero
                                    }
                                    .size(cell * item.span, cell * c.h)
                                    .padding(6.dp)
                                    .then(
                                        if (highlight) Modifier.border(2.dp, Sky, shape)
                                        else Modifier
                                    )
                                    .then(move)
                                    .glass(shape, if (picked) .85f else .24f)
                                    .then(
                                        if (tool == Tool.Flash && device.torch == true && !edit)
                                            Modifier.background(Amber, shape)
                                        else Modifier
                                    )
                                    .combinedClickable(
                                        onClick = { if (edit) selected = tool else trigger(tool) },
                                        onLongClick = {
                                            if (!edit && tool == Tool.Timer) open(Screen.Timer)
                                            else if (!edit) open(Screen.ToolDetails, tool.name)
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    edit -> {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            ToolMark(tool, 21.dp)
                                            Text(tool.title, fontSize = 10.sp, maxLines = 1)
                                        }
                                    }
                                    tool == Tool.Network && item.span == 2 -> Network()
                                    tool == Tool.Music && item.span == 2 -> MediaTile()
                                    tool == Tool.Sound || tool == Tool.Bright -> Level(tool)
                                    tool == Tool.Timer && state.remaining(time) > 0L -> {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            TimerRing(22.dp)
                                            Text(
                                                countdown(state.remaining(time), 0),
                                                Modifier.semantics {
                                                    contentDescription = "Minutnik"
                                                },
                                                color = Amber,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                style = figures,
                                            )
                                        }
                                    }
                                    else -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            ToolMark(
                                                tool,
                                                color = White,
                                            )
                                            if (item.span == 2)
                                                Text(
                                                    if (tool == Tool.Focus) state.profile.name
                                                    else tool.title,
                                                    fontSize = 14.sp,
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
                val content = gridWidth / 4 * max(4, rows)
                Column(
                    Modifier.align(Alignment.TopEnd)
                        .padding(top = maxOf(0.dp, content / 2 - nav.size * 26.dp))
                        .width(rail)
                        .pointerInput(nav) {
                        var anchor = 0f
                        detectVerticalDragGestures(onDragStart = { anchor = 0f }) { e, y ->
                            e.consume()
                            anchor += y
                            if (abs(anchor) > 44.dp.toPx()) {
                                group =
                                    nav[
                                        (nav.indexOf(group) + anchor.sign.toInt()).coerceIn(
                                            0,
                                            nav.lastIndex,
                                        )]
                                anchor = 0f
                            }
                        }
                    },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    for (n in nav) Box(
                        Modifier.size(rail, 52.dp)
                            .clickable {
                                group = n
                                selected = null
                            }
                            .semantics { contentDescription = "Grupa ${n+1}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (n == 0)
                            Icon(
                                Icons.Rounded.Favorite,
                                null,
                                tint = White.copy(if (group == n) 1f else .45f),
                            )
                        else
                            Text(
                                "${n+1}",
                                color = White.copy(if (group == n) 1f else .5f),
                                fontWeight = FontWeight.Bold,
                            )
                    }
                }
            }
            val chosen = controls.find { it.tool == selected }
            if (edit && chosen != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Round(Icons.Rounded.Delete, "Usuń narzędzie") {
                        set(controls - chosen)
                        selected = null
                    }
                    Pill(if (chosen.span == 1) "Powiększ" else "Zmniejsz") {
                        set(controls.map { if (it == chosen) it.copy(span = 3 - it.span) else it })
                    }
                    Pill("Przenieś") {
                        val next = (group + 1) % 4
                        set(controls.map { if (it == chosen) it.copy(group = next) else it })
                        group = next
                    }
                }
            }
            if (edit)
                Pill("Dodaj narzędzie", Modifier.fillMaxWidth().padding(top = 6.dp), true) {
                    gallery = true
                }
            else
                // A hint: swipe up anywhere on the panel to slide it away. A tap closes it too.
                CloseHandle(::back)
        }
        if (gallery) {
            var query by remember { mutableStateOf("") }
            androidx.activity.compose.BackHandler { gallery = false }
            Sheet("Dodaj narzędzie", outside = { gallery = false }, close = { gallery = false }) {
                Input(query, "Szukaj narzędzi") { query = it }
                val options =
                    Tool.entries.filter { t ->
                        controls.none { it.tool == t } &&
                            query.indexKey() in t.title.indexKey() &&
                            (t != Tool.Flash || device.flashSupported)
                    }
                if (options.isEmpty()) Note("Brak dodatkowych narzędzi")
                options.forEach { tool ->
                    Option(
                        tool.title,
                        if (tool == Tool.Flash) "Wymaga zgody na aparat"
                        else "Szerokość • ${tool.size}",
                    ) {
                        set(controls + Control(tool, group))
                        gallery = false
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeActivity.Network() {
    Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.SpaceEvenly) {
        listOf(listOf(Tool.Plane, Tool.Data), listOf(Tool.Wifi, Tool.Bluetooth)).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                pair.forEach { tool ->
                    Box(
                        Modifier.fillMaxWidth(.43f)
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(White.copy(.15f))
                            .clickable { trigger(tool) },
                        contentAlignment = Alignment.Center,
                    ) {
                        ToolMark(tool, 29.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeActivity.Level(tool: Tool, mark: Boolean = true) {
    val light = tool == Tool.Bright
    val current = if (light) device.brightness else device.volume
    fun adjust(x: Float) {
        if (light) device.light(x) else device.sound(x)
    }
    val fixed = !light && device.fixed
    Box(
        Modifier.fillMaxSize()
            .background(White.copy(.16f))
            .then(
                if (fixed) Modifier
                else
                    Modifier.pointerInput(tool) {
                            detectVerticalDragGestures { event, _ ->
                                event.consume()
                                adjust((1 - event.position.y / size.height).coerceIn(0f, 1f))
                            }
                        }
                        .semantics {
                            contentDescription =
                                if (light) "Poziom jasności" else "Poziom głośności"
                            setProgress {
                                adjust(it)
                                true
                            }
                        }
                        .progressSemantics(current)
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (!fixed) Box(Modifier.fillMaxWidth().fillMaxHeight(current).background(White))
        if (mark)
            Box(Modifier.padding(bottom = 18.dp)) {
                val lit = !fixed && current > .2f
                ToolMark(
                    tool,
                    26.dp,
                    when {
                        !lit -> White
                        light -> Color(0xffffa800)
                        else -> Color(0xff2f80ff)
                    },
                )
            }
    }
}

@Composable
private fun HomeActivity.Detail(tool: Tool) {
    if (tool == Tool.Bright || tool == Tool.Sound) {
        Expanded(tool)
        return
    }
    Sheet(tool.title) {
        when (tool) {
            Tool.Network ->
                listOf(Tool.Wifi, Tool.Bluetooth, Tool.Plane, Tool.Data).forEach { t ->
                    Option(t.title, "Ustawienia systemowe") { trigger(t) }
                }
            Tool.Camera -> {
                Option("Otwórz aparat") { trigger(tool) }
                val video = Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)
                if (video.resolveActivity(packageManager) != null) Option("Wideo") { launch(video) }
            }
            Tool.Music -> Player()
            Tool.Flash -> {
                val granted =
                    checkSelfPermission(android.Manifest.permission.CAMERA) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                when {
                    !device.flashSupported -> Note("Ten telefon nie ma latarki")
                    !granted -> {
                        Note("Aby używać latarki, zezwól aplikacji Luma na dostęp do aparatu.")
                        Option("Uprawnienia aparatu") {
                            launch(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    "package:$packageName".toUri(),
                                )
                            )
                        }
                    }
                    device.torch == null -> Note("Aparat zajęty lub brak lampy")
                    else -> Option(if (device.torch == true) "Wyłącz" else "Włącz") { flashlight() }
                }
            }
            else -> Option(tool.title) { trigger(tool) }
        }
    }
}

/** R26: large centred slider over the blurred desktop, three round actions below it. */
@Composable
private fun HomeActivity.Expanded(tool: Tool) {
    val light = tool == Tool.Bright
    val fixed = !light && device.fixed
    val level = if (light) device.brightness else device.volume
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(.12f))
            .pointerInput(Unit) { detectTapGestures { back() } }
            .safeDrawingPadding()
            .padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            ToolMark(tool, 34.dp)
            Text(
                if (light) "Jasność okna Luma" else device.output,
                Modifier.padding(top = 8.dp),
                color = White.copy(.8f),
                fontSize = 13.sp,
            )
            if (!fixed)
                Text(
                    "${(level * 100).roundToInt()}%",
                    style = figures.copy(letterSpacing = 0.sp),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                )
            Spacer(Modifier.height(14.dp))
            if (!fixed)
                Box(
                    Modifier.width(112.dp)
                        .height(300.dp)
                        .clip(RoundedCornerShape(54.dp))
                        .background(Color.Black.copy(.16f))
                        .pointerInput(Unit) { detectTapGestures {} }
                ) {
                    Level(tool, mark = false)
                }
            else Note("Urządzenie ma stałą głośność")
            Spacer(Modifier.weight(1.3f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 30.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                if (light)
                    Action(Icons.Rounded.Refresh, "Jasność\ntelefonu", "Używaj jasności telefonu") {
                        device.light(-1f)
                    }
                Action(Icons.Rounded.Settings, "Ustawienia\nsystemowe", "Ustawienia systemowe") {
                    launch(
                        Intent(
                            if (light) Settings.ACTION_DISPLAY_SETTINGS
                            else Settings.ACTION_SOUND_SETTINGS
                        )
                    )
                }
                Action(Icons.Rounded.Close, "Zamknij", "Zamknij", ::back)
            }
        }
    }
}

@Composable
private fun Action(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, name: String, onClick: () -> Unit) {
    Column(
        Modifier.widthIn(min = 76.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = name }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(52.dp).glass(CircleShape, .26f, false),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = White, modifier = Modifier.size(23.dp))
        }
        Text(
            label,
            color = White,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

/** The only close button of the pulled-down panels; a swipe up closes them too. */
@Composable
fun CloseHandle(onClose: () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .height(48.dp)
            .clickable(role = Role.Button, onClick = onClose)
            .semantics { contentDescription = "Zamknij" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.KeyboardArrowUp, null, tint = White.copy(.8f))
    }
}
