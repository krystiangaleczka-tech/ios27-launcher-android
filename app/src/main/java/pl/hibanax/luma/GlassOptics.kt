package pl.hibanax.luma

import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import kotlin.math.*

/**
 * A track painted on the panel under a clear knob, in the same local pixels as [Lens.bounds]. Its
 * ends are round. Left of [split] it shows [left], right of it [right].
 */
internal data class Rail(
    val bounds: Rect,
    val left: Int,
    val right: Int = left,
    val split: Float = bounds.right,
)

/** Coordinates stay in physical pixels. No screen readback or capture of another app. */
internal data class Lens(
    val bounds: Rect,
    val radius: Float,
    val density: Float,
    val origin: Offset,
    val window: IntSize,
    val opacity: Float,
    val dark: Boolean,
    val haze: Float,
    val bend: Float,
    val prism: Float,
    val focus: Offset = bounds.center,
    val lift: Float = 0f,
    val trail: Float = 0f,
    val rail: Rail? = null,
    val wash: Int = 0,
) {
    val shoulder
        get() = min(min(bounds.width, bounds.height) * .34f, density * 17f)

    val diffusion
        get() = haze * (1f - .46f * lift)

    val depth
        get() = bend * shoulder * (.89f + .38f * lift)

    /**
     * Smooth union distance between the leading and trailing drop, as in LiquidGlassKit. Zero while
     * their straight runs overlap, so a stretched pill keeps its outline. Mirrors the shader.
     */
    val spacing: Float
        get() {
            val run = 2f * max(0f, bounds.width / 2 - radius)
            val t = ((abs(trail) - run) / max(radius, .001f)).coerceIn(0f, 1f)
            return .5f * min(bounds.width, bounds.height) / 2 * t * t * (3 - 2 * t)
        }

    val expanded
        get() =
            Rect(
                min(bounds.left, bounds.left + trail),
                bounds.top,
                max(bounds.right, bounds.right + trail),
                bounds.bottom,
            )
}

internal fun interface GlassPainter {
    fun draw(canvas: Canvas, lens: Lens)
}

// Screenshot and print canvases can be software even on a recent Android release.
// Build each painter lazily and retain its shader or buffers with the surface.
internal class SurfacePainter(private val paper: Backdrop) : GlassPainter {
    private val software by lazy(LazyThreadSafetyMode.NONE) { RasterGlass(paper) }
    private val accelerated by
        lazy(LazyThreadSafetyMode.NONE) {
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    OpticalShader(paper)
                } catch (_: IllegalArgumentException) {
                    software
                }
            } else software
        }

    override fun draw(canvas: Canvas, lens: Lens) {
        if (lens.bounds.isEmpty || lens.window.width <= 0 || lens.window.height <= 0) return
        (if (canvas.isHardwareAccelerated) accelerated else software).draw(canvas, lens)
    }
}

/**
 * The two images share UVs. The lip acts like a curved interface between air and glass. Only the
 * image behind the surface goes through this pass. Text, icons and accessibility targets are
 * ordinary Compose children.
 */
