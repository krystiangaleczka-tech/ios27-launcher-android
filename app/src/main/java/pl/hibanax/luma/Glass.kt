package pl.hibanax.luma

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.*
import kotlin.math.*

/** A passive observer, including mouse and stylus hover. The real control owns every gesture. */
@Stable
private class Glint {
    var focus by mutableStateOf(Offset.Zero)
    var target by mutableFloatStateOf(0f)
    var inertia by mutableStateOf(Offset.Zero)

    suspend fun observe(scope: PointerInputScope) {
        try {
            scope.awaitPointerEventScope {
                var last = 0L
                var previous = Offset.Zero
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val point = event.changes.singleOrNull()
                    if (
                        point == null ||
                            event.type == PointerEventType.Exit ||
                            event.type == PointerEventType.Release ||
                            (!point.pressed && point.type == PointerType.Touch)
                    ) {
                        target = 0f
                        last = 0L
                        previous = Offset.Zero
                        continue
                    }
                    val pos = point.position
                    val next =
                        Offset(
                            pos.x.coerceIn(0f, size.width.toFloat()),
                            pos.y.coerceIn(0f, size.height.toFloat()),
                        )
                    val dt = point.uptimeMillis - last
                    val speed = if (dt in 1..96) (next - focus) * (16f / dt) else Offset.Zero
                    val acceleration = speed - previous
                    val impulse = (speed + acceleration * .38f) / (density * 23f)
                    inertia = Offset(impulse.x.coerceIn(-1f, 1f), impulse.y.coerceIn(-1f, 1f))
                    last = point.uptimeMillis
                    previous = speed
                    focus = next
                    target = if (point.pressed) 1f else .38f
                }
            }
        } finally {
            target = 0f
        }
    }
}

internal data class Stretch(val scaleX: Float, val scaleY: Float, val x: Float, val y: Float)

/** Deformation is purely visual. Keep layout and the interactive hit region in place. */
internal fun stretch(
    width: Float,
    height: Float,
    density: Float,
    point: Offset,
    impulse: Offset,
    pressure: Float,
): Stretch {
    val dx = (2f * point.x / max(width, 1f) - 1f).coerceIn(-1f, 1f)
    val dy = (2f * point.y / max(height, 1f) - 1f).coerceIn(-1f, 1f)
    val x = abs(dx) * .45f + abs(impulse.x) * .55f
    val y = abs(dy) * .45f + abs(impulse.y) * .55f
    val lift = pressure.coerceIn(-.12f, 1.14f)
    val base = min(1f, 112f * density / max(width, height).coerceAtLeast(1f)) * lift
    return Stretch(
        1f + base * (.045f + x * .077f - y * .052f),
        1f + base * (.045f + y * .077f - x * .052f),
        (dx * 2.7f + impulse.x * 1.65f) * density * lift,
        (dy * 2.7f + impulse.y * 1.65f) * density * lift,
    )
}

internal data class LensRegion(val bounds: Rect, val trail: Float = 0f, val rail: Rail? = null)

/**
 * Pigment of the glass panel a control sits on. A clear knob or lens dyes the wallpaper the same
 * way, so it shows that panel rather than a hole through it. Zero coverage: the wallpaper itself.
 */
internal data class Backing(val dark: Boolean, val coverage: Float)

internal val LocalBacking = staticCompositionLocalOf { Backing(dark = true, coverage = 0f) }

/** Pigment share of a [glass] surface. The opacity control changes pigment only. */
internal fun Look.coverage(strength: Float, sample: Boolean = true, dark: Boolean = true) =
    if (solid) 1f
    else
        (strength +
                (1f - strength) * opacity * (if (dark) .87f else .76f) +
                if (!sample && dark) .08f else 0f)
            .coerceIn(0f, 1f)

/** The look inside the control centre: its own glass settings, if it has them. */
internal fun Look.inCenter(): Look {
    val own = controlCenter ?: return this
    return copy(
        opacity = own.opacity,
        refraction = own.refraction,
        diffusion = own.diffusion,
        dispersion = own.dispersion,
        simpleGlass = own.mode == GlassMode.Simple,
        // Reduced transparency is an accessibility choice. It covers the control centre too.
        solid = solid || own.mode == GlassMode.Solid,
    )
}

/** The control centre's own full glass bends the wallpaper, as glass off a panel does. */
internal val Look.panelGlass
    get() = controlCenter?.mode == GlassMode.Full && !solid

/** Glass on a panel samples the wallpaper too. */
internal val LocalPanelGlass = staticCompositionLocalOf { false }

/**
 * The wallpaper is sampled in window coordinates. Frost fills the middle and a mesh along the real
 * outline bends the sharp wallpaper at the rim. Light on the rim is painted over the children.
 * Without [sample] the surface keeps only its pigment, wash and rim light, for glass on a panel,
 * unless [LocalPanelGlass] asks for the wallpaper there too.
 */
