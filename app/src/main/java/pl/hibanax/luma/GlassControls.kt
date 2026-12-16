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
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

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

/** Let a layer draw past its parent on every side. Layout and hit testing keep the parent's size. */
private fun Modifier.bleed(x: Dp, y: Dp) = layout { measurable, constraints ->
    val dx = x.roundToPx()
    val dy = y.roundToPx()
    val wide = constraints.maxWidth + 2 * dx
    val tall = constraints.maxHeight + 2 * dy
    val placeable = measurable.measure(Constraints.fixed(wide, tall))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-dx, -dy) }
}

/** The parent's own rectangle inside a layer that bleeds by [x] and [y]. */
private fun Density.inner(size: Size, x: Dp, y: Dp): Rect {
    val dx = x.roundToPx().toFloat()
    val dy = y.roundToPx().toFloat()
    return Rect(dx, dy, size.width - dx, size.height - dy)
}

// LiquidGlassKit's knob for its switch and slider.
private val KnobAtRest = DpSize(37.dp, 24.dp)
private val KnobHeld = DpSize(58.dp, 38.333.dp)
private val KnobTint = Color(.9f, .95f, 1f, .15f)

// Light bends through LiquidGlassKit's knob (index 1.11) and lens (1.1, thinner) much less than
// through its panels (1.5). Shares of the panel's shift by the same bevel model as the shader.
private const val KnobBend = .51f
private const val LensBend = .29f

private fun knobSize(swell: Float, density: Float) =
    Size(
        (KnobAtRest.width.value + (KnobHeld.width.value - KnobAtRest.width.value) * swell) * density,
        (KnobAtRest.height.value + (KnobHeld.height.value - KnobAtRest.height.value) * swell) *
            density,
    )

/** Expand at once, settle back more softly, as UIKit's springs in LiquidGlassKit. */
private fun swellSpec(expanding: Boolean, still: Boolean): AnimationSpec<Float> =
    when {
        still -> snap()
        expanding -> spring(.6f, 480f)
        else -> spring(.7f, 160f)
    }

private fun rubber(value: Float, max: Float) =
    when {
        value < 0f -> -sqrt(-value)
        value > max -> max + sqrt(value - max)
        else -> value
    }

/**
 * Both layers share one frame. The solid white knob fades out while the clear one fades in, as
 * LiquidGlassKit cross-fades its contracted and expanded views. [place] gets the parent's rectangle
 * inside the layer and returns the knob there with the track under it.
 */
@Composable
private fun BoxScope.Knob(
    clear: () -> Float,
    lifted: Boolean,
    x: Dp,
    y: Dp,
    shadow: Boolean,
    place: (Rect) -> LensRegion,
) {
    val backing = LocalBacking.current
    val density = LocalDensity.current
    Box(
        Modifier.matchParentSize()
            .bleed(x, y)
            .graphicsLayer { alpha = clear().coerceIn(0f, 1f) }
            .glass(
                RectangleShape,
                dark = backing.dark,
                interactive = false,
                lifted = lifted,
                tint = backing.coverage,
                wash = KnobTint,
                refraction = KnobBend,
                region = { size ->
                    if (clear() <= .002f) LensRegion(Rect.Zero)
                    else place(density.inner(size, x, y))
                },
            )
    )
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Box(
        Modifier.matchParentSize().bleed(x, y).drawBehind {
            val solid = 1f - clear().coerceIn(0f, 1f)
            if (solid <= 0f) return@drawBehind
            val knob = place(inner(size, x, y)).bounds
            val r = min(knob.width, knob.height) / 2
            if (shadow) {
                // UIKit shadowRadius 5 with opacity .15 is about a 5 dp standard deviation.
                paint.color = android.graphics.Color.argb(solid, 1f, 1f, 1f)
                paint.setShadowLayer(
                    5.dp.toPx() * 1.73f,
                    0f,
                    0f,
                    android.graphics.Color.argb(.15f * solid, 0f, 0f, 0f),
                )
                drawIntoCanvas {
                    it.nativeCanvas.drawRoundRect(
                        knob.left,
                        knob.top,
                        knob.right,
                        knob.bottom,
                        r,
                        r,
                        paint,
                    )
                }
            } else drawRoundRect(White.copy(solid), knob.topLeft, knob.size, CornerRadius(r))
        }
    )
}