@RequiresApi(33)
internal class OpticalShader(private val paper: Backdrop) : GlassPainter {
    private val shader =
        RuntimeShader(OPTICS).apply {
            fun texture(bitmap: android.graphics.Bitmap) =
                BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
                }
            setInputShader("detail", texture(paper.image))
            setInputShader("diffuse", texture(paper.frosted))
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).also { it.shader = shader }

    override fun draw(canvas: Canvas, lens: Lens) =
        with(lens) {
            shader.setFloatUniform(
                "box",
                bounds.center.x,
                bounds.center.y,
                bounds.width / 2,
                bounds.height / 2,
            )
            shader.setFloatUniform("edge", radius, shoulder, depth, density)
            shader.setFloatUniform("finish", opacity, if (dark) 1f else 0f, diffusion, prism)
            shader.setFloatUniform("finger", focus.x, focus.y, lift, trail)
            shader.setFloatUniform(
                "screen",
                origin.x,
                origin.y,
                1f / window.width,
                1f / window.height,
            )
            shader.setFloatUniform(
                "texels",
                paper.image.width.toFloat(),
                paper.image.height.toFloat(),
                paper.frosted.width.toFloat(),
                paper.frosted.height.toFloat(),
            )
            fun colour(name: String, argb: Int) =
                shader.setFloatUniform(
                    name,
                    android.graphics.Color.red(argb) / 255f,
                    android.graphics.Color.green(argb) / 255f,
                    android.graphics.Color.blue(argb) / 255f,
                    android.graphics.Color.alpha(argb) / 255f,
                )
            val line = rail?.bounds ?: Rect.Zero
            shader.setFloatUniform(
                "track",
                line.center.x,
                line.center.y,
                line.width / 2,
                line.height / 2,
            )
            shader.setFloatUniform("cut", rail?.split ?: 0f)
            colour("stripe", rail?.left ?: 0)
            colour("beyond", rail?.right ?: 0)
            colour("wash", wash)
            val area = expanded
            canvas.drawRect(area.left, area.top, area.right, area.bottom, paint)
        }
}

