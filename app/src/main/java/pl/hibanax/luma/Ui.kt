package pl.hibanax.luma

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

@OptIn(ExperimentalTextApi::class)
val roboto =
    FontFamily(
        listOf(300, 400, 500, 600, 700).map { weight ->
            Font(
                R.font.roboto,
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
        fontFamily = roboto,
        color = White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        shadow = Shadow(Color.Black.copy(.82f), Offset(0f, 1.3f), 5f),
    )
val figures = TextStyle(fontFamily = roboto, fontFeatureSettings = "tnum", letterSpacing = (-1).sp)

@Composable fun Tone.dark() = this == Tone.Dark || (this == Tone.Auto && isSystemInDarkTheme())

@Composable
fun Round(icon: ImageVector, name: String, sample: Boolean = false, onClick: () -> Unit) {
    val dark = LocalContentColor.current == White
    IconButton(onClick, Modifier.size(48.dp)) {
        Box(
            Modifier.size(36.dp).liquidTouch(CircleShape).glass(CircleShape, .36f, sample, dark),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, name, tint = if (dark) White else Ink, modifier = Modifier.size(21.dp))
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
                else
                    Modifier.liquidTouch(CircleShape)
                        .glass(
                            CircleShape,
                            .32f,
                            sample = false,
                            dark = LocalContentColor.current == White,
                        )
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 17.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            title,
            color = if (primary) Ink else LocalContentColor.current,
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
    val interaction = remember { MutableInteractionSource() }
    val action =
        if (checked == null) Modifier.clickable(role = Role.Button, onClick = onClick)
        else
            Modifier.toggleable(
                value = checked,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Switch,
                onValueChange = { onClick() },
            )
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(color.copy(.085f))
            .then(action)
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
        if (checked != null)
            GlassSwitch(checked, interaction.collectIsPressedAsState().value, onClick)
        else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = color.copy(.55f))
    }
}

@Composable
fun Choices(options: List<String>, index: Int, onChange: (Int) -> Unit) {
    val still = LocalLook.current.still
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(LocalContentColor.current.copy(.1f))
            .padding(3.dp)
    ) {
        if (index in options.indices) {
            val position by
                animateFloatAsState(
                    index.toFloat(),
                    animationSpec = if (still) snap() else spring(.78f, 600f),
                    label = "Wybrana opcja",
                )
            val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.fillMaxWidth(1f / options.size)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = size.width * position * direction
                            val stretch = kotlin.math.abs(index - position).coerceAtMost(1f)
                            scaleX = 1f + .08f * stretch
                            scaleY = 1f - .06f * stretch
                        }
                        .glass(CircleShape, .73f, sample = false, dark = false, depth = 2.dp)
                )
            }
        }
        Row {
            options.forEachIndexed { i, name ->
                val selected = i == index
                Box(
                    Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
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
            .glass(CircleShape, .48f, sample = search, dark = color == White)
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
                        Round(Icons.Rounded.Close, "Zamknij", onClick = close)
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
                        else Round(Icons.Rounded.Check, "Zapisz", onClick = done)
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