@Composable
internal fun Modifier.glass(
    shape: Shape = RoundedCornerShape(28.dp),
    strength: Float = .4f,
    sample: Boolean = true,
    dark: Boolean = true,
    depth: Dp = 0.dp,
    interactive: Boolean = depth < 10.dp,
    lifted: Boolean = false,
    region: ((Size) -> LensRegion)? = null,
    tint: Float? = null,
    localTexture: Boolean = false,
    wash: Color = Color.Transparent,
    refraction: Float = 1f,
): Modifier {
    val look = LocalLook.current
    val paper = LocalBackdrop.current
    val window = LocalDisplay.current
    val base = if (dark) Color(0xff171825) else Color(0xfffafbff)
    val sampled = sample || LocalPanelGlass.current
    val simple = look.solid || look.simpleGlass
    // Stronger tint for small controls in the panels. Haze, surface curvature and dispersion are
    // independent of the pigment.
    val coverage =
        if (tint != null && !look.solid) tint.coerceIn(0f, 1f)
        else look.coverage(strength, sampled, dark)
    val moving = !simple && !look.still
    val glint = remember { Glint() }
    val pressure =
        animateFloatAsState(
            if (!moving) 0f else if (lifted) 1f else if (interactive) glint.target else 0f,
            if (!moving) snap() else spring(.68f, 520f),
            label = "Nacisk na szkło",
        )
    val impulse =
        animateOffsetAsState(
            if (moving && interactive && glint.target > 0f) glint.inertia else Offset.Zero,
            if (!moving) snap() else spring(.73f, 360f),
            label = "Ruch szkła",
        )
    var origin by remember { mutableStateOf(Offset.Zero) }
    val painter = remember(paper, simple) { if (simple) null else MeshGlass(paper) }
    val motion =
        if (!moving || !interactive) Modifier
        else
            Modifier.pointerInput(glint) { glint.observe(this) }
                .graphicsLayer {
                    val deformation =
                        stretch(
                            size.width,
                            size.height,
                            density,
                            glint.focus,
                            impulse.value,
                            pressure.value,
                        )
                    scaleX = deformation.scaleX
                    scaleY = deformation.scaleY
                    translationX = deformation.x
                    translationY = deformation.y
                }
    return then(motion)
        .then(
            if (depth > 0.dp && !look.solid) Modifier.shadow(depth, shape, clip = false)
            else Modifier
        )
        .clip(shape)
        .onGloballyPositioned { origin = it.positionInRoot() }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val radius =
                when (outline) {
                    is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                    is Outline.Generic -> size.minDimension * .268f
                    else -> 0f
                }
            // The rim follows the real outline, the icon's cubic path included.
            val edge =
                if (painter == null) null else Path().apply { addOutline(outline) }.asAndroidPath()
            val curve =
                (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x
                    ?: (size.minDimension * .2f)
            val image =
                if (!look.solid && simple && sampled) paper?.frosted?.asImageBitmap() else null
            val rim =
                if (simple && !look.solid)
                    Brush.linearGradient(
                        listOf(White.copy(.54f), White.copy(.06f), White.copy(.31f))
                    )
                else null
            onDrawWithContent {
                val part = if (size.isEmpty()) null else region?.invoke(size)
                val frame = part?.bounds ?: Rect(Offset.Zero, size)
                if (size.isEmpty() || frame.isEmpty) {
                    drawContent()
                    return@onDrawWithContent
                }
                val r =
                    if (part == null) min(radius, size.minDimension * .5f)
                    else min(frame.width, frame.height) * .5f
                if (painter == null) {
                    if (image != null && part == null)
                        drawImage(
                            image,
                            dstOffset = IntOffset(-origin.x.roundToInt(), -origin.y.roundToInt()),
                            dstSize = window,
                            filterQuality = FilterQuality.Low,
                        )
                    val corner = CornerRadius(r, r)
                    drawRoundRect(base.copy(coverage), frame.topLeft, frame.size, corner)
                    if (rim != null)
                        drawRoundRect(
                            rim,
                            frame.topLeft,
                            frame.size,
                            corner,
                            style = Stroke(1.35.dp.toPx()),
                        )
                    drawContent()
                } else {
                    // A finger lights the glass under it. A lifted knob or lens does not glow.
                    val lift =
                        if (moving && interactive) pressure.value.coerceIn(0f, 1f) else 0f
                    val focus = if (lift > 0f) glint.focus else frame.center
                    val haze = if (sampled) look.diffusion else .56f + look.diffusion * .44f
                    val lens =
                        Lens(
                            frame,
                            if (part == null) curve else r,
                            density,
                            if (localTexture) Offset.Zero else origin,
                            if (localTexture)
                                IntSize(size.width.roundToInt(), size.height.roundToInt())
                            else window,
                            coverage,
                            dark,
                            haze,
                            look.refraction * refraction,
                            look.dispersion,
                            focus,
                            lift,
                            part?.trail ?: 0f,
                            part?.rail,
                            wash.toArgb(),
                            sampled,
                            if (part == null) edge else null,
                        )
                    drawIntoCanvas { painter.under(it.nativeCanvas, lens) }
                    drawContent()
                    drawIntoCanvas { painter.over(it.nativeCanvas, lens) }
                }
            }
        }
}
