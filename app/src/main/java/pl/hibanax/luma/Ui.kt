package pl.hibanax.luma

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

// Inter (OFL 1.1): open font with Polish letters and tabular figures (plan, T37).
@OptIn(ExperimentalTextApi::class)
val sans =
    FontFamily(
        listOf(300, 400, 500, 600, 700).map { weight ->
            Font(
                R.font.inter,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
            )
        }
    )
val White = Color.White
val Ink = Color(0xff171825)
val Sky = Color(0xffa4d5ff)
val Coral = Color(0xffff685f)
val LocalLook = compositionLocalOf { Look() }
val LocalBackdrop = compositionLocalOf<Backdrop?> { null }
val LocalDisplay = compositionLocalOf { IntSize(1, 1) }
val LocalDim = compositionLocalOf { true }
val captionStyle =
    TextStyle(
        fontFamily = sans,
        color = White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
        // R01: thin labels with only a soft shadow for contrast on a light wallpaper.
        shadow = Shadow(Color.Black.copy(.45f), Offset(0f, 1f), 3f),
    )
val figures = TextStyle(fontFamily = sans, fontFeatureSettings = "tnum", letterSpacing = (-1).sp)

@Composable fun Tone.dark() = this == Tone.Dark || (this == Tone.Auto && isSystemInDarkTheme())

@Composable
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(28.dp),
    strength: Float = .4f,
    sample: Boolean = true,
    dark: Boolean = true,
    depth: Dp = 0.dp,
): Modifier {
    val look = LocalLook.current
    val blurred = LocalBackdrop.current?.frosted.takeIf { sample && !look.solid }
    val screen = LocalDisplay.current
    val base = if (dark) Color(0xff191928) else Color(0xfff7f8ff)
    val opacity = if (look.solid) 1f else strength + (1f - strength) * look.opacity * .83f
    val shine = if (look.solid) 0f else .175f
    var top by remember { mutableStateOf(Offset.Zero) }
    val material =
        if (blurred == null) Modifier
        else
            Modifier.onGloballyPositioned {
                    top = it.positionInRoot()
                }
                .drawBehind {
                    val scale = 1.035f
                    val w = blurred.width.toFloat() / screen.width
                    val h = blurred.height.toFloat() / screen.height
                    val l = (top.x * w).toInt().coerceIn(0, blurred.width - 1)
                    val t = (top.y * h).toInt().coerceIn(0, blurred.height - 1)
                    drawImage(
                        blurred.asImageBitmap(),
                        IntOffset(l, t),
                        IntSize(
                            (size.width * w / scale).toInt().coerceIn(1, blurred.width - l),
                            (size.height * h / scale).toInt().coerceIn(1, blurred.height - t),
                        ),
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        alpha = .78f,
                        filterQuality = FilterQuality.Low,
                    )
                }
    return this.then(
            if (depth > 0.dp && !look.solid) Modifier.shadow(depth, shape, clip = false)
            else Modifier
        )
        .clip(shape)
        .then(material)
        .background(base.copy(alpha = opacity))
        .background(
            Brush.linearGradient(
                listOf(White.copy(shine), White.copy(.01f), White.copy(shine * .35f))
            )
        )
        .border(
            .85.dp,
            Brush.linearGradient(listOf(White.copy(.5f), White.copy(.05f), White.copy(.22f))),
            shape,
        )
}

@Composable
fun Round(icon: ImageVector, name: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(48.dp)) {
        Box(
            Modifier.size(36.dp).glass(CircleShape, .25f, false),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, name, tint = White, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
fun Pill(
    title: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .then(
                if (primary) Modifier.clip(CircleShape).background(White)
                else Modifier.glass(CircleShape, .26f, false)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 17.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            title,
            color = if (primary) Ink else White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(horizontal = 5.dp, vertical = 4.dp),
        color = LocalContentColor.current.copy(.78f),
        fontSize = 14.sp,
        lineHeight = 19.sp,
    )
}

@Composable
fun Section(title: String) {
    Text(
        title,
        Modifier.padding(start = 5.dp, top = 14.dp, bottom = 2.dp),
        fontSize = 19.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-.4).sp,
    )
}

@Composable
fun Option(
    text: String,
    detail: String? = null,
    icon: ImageVector? = null,
    danger: Boolean = false,
    checked: Boolean? = null,
    onClick: () -> Unit,
) {
    val color = LocalContentColor.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(color.copy(.085f))
            .then(
                if (checked == null) Modifier.clickable(role = Role.Button, onClick = onClick)
                else Modifier.toggleable(checked, role = Role.Switch) { onClick() }
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null)
            Icon(icon, null, tint = if (danger) Coral else color, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text,
                color =
                    if (danger && color == White) Color(0xffff9690)
                    else if (danger) Color(0xffbf2822) else color,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
            )
            if (detail != null)
                Text(detail, color = color.copy(.7f), fontSize = 13.sp, lineHeight = 17.sp)
        }
        if (checked != null) Switch(checked, null, modifier = Modifier.height(32.dp))
        else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = color.copy(.55f))
    }
}

