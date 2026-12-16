package pl.hibanax.luma

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.*

/** Two spring responses let the back edge catch up after the leading edge. */
@Composable
private fun slidingLens(
    target: Float,
    dragging: Boolean,
    widthFraction: Float,
): (Size) -> LensRegion {
    val look = LocalLook.current
    val still = look.still || look.solid || look.simpleGlass
    val head =
        animateFloatAsState(
            target,
            if (still || dragging) snap() else spring(.79f, 605f),
            label = "Pozycja soczewki",
        )
    val tail =
        animateFloatAsState(
            target,
            if (still) snap() else spring(.88f, 260f),
            label = "Tył soczewki",
        )
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return { full ->
        val width = full.width * widthFraction
        val distance = full.width - width
        fun left(x: Float) = distance * (if (rtl) 1f - x else x).coerceIn(0f, 1f)
        val start = left(head.value)
        val trail =
            if (still) 0f else (left(tail.value) - start).coerceIn(-width * .94f, width * .94f)
        LensRegion(Rect(start, 0f, start + width, full.height), trail)
    }
}

@Composable
fun Choices(options: List<String>, index: Int, onChange: (Int) -> Unit) {
    if (options.isEmpty()) return
    val n = options.size
    var drag by remember(n) { mutableStateOf<Float?>(null) }
    val chosen = drag?.roundToInt() ?: index
    val changed by rememberUpdatedState(onChange)
    val activeIndex by rememberUpdatedState(index)
    val tick = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val selectedBox = slidingLens((drag ?: index.toFloat()) / max(n - 1, 1), drag != null, 1f / n)
    val ink = LocalContentColor.current
    Box(
        Modifier.fillMaxWidth()
            .testTag("glass-tabs")
            .clip(CircleShape)
            .background(ink.copy(.115f))
            .pointerInput(n, rtl) {
                fun fraction(x: Float): Float {
                    val t = x / size.width
                    return ((if (rtl) 1 - t else t) * n - .5f).coerceIn(0f, n - 1f)
                }
                detectHorizontalDragGestures(
                    onDragStart = { drag = fraction(it.x) },
                    onDragEnd = {
                        val to = drag?.roundToInt()
                        drag = null
                        if (to != null && to != activeIndex) changed(to)
                    },
                    onDragCancel = { drag = null },
                ) { e, _ ->
                    e.consume()
                    val next = fraction(e.position.x)
                    if (next.roundToInt() != drag?.roundToInt())
                        tick.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    drag = next
                }
            }
            .padding(3.dp)
    ) {
        if (chosen in options.indices)
            Box(
                Modifier.matchParentSize()
                    .glass(
                        CircleShape,
                        dark = false,
                        interactive = false,
                        lifted = drag != null,
                        region = selectedBox,
                        tint = if (drag == null) .86f else .62f,
                    )
            )
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, name ->
                Box(
                    Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.RadioButton) { onChange(i) }
                        .semantics { selected = i == index }
                        .padding(3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        name,
                        color = if (chosen == i) Ink else ink,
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

/** The row keeps the only switch semantics. A vertical swipe still scrolls the sheet. */
@Composable
internal fun GlassToggle(checked: Boolean, source: MutableInteractionSource, toggle: () -> Unit) {
    val current by rememberUpdatedState(checked)
    val change by rememberUpdatedState(toggle)
    val pressed by source.collectIsPressedAsState()
    val feedback = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var drag by remember { mutableStateOf<Float?>(null) }
    val value = drag ?: if (checked) 1f else 0f
    val moving = !LocalLook.current.still && !LocalLook.current.simpleGlass
    val raised = moving && (pressed || drag != null)
    val state = slidingLens(value, drag != null, .57f)
    val look = LocalLook.current
    val color by
        animateFloatAsState(
            value,
            if (look.still || drag != null) snap() else spring(1f, 620f),
            label = "Przełącznik",
        )
    val track =
        lerp(LocalContentColor.current.copy(.24f), Color(0xff27b862), color.coerceIn(0f, 1f))
    Box(
        Modifier.size(54.dp, 32.dp)
            .testTag("glass-switch")
            .clip(CircleShape)
            .background(track)
            .pointerInput(rtl) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = if (current) 1f else 0f },
                    onDragCancel = { drag = null },
                    onDragEnd = {
                        val changed = (drag ?: 0f) >= .5f
                        drag = null
                        if (changed != current) change()
                    },
                ) { e, _ ->
                    e.consume()
                    val x = e.position.x / size.width
                    val next = (((if (rtl) 1f - x else x) - .28f) / .44f).coerceIn(0f, 1f)
                    if ((next >= .5f) != ((drag ?: 0f) >= .5f))
                        feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    drag = next
                }
            }
            .padding(3.dp)
    ) {
        Box(
            Modifier.fillMaxSize()
                .glass(
                    CircleShape,
                    dark = false,
                    interactive = false,
                    lifted = raised,
                    region = state,
                    tint = if (raised) .44f else .94f,
                    rail = if (raised) track else Color.Transparent,
                )
        )
    }
}