private const val OPTICS =
    """
uniform shader detail;
uniform shader diffuse;
uniform float4 box;
uniform float4 edge;
uniform float4 finish;
uniform float4 finger;
uniform float4 screen;
uniform float4 texels;
uniform float4 stripe;
uniform float4 beyond;
uniform float4 track;
uniform float cut;
uniform float4 wash;

// A rounded contour and its outward unit normal, including the straight runs.
float3 contour(float2 local) {
    float2 delta = abs(local) - (box.zw - edge.xx);
    float2 corner = max(delta, float2(0.0));
    float arc = length(corner);
    float2 axis = delta.x > delta.y ? float2(1.0,0.0) : float2(0.0,1.0);
    float2 direction = arc > 0.0001 ? corner / max(arc,0.0001) : axis;
    return float3(arc + min(0.0,max(delta.x,delta.y)) - edge.x, direction * sign(local));
}

float3 sampleAt(float2 pt, float fog) {
    float2 uv = clamp((screen.xy + pt) * screen.zw, 0.0, 1.0);
    float3 clearColor = detail.eval(uv * texels.xy).rgb;
    float3 softColor = diffuse.eval(uv * texels.zw).rgb;
    return mix(clearColor,softColor,fog);
}

// The track a clear knob rests on. It lies on the panel, above its pigment, and bends at the rim
// like the rest of the backdrop. Zero half size: no track.
float4 railAt(float2 pt) {
    float radius = min(track.z, track.w);
    float2 q = abs(pt - track.xy) - (track.zw - float2(radius));
    float d = length(max(q, float2(0.0))) + min(max(q.x,q.y), 0.0) - radius;
    float4 c = mix(stripe, beyond, smoothstep(-0.5, 0.5, pt.x - cut));
    return float4(c.rgb, c.a * (1.0 - smoothstep(-0.5, 0.5, d)));
}

// LiquidGlassKit's polynomial smooth union. Its exact gradient is the same mix of both
// gradients, so light and refraction follow one continuous outline instead of two shells.
float4 coalesce(float3 a, float3 b, float k) {
    float h = k > 0.0 ? clamp(0.5 + 0.5*(b.x-a.x)/k, 0.0, 1.0) : step(a.x, b.x);
    float2 n = mix(b.yz, a.yz, h);
    return float4(mix(b.x, a.x, h) - k*h*(1.0-h), n / max(length(n), 0.0001), h);
}

half4 main(float2 pixel) {
    float2 p = pixel - box.xy;
    float3 hit = contour(p);
    float2 middle = box.xy;
    if (abs(finger.w) > 0.001) {
        // The trailing volume is a second drop of the same glass. Each drop refracts around
        // its own centre and both share one bridge while they are within merge spacing.
        // Overlapping straight runs already form one longer pill, so smoothing starts only
        // once a notch appears and a stretched pill keeps its outline. Keep in step with
        // Lens.spacing, which the software path uses.
        float run = 2.0*max(0.0, box.z-edge.x);
        float spacing = 0.5*min(box.z,box.w) *
                        smoothstep(run, run+max(edge.x,0.001), abs(finger.w));
        float4 joined = coalesce(hit, contour(p - float2(finger.w,0.0)), spacing);
        hit = joined.xyz;
        middle = box.xy + float2(finger.w*(1.0-joined.w), 0.0);
    }
    float mask = 1.0 - smoothstep(-0.65,0.65,hit.x);
    if (mask < 0.001) return half4(0.0);
    float inset = max(0.0,-hit.x);
    float lip = 1.0 - smoothstep(0.0,edge.y,inset);
    float2 n = hit.yz;
    float lift = finger.z;

    // Tangential travel through the curved bevel compared with air, for n=1.48.
    float sine = lip * 0.89;
    float offset = edge.z * sine * (inversesqrt(1.0-sine*sine) - inversesqrt(2.1904-sine*sine));
    float2 local = pixel - n * offset - (pixel - middle + (middle-finger.xy)*lift*0.42) *
                   ((0.016 + 0.044*lift) * edge.z / max(edge.y,0.01));
    float fog = finish.z * (1.0 - 0.42*lip);
    float3 rgb = sampleAt(local,fog);
    if (offset > 0.03 && finish.w > 0.0) {
        float2 split = n * min(2.7*edge.w, offset * 0.18) * finish.w;
        rgb.r = sampleAt(local+split, fog).r;
        rgb.b = sampleAt(local-split, fog).b;
    }

    // Subtle vibrancy. Keep a little more dark tint behind white glyphs in daylight.
    float value = dot(rgb,float3(0.213,0.715,0.072));
    rgb = mix(float3(value),rgb,1.19 + lift*0.12);
    float opacity = min(1.0, finish.x + 0.16 * finish.y * smoothstep(0.46,0.94,value) * (1.0-finish.x));
    float3 dye = mix(float3(0.976,0.984,1.0),float3(0.078,0.079,0.122),finish.y);
    rgb = mix(rgb,dye,opacity);
    if (track.z > 0.0) {
        float4 line = railAt(local);
        rgb = mix(rgb, line.rgb, line.a);
    }
    rgb = mix(rgb, wash.rgb, wash.a);

    float2 lamp = float2(-0.74,-1.0) + 1.15*lift*(finger.xy-box.xy)/box.zw;
    lamp = lamp / max(0.01,length(lamp));
    float incidence = dot(n,lamp);
    float spot = pow(max(incidence,0.0),5.0) + 0.68 * pow(max(-incidence,0.0),8.0);
    float fresnel = 0.042 + 0.958 * pow(1.0 - sqrt(1.0-sine*sine), 5.0);
    float rim = 1.0 - smoothstep(0.42,1.24,inset/edge.w);
    float shade = lip * (1.0-rim) * (0.14 - 0.07*incidence);
    rgb *= 1.0 - shade;
    float reflection = (0.13+spot*0.86)*rim + lip*(fresnel + spot*0.25);
    float2 cursor = (pixel-finger.xy) / min(106.0*edge.w,box.w + 36.0*edge.w);
    float shine = lift * 0.24 * exp(-dot(cursor,cursor)*2.1);
    float caustic = 1.0-smoothstep(0.0,0.22,abs(lip-0.50));
    reflection += shine + 0.075 * caustic * (0.4+spot) + 0.034 * (1.0-p.y/box.w);
    rgb = mix(rgb,float3(1.0), clamp(reflection,0.0,0.95));
    return half4(clamp(rgb,0.0,1.0)*mask,mask);
}
"""