@Composable
fun Choices(options: List<String>, index: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(LocalContentColor.current.copy(.1f))
            .padding(3.dp)
    ) {
        options.forEachIndexed { i, name ->
            val selected = i == index
            Box(
                Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(if (selected) White else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onChange(i) }
                    .semantics { this.selected = selected }
                    .padding(3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name,
                    color = if (selected) Ink else LocalContentColor.current,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun Input(
    text: String,
    hint: String,
    autofocus: Boolean = false,
    search: Boolean = true,
    change: (String) -> Unit,
) {
    val focus = remember { FocusRequester() }
    val color = LocalContentColor.current
    Row(
        Modifier.fillMaxWidth()
            .clip(CircleShape)
            .background(color.copy(.12f))
            .heightIn(min = 54.dp)
            .clickable { focus.requestFocus() }
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (search) Icon(Icons.Rounded.Search, null, tint = color.copy(.8f))
        BasicTextField(
            text,
            { change(it.take(if (search) 128 else 50)) },
            Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = hint },
            textStyle = TextStyle(color = color, fontSize = 17.sp),
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(
                    capitalization =
                        if (search) KeyboardCapitalization.None
                        else KeyboardCapitalization.Sentences
                ),
            cursorBrush = SolidColor(color),
            decorationBox = { field ->
                if (text.isEmpty()) Text(hint, color = color.copy(.72f), maxLines = 1)
                field()
            },
        )
        if (text.isNotEmpty()) IconButton({ change("") }) { Icon(Icons.Rounded.Clear, "Wyczyść") }
    }
    if (autofocus) LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
fun HomeActivity.Sheet(
    title: String,
    done: (() -> Unit)? = null,
    max: Float = .88f,
    top: Boolean = false,
    outside: () -> Unit = { back() },
    close: () -> Unit = { back() },
    body: @Composable ColumnScope.() -> Unit,
) {
    val dim = LocalDim.current
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(if (max < .7f) .05f else .36f))
            .pointerInput(outside) { detectTapGestures { outside() } }
            .safeDrawingPadding()
            .imePadding()
            .padding(10.dp),
        contentAlignment = if (top) Alignment.TopCenter else Alignment.BottomCenter,
    ) {
        BoxWithConstraints(Modifier.widthIn(max = 580.dp).fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = maxHeight * max)
                    .glass(RoundedCornerShape(34.dp), .84f, dark = dim, depth = 12.dp)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .padding(16.dp)
            ) {
                CompositionLocalProvider(LocalContentColor provides if (dim) White else Ink) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Round(Icons.Rounded.Close, "Zamknij", close)
                        Text(
                            title,
                            Modifier.weight(1f).padding(horizontal = 6.dp),
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            letterSpacing = (-.4).sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                        if (done == null) Spacer(Modifier.size(48.dp))
                        else Round(Icons.Rounded.Check, "Zapisz", done)
                    }
                    Column(
                        Modifier.weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 10.dp, bottom = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = body,
                    )
                }
            }
        }
    }
}

@Composable
fun HomeActivity.Welcome() {
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(.1f), Color.Black.copy(.58f))
                )
            )
            .safeDrawingPadding()
            .padding(26.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.widthIn(max = 450.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1.15f))
            Image(painterResource(R.drawable.luma), null, Modifier.size(90.dp))
            Text("Luma", fontSize = 54.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp)
            Text("Twój ekran główny", fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f).heightIn(min = 32.dp))
            Column(
                Modifier.fillMaxWidth().glass(strength = .38f).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Poznaj pulpit w podglądzie. Układ One UI i domyślna aplikacja pozostaną bez zmian.",
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                )
                Pill("Otwórz podgląd", Modifier.fillMaxWidth(), true, ::preview)
                Pill("Ustaw jako ekran główny", Modifier.fillMaxWidth(), onClick = ::requestHome)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "Wrócisz do One UI w ustawieniach ekranu głównego.",
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = White.copy(.82f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** One upward release closes one layer. A short drag, cancellation or reversal closes none. */
internal fun Modifier.swipeUpToClose(close: () -> Unit): Modifier =
    pointerInput(Unit) {
        var distance = 0f
        detectVerticalDragGestures(
            onDragStart = { distance = 0f },
            onDragEnd = { if (distance < -32.dp.toPx()) close() },
            onDragCancel = { distance = 0f },
        ) { change, delta ->
            change.consume()
            distance += delta
        }
    }