/**
 * LiquidGlassKit's lens: a white pill at 30 % while resting, clear glass while lifted. Lifted, it
 * squashes and stretches with the acceleration of the last 0.3 s.
 */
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
    val look = LocalLook.current
    val backing = LocalBacking.current
    val density = LocalDensity.current
    val lifted = drag != null && !look.still && !look.solid && !look.simpleGlass
    val lift =
        animateFloatAsState(
            if (lifted) 1f else 0f,
            if (lifted) spring(.7f, 360f) else spring(.8f, 175f),
            label = "Uniesienie soczewki",
        )
    var area by remember { mutableStateOf(Size.Zero) }
    var squash by remember { mutableFloatStateOf(0f) }
    val lens by rememberUpdatedState(selectedBox)
    LaunchedEffect(lifted) {
        squash = 0f
        if (!lifted) return@LaunchedEffect
        val place = ArrayDeque<Float>()
        val time = ArrayDeque<Long>()
        fun at() = lens(area).bounds.center.x / density.density
        while (true) {
            withFrameNanos { now ->
                place.addLast(at())
                time.addLast(now)
                while (time.first() < now - 300_000_000L) {
                    place.removeFirst()
                    time.removeFirst()
                }
                squash = (acceleration(place, time) * .00005f).coerceIn(-.3f, .3f)
            }
            // Still for a whole window: nothing to measure until the lens moves, so frames stop.
            val last = place.last()
            if (place.size > 2 && place.all { it == last }) {
                squash = 0f
                snapshotFlow { at() }.first { it != last }
                place.clear()
                time.clear()
            }
        }
    }
    val pad = 3.dp
    val reach = DpSize(48.dp, 16.dp)
    Box(
        Modifier.fillMaxWidth()
            .testTag("glass-tabs")
            .background(ink.copy(.115f), CircleShape)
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
            .padding(pad)
    ) {
        if (chosen in options.indices) {
            val pill = remember { Path() }
            val rest = remember { Path() }
            val tail = remember { Path() }
            Box(
                Modifier.matchParentSize().onSizeChanged { area = it.toSize() }.drawBehind {
                    val alpha = .3f * (1f - lift.value).coerceIn(0f, 1f)
                    if (alpha <= 0f) return@drawBehind
                    val part = selectedBox(size)
                    val r = CornerRadius(min(part.bounds.width, part.bounds.height) / 2)
                    rest.reset()
                    rest.addRoundRect(RoundRect(part.bounds, r))
                    tail.reset()
                    tail.addRoundRect(RoundRect(part.bounds.translate(part.trail, 0f), r))
                    pill.reset()
                    pill.op(rest, tail, PathOperation.Union)
                    drawPath(pill, White.copy(alpha))
                }
            )
            Box(
                Modifier.matchParentSize()
                    .bleed(reach.width, reach.height)
                    .graphicsLayer { alpha = lift.value.coerceIn(0f, 1f) }
                    .glass(
                        RectangleShape,
                        dark = backing.dark,
                        interactive = false,
                        lifted = lifted,
                        tint = backing.coverage,
                        refraction = LensBend,
                        region = { size ->
                            val inside = density.inner(size, reach.width, reach.height)
                            if (lift.value <= .002f) return@glass LensRegion(Rect.Zero)
                            val part = selectedBox(inside.size)
                            val s = squash
                            val frame = part.bounds.translate(inside.topLeft)
                            val wide = frame.width * (1f + s) / 2
                            val tall = frame.height * (1f - s) / 2
                            val c = frame.center
                            // The control's own tinted pill lies under the lens.
                            val outer = with(density) { inside.inflate(pad.toPx()) }
                            LensRegion(
                                Rect(c.x - wide, c.y - tall, c.x + wide, c.y + tall),
                                part.trail,
                                Rail(outer, ink.copy(.115f).toArgb()),
                            )
                        },
                    )
            )
        }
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
                        color = ink,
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

/** Mean acceleration in dp/s², averaged like LiquidLensView over its sampling window. */
private fun acceleration(place: ArrayDeque<Float>, time: ArrayDeque<Long>): Float {
    if (place.size < 3) return 0f
    var total = 0f
    var count = 0
    var lastSpeed = Float.NaN
    var lastMid = 0.0
    for (i in 1 until place.size) {
        val dt = (time[i] - time[i - 1]) / 1e9
        if (dt <= 0) continue
        val speed = ((place[i] - place[i - 1]) / dt).toFloat()
        val mid = (time[i] + time[i - 1]) / 2e9
        if (!lastSpeed.isNaN() && mid > lastMid) {
            total += ((speed - lastSpeed) / (mid - lastMid)).toFloat()
            count++
        }
        lastSpeed = speed
        lastMid = mid
    }
    return if (count == 0) 0f else total / count
}

/**
 * LiquidGlassKit's switch: a 63 × 28 track with a white 37 × 24 knob that swells into clear glass
 * while touched. A drag moves the knob with the finger and toggles at either end. The row keeps the
 * only switch semantics. A vertical swipe still scrolls the sheet.
 */
@Composable
internal fun GlassToggle(checked: Boolean, source: MutableInteractionSource, toggle: () -> Unit) {
    val current by rememberUpdatedState(checked)
    val change by rememberUpdatedState(toggle)
    val feedback = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val look = LocalLook.current
    val liquid = !look.still && !look.solid && !look.simpleGlass
    val density = LocalDensity.current
    val track = DpSize(63.dp, 28.dp)
    val margin = 2.dp
    val travel = track.width - KnobAtRest.width - margin * 2
    // The knob centre while dragging, in dp along its travel, before the rubber band.
    var drag by remember { mutableStateOf<Float?>(null) }
    // The state the switch shows while dragging. It commits on release.
    var seen by remember { mutableStateOf<Boolean?>(null) }
    var hold by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        var settle: Job? = null
        source.interactions.collect {
            when (it) {
                is PressInteraction.Press -> {
                    settle?.cancel()
                    hold = true
                }
                is PressInteraction.Release -> {
                    // A tap on the row toggles: knob stays large a moment, then settles.
                    feedback.performHapticFeedback(
                        if (current) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                    )
                    settle = launch {
                        delay(200)
                        hold = false
                    }
                }
                is PressInteraction.Cancel -> {
                    settle?.cancel()
                    hold = false
                }
            }
        }
    }
    val on = seen ?: checked
    val held = liquid && (hold || drag != null)
    val swell = animateFloatAsState(if (held) 1f else 0f, swellSpec(held, look.still), label = "Gałka")
    val position =
        animateFloatAsState(
            drag?.let { rubber(it, travel.value) / travel.value } ?: if (on) 1f else 0f,
            if (look.still || drag != null) snap() else spring(1f, 220f),
            label = "Przełącznik",
        )
    val color by
        animateFloatAsState(
            if (on) 1f else 0f,
            if (look.still) snap() else tween(250),
            label = "Kolor przełącznika",
        )
    val fill = lerp(LocalContentColor.current.copy(.24f), Color(0xff27b862), color)
    Box(
        Modifier.size(track)
            .testTag("glass-switch")
            .pointerInput(rtl) {
                var from = false
                var flipped = false
                detectHorizontalDragGestures(
                    onDragStart = {
                        from = current
                        flipped = false
                        seen = current
                        drag = if (current) travel.value else 0f
                    },
                    onDragCancel = {
                        drag = null
                        seen = null
                    },
                    onDragEnd = {
                        // As in UISwitch, a drag that never reached the far end still toggles.
                        val result = if (flipped) seen ?: from else !from
                        if (!flipped)
                            feedback.performHapticFeedback(
                                if (result) HapticFeedbackType.ToggleOn
                                else HapticFeedbackType.ToggleOff
                            )
                        drag = null
                        seen = null
                        if (result != current) change()
                    },
                ) { e, delta ->
                    e.consume()
                    val next = (drag ?: 0f) + (if (rtl) -delta else delta) / density.density
                    drag = next
                    val centre = rubber(next, travel.value)
                    val edge = 5f
                    val state = seen ?: from
                    if (centre <= edge && state || centre >= travel.value - edge && !state) {
                        flipped = true
                        seen = !state
                        feedback.performHapticFeedback(
                            if (state) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                        )
                    }
                }
            }
            .drawBehind { drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2)) }
    ) {
        Knob({ swell.value }, held, 24.dp, 8.dp, shadow = false) { inside ->
            val px = density.density
            val size = knobSize(swell.value, px)
            val along = (margin.value + KnobAtRest.width.value / 2 + position.value * travel.value) * px
            val x = if (rtl) inside.right - along else inside.left + along
            val y = inside.center.y
            LensRegion(
                Rect(x - size.width / 2, y - size.height / 2, x + size.width / 2, y + size.height / 2),
                rail = Rail(inside, fill.toArgb()),
            )
        }
    }
}

