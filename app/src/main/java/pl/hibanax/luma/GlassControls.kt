package pl.hibanax.luma

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import kotlin.math.abs
import kotlin.math.roundToInt

// Observe the first pointer without consuming clicks, pager swipes or long presses.
private fun Modifier.observeTouch(update: (Offset?) -> Unit) =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            try {
                update(down.position)
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!finger.pressed || finger.isOutOfBounds(size, extendedTouchPadding)) break
                    update(finger.position)
                }
            } finally {
                update(null)
            }
        }
    }

@Composable
private fun lift(held: Boolean): State<Float> =
    animateFloatAsState(
        if (held) 1f else 0f,
        animationSpec = spring(dampingRatio = .72f, stiffness = 520f),
        label = "Uniesienie szkła",
    )

@Composable
internal fun Modifier.liquidTouch(shape: Shape): Modifier {
    val look = LocalLook.current
    if (look.still || look.solid) return this
    var held by remember { mutableStateOf(false) }
    var point by remember { mutableStateOf(Offset.Zero) }
    val amount by lift(held)
    return observeTouch {
        held = it != null
        if (it != null) point = it
    }
        .graphicsLayer {
            val dx = (point.x / size.width.coerceAtLeast(1f) - .5f) * 2f
            val dy = (point.y / size.height.coerceAtLeast(1f) - .5f) * 2f
            val distance = 2.dp.toPx() * amount
            translationX = dx * distance
            translationY = dy * distance
            scaleX = 1f + distance * (1f + abs(dx)) / size.width.coerceAtLeast(1f)
            scaleY = 1f + distance * (1f + abs(dy)) / size.height.coerceAtLeast(1f)
        }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawWithContent {
                drawContent()
                if (amount > 0f) {
                    drawOutline(
                        outline,
                        Brush.radialGradient(
                            listOf(White.copy(.26f), Color.Transparent),
                            center = point,
                            radius = 68.dp.toPx(),
                        ),
                        alpha = amount.coerceAtMost(1f),
                    )
                }
            }
        }
}

@Composable
private fun LensThumb(held: Boolean) {
    val look = LocalLook.current
    val amount by lift(held && !look.still && !look.solid)
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                scaleX = 1f + .27f * amount
                scaleY = 1f + .48f * amount
            }
            .glass(CircleShape, strength = .04f, sample = false, dark = false, depth = 3.dp)
            .drawBehind { drawRect(White.copy(alpha = (1f - amount).coerceIn(0f, 1f))) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    active: Color = Color(0xff087eff),
    gradient: List<Color>? = null,
) {
    var held by remember { mutableStateOf(false) }
    // Material owns dragging, keyboard controls, TalkBack and the slider range.
    Slider(
        value,
        onValueChange,
        modifier.observeTouch { held = it != null }.alpha(if (enabled) 1f else .45f),
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        thumb = { Box(Modifier.size(36.dp, 24.dp)) { LensThumb(held && enabled) } },
        track = {
            val fraction = (value - valueRange.start) / (valueRange.endInclusive - valueRange.start)
            val track =
                Modifier.fillMaxWidth()
                    .height(if (gradient == null) 6.dp else 12.dp)
                    .clip(CircleShape)
            if (gradient != null) Spacer(track.background(Brush.horizontalGradient(gradient)))
            else
                Box(track.background(LocalContentColor.current.copy(.16f))) {
                    Spacer(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(active))
                }
        },
    )
}

@Composable
internal fun GlassSwitch(checked: Boolean, pressed: Boolean, toggle: () -> Unit) {
    val look = LocalLook.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var drag by remember(checked, rtl) { mutableStateOf<Float?>(null) }
    val position by
        animateFloatAsState(
            drag ?: if (checked) 1f else 0f,
            animationSpec = if (look.still || drag != null) snap() else spring(.76f, 520f),
            label = "Położenie przełącznika",
        )
    val travel = 21.dp
    val onToggle by rememberUpdatedState(toggle)
    Box(
        Modifier.size(62.dp, 30.dp)
            .pointerInput(checked, rtl) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = if (checked) 1f else 0f },
                    onDragCancel = { drag = null },
                    onDragEnd = {
                        val target = drag
                        drag = null
                        if (target != null && (target >= .5f) != checked) onToggle()
                    },
                ) { _, delta ->
                    val step = (if (rtl) -delta else delta) / travel.toPx()
                    drag = drag?.let { (it + step).coerceIn(0f, 1f) }
                }
            }
            .background(
                lerp(
                    LocalContentColor.current.copy(.2f),
                    Color(0xff29bd66),
                    position.coerceIn(0f, 1f),
                ),
                CircleShape,
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset { IntOffset((position * travel.toPx()).roundToInt(), 0) }
                .size(35.dp, 24.dp)
        ) {
            LensThumb(pressed || drag != null)
        }
    }
}