/** Retain native range, keyboard and accessibility actions with a custom track and thumb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: List<Color>? = null,
    accent: Color = Color(0xff4577ed),
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val dragged by source.collectIsDraggedAsState()
    val look = LocalLook.current
    val mobile = enabled && !look.still && !look.solid && !look.simpleGlass
    val raised = mobile && (pressed || dragged)
    // Let the handle travel slightly past either end while the real value stays clamped.
    var overflow by remember { mutableFloatStateOf(0f) }
    val recoil =
        animateFloatAsState(
            if (mobile) overflow else 0f,
            if (mobile) spring(.65f, 460f) else snap(),
            label = "Powrót suwaka",
        )
    val flex =
        if (!mobile) Modifier
        else
            Modifier.pointerInput(Unit) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val point =
                                awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                            if (point == null || !point.pressed) {
                                overflow = 0f
                                continue
                            }
                            val end = min(19.5.dp.toPx(), size.width * .5f)
                            val x = point.position.x
                            val beyond = x - x.coerceIn(end, size.width - end)
                            val limit = 7.dp.toPx()
                            overflow = limit * beyond / (abs(beyond) + limit * 2f)
                        }
                    }
                } finally {
                    overflow = 0f
                }
            }
    val fraction =
        ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    val lag =
        animateFloatAsState(
            fraction,
            if (look.still) snap() else spring(.85f, 430f),
            label = "Prędkość suwaka",
        )
    val lift =
        animateFloatAsState(
            if (raised) 1f else 0f,
            if (look.still) snap() else spring(.63f, 600f),
            label = "Uchwyt suwaka",
        )
    val active =
        if (colors == null) accent
        else {
            val part = fraction * (colors.size - 1)
            val i = min(part.toInt(), colors.size - 2)
            lerp(colors[i], colors[i + 1], part - i)
        }
    Slider(
        value,
        onValueChange,
        modifier.then(flex).heightIn(min = 48.dp).alpha(if (enabled) 1f else .42f),
        enabled = enabled,
        valueRange = valueRange,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = source,
        thumb = {
            Box(
                Modifier.size(39.dp, 26.dp)
                    .graphicsLayer {
                        val speed = abs(fraction - lag.value).coerceAtMost(.2f)
                        translationX = recoil.value
                        scaleX = 1f + lift.value * (.17f + speed)
                        scaleY = 1f + lift.value * (.2f - speed * .55f)
                    }
                    .glass(
                        CircleShape,
                        dark = false,
                        depth = 3.dp,
                        interactive = false,
                        lifted = raised,
                        rail = active,
                        tint = if (raised) .30f else .92f,
                    )
            )
        },
        track = {
            val background = LocalContentColor.current.copy(.19f)
            Box(
                Modifier.fillMaxWidth()
                    .height(if (colors != null) 11.dp else 6.dp)
                    .clip(CircleShape)
                    .then(
                        if (colors != null) Modifier.background(Brush.horizontalGradient(colors))
                        else Modifier.background(background)
                    )
            ) {
                if (colors == null)
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(accent))
            }
        },
    )
}