/**
 * LiquidGlassKit's slider on top of the native one, which keeps range, keyboard and accessibility
 * actions. The knob swells into clear glass while held, the track stretches when pulled past an
 * end, and each end gives a tick.
 */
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
    val liquid = enabled && !look.still && !look.solid && !look.simpleGlass
    val feedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val touching = pressed || dragged
    // How far the finger is past an end, in dp. The knob follows its square root.
    var beyond by remember { mutableFloatStateOf(0f) }
    var travel by remember { mutableFloatStateOf(0f) }
    val flex =
        if (!liquid) Modifier
        else
            Modifier.pointerInput(Unit) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val point =
                                awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                            if (point == null || !point.pressed) {
                                beyond = 0f
                                continue
                            }
                            val end = min(KnobAtRest.width.toPx() / 2, size.width * .5f)
                            val x = point.position.x
                            beyond = (x - x.coerceIn(end, size.width - end)) / density.density
                        }
                    }
                } finally {
                    beyond = 0f
                }
            }
    val pull = if (beyond < 0f) -sqrt(-beyond) else sqrt(beyond)
    val stretch =
        animateFloatAsState(
            if (liquid) pull else 0f,
            if (touching || !liquid) snap() else spring(.8f, 490f),
            label = "Gumowy tor",
        )
    val overshoot =
        animateFloatAsState(
            if (liquid) pull else 0f,
            if (touching || !liquid) snap() else spring(1f, 220f),
            label = "Powrót suwaka",
        )
    val fraction =
        ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    val shown =
        animateFloatAsState(
            fraction,
            if (look.still || dragged) snap() else spring(1f, 220f),
            label = "Pozycja suwaka",
        )
    var hold by remember { mutableStateOf(false) }
    var drew by remember { mutableStateOf(false) }
    var edge by remember { mutableIntStateOf(0) }
    LaunchedEffect(dragged) { if (dragged) drew = true }
    LaunchedEffect(touching) {
        if (touching) {
            hold = true
            edge = 0
        } else {
            // A tap keeps the knob large a moment. A drag lets it settle at once.
            if (!drew) delay(200)
            hold = false
            drew = false
        }
    }
    val held = liquid && hold
    val swell = animateFloatAsState(if (held) 1f else 0f, swellSpec(held, look.still), label = "Uchwyt suwaka")
    val active =
        if (colors == null) accent
        else {
            val part = fraction * (colors.size - 1)
            val i = min(part.toInt(), colors.size - 2)
            lerp(colors[i], colors[i + 1], part - i)
        }
    val background = LocalContentColor.current.copy(.19f)
    val thickness = if (colors != null) 11.dp else 6.dp
    val changed: (Float) -> Unit = { next ->
        onValueChange(next)
        // Light tick at the start, stronger at the end, as LiquidGlassKit.
        val at =
            ((next - valueRange.start) / (valueRange.endInclusive - valueRange.start))
                .coerceIn(0f, 1f) * travel
        when {
            at <= 2f && edge != -1 -> {
                edge = -1
                feedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
            at >= travel - 2f && edge != 1 -> {
                edge = 1
                feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            at > 4f && at < travel - 4f -> edge = 0
        }
    }
    // Track, fill and knob share one frame, measured from the start edge and then mirrored for RTL.
    fun frame(inside: Rect): Triple<Rect, Float, Float> {
        val px = density.density
        val width = inside.width
        val half = KnobAtRest.width.value / 2 * px
        val pulled = stretch.value * px * if (rtl) -1f else 1f
        val shift = pulled * 3 / 4 - abs(pulled) / 4
        val length = width + abs(pulled) / 2
        val tall = max(2f * px, thickness.value * px - abs(pulled) / 3)
        val centre =
            half + shown.value * (width - 2 * half) + overshoot.value * px * if (rtl) -1f else 1f
        val low = ((centre - half) / (10 * px)).coerceIn(0f, 1f)
        val high = ((width - half - centre) / (10 * px)).coerceIn(0f, 1f)
        val filled = max(0f, centre - shift) * low * high + length * (1 - high)
        fun mirror(x: Float) = if (rtl) inside.right - x else inside.left + x
        val left = min(mirror(shift), mirror(shift + length))
        val line =
            Rect(left, inside.center.y - tall / 2, left + length, inside.center.y + tall / 2)
        return Triple(line, mirror(shift + filled), mirror(centre))
    }
    Box(Modifier.alpha(if (enabled) 1f else .42f)) {
        Slider(
            value,
            changed,
            modifier.then(flex).heightIn(min = 48.dp).onSizeChanged {
                travel = (it.width / density.density - KnobAtRest.width.value).coerceAtLeast(0f)
            },
            enabled = enabled,
            valueRange = valueRange,
            onValueChangeFinished = onValueChangeFinished,
            interactionSource = source,
            thumb = { Spacer(Modifier.size(KnobAtRest)) },
            track = { Spacer(Modifier.fillMaxWidth().height(thickness)) },
        )
        Box(
            Modifier.matchParentSize().drawBehind {
                val (line, split, _) = frame(Rect(Offset.Zero, size))
                val r = CornerRadius(line.height / 2)
                if (colors != null)
                    drawRoundRect(Brush.horizontalGradient(colors), line.topLeft, line.size, r)
                else {
                    drawRoundRect(background, line.topLeft, line.size, r)
                    val start = if (rtl) split else line.left
                    val end = if (rtl) line.right else split
                    // The fill is a pill of its own, ending under the knob.
                    if (end > start)
                        drawRoundRect(accent, Offset(start, line.top), Size(end - start, line.height), r)
                }
            }
        )
        Knob({ swell.value }, held, 24.dp, 4.dp, shadow = true) { inside ->
            val (line, split, x) = frame(inside)
            val size = knobSize(swell.value, density.density)
            val y = inside.center.y
            val rail =
                if (colors != null) Rail(line, active.toArgb())
                else if (rtl) Rail(line, background.toArgb(), accent.toArgb(), split)
                else Rail(line, accent.toArgb(), background.toArgb(), split)
            LensRegion(
                Rect(x - size.width / 2, y - size.height / 2, x + size.width / 2, y + size.height / 2),
                rail = rail,
            )
        }
    }
}
