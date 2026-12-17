package pl.hibanax.luma

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withTranslation
import kotlin.math.*

/** A small local texture for inspecting edge bending, with a bright and dark region in one view. */
internal fun previewBackdrop(wallpaper: Backdrop, grid: Boolean): Backdrop {
    val bitmap = createBitmap(760, 208)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (grid) {
        for (row in 0..6) for (col in 0..23) {
            paint.color = if ((row + col) % 2 == 0) 0xff273354.toInt() else 0xfff0f3ff.toInt()
            canvas.drawRect(32f * col, 32f * row, 32f * col + 32f, 32f * row + 32f, paint)
        }
    } else {
        canvas.withTranslation(760f, 0f) {
            rotate(90f)
            val paper = wallpaper.image
            val w = max(208f, 760f * paper.width / paper.height)
            drawBitmap(paper, null, RectF(104f - w / 2, 0f, 104f + w / 2, 760f), paint)
        }
        // Foreground calibration marks are part of the preview's backing, not the lens.
        paint.style = Paint.Style.STROKE
        canvas.rotate(-21f, 380f, 104f)
        for (i in -8..8) {
            paint.strokeWidth = if (i % 3 == 0) 13f else 4f
            paint.color = if (i % 3 == 0) 0xd3394776.toInt() else 0xd9ffffff.toInt()
            val x = 380f + i * 46f
            canvas.drawLine(x, -180f, x, 390f, paint)
        }
    }
    return Backdrop(bitmap, Pictures.frost(bitmap.scale(126, 35, true)), "preview")
}

@Composable
private fun SampleLens() {
    val wallpaper = LocalBackdrop.current ?: return
    val look = LocalLook.current
    var grid by remember { mutableStateOf(false) }
    val sample = remember(wallpaper, grid) { previewBackdrop(wallpaper, grid) }
    var position by remember { mutableFloatStateOf(.5f) }
    var pressed by remember { mutableStateOf(false) }
    val settling =
        animateFloatAsState(
            position,
            if (look.still || pressed) snap() else spring(.67f, 295f),
            label = "Próba szkła",
        )
    val following =
        animateFloatAsState(
            position,
            if (look.still) snap() else spring(.84f, 135f),
            label = "Ślad soczewki",
        )
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.fillMaxWidth()
            .height(100.dp)
            .clip(shape)
            .testTag("glass-preview")
            .clickable(onClickLabel = "Zmień tło podglądu") { grid = !grid }
            .semantics {
                contentDescription = "Podgląd szkła"
                stateDescription = if (grid) "Szachownica" else "Tapeta z liniami"
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { pressed = true },
                    onDragCancel = {
                        pressed = false
                        position = .5f
                    },
                    onDragEnd = {
                        pressed = false
                        position = .5f
                    },
                ) { e, _ ->
                    e.consume()
                    position = ((e.position.x / size.width - .17f) / .66f).coerceIn(0f, 1f)
                }
            }
    ) {
        Image(
            sample.image.asImageBitmap(),
            null,
            Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        CompositionLocalProvider(LocalBackdrop provides sample) {
            Box(
                Modifier.matchParentSize()
                    .glass(
                        shape,
                        .015f,
                        dark = LocalDim.current,
                        interactive = false,
                        lifted = pressed,
                        localTexture = true,
                        region = { size ->
                            val diameter = min(size.height * .79f, size.width * .31f)
                            val run = size.width - diameter - size.height * .28f
                            val x = size.height * .14f + run * settling.value.coerceIn(0f, 1f)
                            val y = (size.height - diameter) / 2f
                            val delta =
                                if (look.still || look.simpleGlass || look.solid) 0f
                                else (following.value - settling.value) * run
                            // Merge spacing is a quarter of the diameter, so the drops share
                            // one bridge up to about 1.13 diameters and visibly part beyond.
                            LensRegion(
                                Rect(x, y, x + diameter, y + diameter),
                                delta.coerceIn(-diameter * 1.3f, diameter * 1.3f),
                            )
                        },
                    )
            )
        }
    }
}

@Composable
private fun Setting(
    label: String,
    value: Float,
    enabled: Boolean,
    description: String = label,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Text("${(100*value).roundToInt()}%", fontWeight = FontWeight.SemiBold)
        }
        GlassSlider(value, onChange, Modifier.semantics { contentDescription = description }, enabled)
    }
}

@Composable
internal fun MaterialSettings(draft: Look, change: (Look) -> Unit) {
    SampleLens()
    Note("Przesuń soczewkę po wzorze. Dotknij tła, by przełączyć na szachownicę lub tapetę.")
    Setting("Krycie szkła", draft.opacity, !draft.solid) { change(draft.copy(opacity = it)) }
    val full = !draft.solid && !draft.simpleGlass
    if (full) {
        Setting("Załamanie światła", draft.refraction, true) { change(draft.copy(refraction = it)) }
        Setting("Rozmycie szkła", draft.diffusion, true) { change(draft.copy(diffusion = it)) }
        Setting("Rozszczepienie barw", draft.dispersion, draft.refraction > 0f) {
            change(draft.copy(dispersion = it))
        }
        Pill("Przywróć ustawienia szkła", Modifier.fillMaxWidth()) {
            val base = Look()
            change(
                draft.copy(
                    opacity = base.opacity,
                    refraction = base.refraction,
                    dispersion = base.dispersion,
                    diffusion = base.diffusion,
                )
            )
        }
    }
    Option(
        "Proste szkło",
        "Bez załamania światła i ruchomych refleksów",
        checked = draft.simpleGlass,
    ) {
        change(draft.copy(simpleGlass = !draft.simpleGlass))
    }
}

/** The control centre's glass: like the rest of Luma, or its own mode and sliders. */
@Composable
internal fun CenterSettings(draft: Look, change: (Look) -> Unit) {
    val own = draft.controlCenter
    Section("Centrum sterowania")
    Option("Własne szkło", "Inne niż w reszcie Lumy", checked = own != null) {
        change(
            draft.copy(
                controlCenter =
                    if (own != null) null
                    else
                        CenterGlass(
                            if (draft.simpleGlass) GlassMode.Simple else GlassMode.Full,
                            draft.opacity,
                            draft.refraction,
                            draft.diffusion,
                            draft.dispersion,
                        )
            )
        )
    }
    if (own == null) return
    if (draft.solid) {
        Note("Ograniczona przezroczystość obejmuje też centrum sterowania.")
        return
    }
    fun set(value: CenterGlass) = change(draft.copy(controlCenter = value))
    Choices(GlassMode.entries.map { it.title }, own.mode.ordinal) {
        set(own.copy(mode = GlassMode.entries[it]))
    }
    val place = " w centrum sterowania"
    Setting("Krycie szkła", own.opacity, own.mode != GlassMode.Solid, "Krycie szkła$place") {
        set(own.copy(opacity = it))
    }
    if (own.mode == GlassMode.Full) {
        Setting("Załamanie światła", own.refraction, true, "Załamanie światła$place") {
            set(own.copy(refraction = it))
        }
        Setting("Rozmycie szkła", own.diffusion, true, "Rozmycie szkła$place") {
            set(own.copy(diffusion = it))
        }
        Setting(
            "Rozszczepienie barw",
            own.dispersion,
            own.refraction > 0f,
            "Rozszczepienie barw$place",
        ) {
            set(own.copy(dispersion = it))
        }
        Note("Kafelki załamują tapetę pod panelem.")
    }
}
