package pl.hibanax.luma

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import androidx.core.graphics.toColorInt
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.security.MessageDigest
import kotlin.math.*

class Backdrop(val image: Bitmap, val frosted: Bitmap, val source: String) {
    /** Shared by every glass surface, so the wrapper is not rebuilt on each frame. */
    val frostedImage by lazy { frosted.asImageBitmap() }

    fun sample(x: Float, y: Float) =
        image[
            (image.width * x).toInt().coerceIn(0, image.width - 1),
            (image.height * y).toInt().coerceIn(0, image.height - 1),
        ]
}

object Pictures {
    private val cache = android.util.LruCache<String, Bitmap>(4)

    private fun file(c: Context, key: String): File {
        require(hashPattern.matches(key))
        return File(c.filesDir, "$key.jpg")
    }

    fun import(c: Context, uri: Uri): String {
        val bitmap =
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) {
                decoder,
                info,
                _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = min(1f, 2560f / max(w, h))
                decoder.setTargetSize(max(1, (w * scale).toInt()), max(1, (h * scale).toInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        val tmp = File.createTempFile("picked", ".jpg", c.cacheDir)
        try {
            tmp.outputStream().use { require(bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
            val key =
                MessageDigest.getInstance("SHA-256").digest(tmp.readBytes()).joinToString("") {
                    "%02x".format(it)
                }
            require(tmp.renameTo(file(c, key)) || file(c, key).exists())
            return key
        } finally {
            tmp.delete()
        }
    }

    fun exists(c: Context, key: String) =
        key in papers || hashPattern.matches(key) && file(c, key).isFile

    fun source(c: Context, key: String): Bitmap {
        cache.get(key)?.let {
            return it
        }
        val src =
            if (key in papers) silk(key)
            else requireNotNull(BitmapFactory.decodeFile(file(c, key).path))
        cache.put(key, src)
        return src
    }

    fun render(context: Context, p: Paper, width: Int, height: Int): Backdrop {
        val src = source(context, p.source)
        val factor = min(1f, 2560f / max(width, height))
        val w = max(1, (width * factor).roundToInt())
        val h = max(1, (height * factor).roundToInt())
        val scale = max(w.toFloat() / src.width, h.toFloat() / src.height) * p.zoom
        val image = createBitmap(w, h)
        Canvas(image).apply {
            translate((w - src.width * scale) * p.x, (h - src.height * scale) * p.y)
            scale(scale, scale)
            drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        // A small, prefiltered texture can be sampled by all glass surfaces without capturing the
        // screen.
        // A real blur on a low-resolution copy: stretched back to the screen it stays smooth, while
        // a plain 1/30 downscale showed blocks and streaks under the icons.
        val small = image.scale(max(1, w / 4), max(1, h / 4), true)
        val frosted = blurred(small.scale(max(2, w / 10), max(2, h / 10), true), 4, 3)
        return Backdrop(
            if (p.blur) frosted.scale(w, h, true) else image,
            frosted,
            p.source,
        )
    }

    // Original palettes and Bézier contours. Generated once per background, away from the UI
    // thread.
    /** Separable box blur, [passes] times (close to a Gaussian), on a small software bitmap. */
    internal fun blurred(src: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = src.width
        val h = src.height
        val a = IntArray(w * h)
        src.getPixels(a, 0, w, 0, 0, w, h)
        val b = IntArray(w * h)
        fun pass(from: IntArray, to: IntArray, horizontal: Boolean) {
            val lines = if (horizontal) h else w
            val length = if (horizontal) w else h
            val n = 2 * radius + 1
            for (line in 0 until lines) {
                fun at(i: Int): Int {
                    val k = i.coerceIn(0, length - 1)
                    return if (horizontal) line * w + k else k * w + line
                }
                var r = 0
                var g = 0
                var bl = 0
                for (i in -radius..radius) {
                    val c = from[at(i)]
                    r += c shr 16 and 255
                    g += c shr 8 and 255
                    bl += c and 255
                }
                for (i in 0 until length) {
                    to[at(i)] = (255 shl 24) or (r / n shl 16) or (g / n shl 8) or (bl / n)
                    val out = from[at(i - radius)]
                    val inn = from[at(i + radius + 1)]
                    r += (inn shr 16 and 255) - (out shr 16 and 255)
                    g += (inn shr 8 and 255) - (out shr 8 and 255)
                    bl += (inn and 255) - (out and 255)
                }
            }
        }
        repeat(passes) {
            pass(a, b, true)
            pass(b, a, false)
        }
        return createBitmap(w, h).apply { setPixels(a, 0, w, 0, 0, w, h) }
    }

    private fun silk(key: String): Bitmap {
        val shades =
            when (key) {
                // Light champagne and silver folds with a slate base, close to the neutral
                // backgrounds of the reference frames R01 and R37. Own palette and contours.
                "pearl" ->
                    listOf(
                        "6A5444",
                        "E6D2B6",
                        "DDD7CF",
                        "BBAA98",
                        "857881",
                        "F3EEE7",
                        "B2A9AA",
                        "2E2E45",
                    )
                "tide" ->
                    listOf(
                        "062949",
                        "0A89B0",
                        "94EAD5",
                        "00637D",
                        "092041",
                        "40D0DA",
                        "07437B",
                        "081C35",
                    )
                "sand" ->
                    listOf(
                        "4E3933",
                        "AF7966",
                        "FFDAAD",
                        "A87355",
                        "38272B",
                        "E4A178",
                        "52333B",
                        "241C26",
                    )
                else ->
                    listOf(
                        "242047",
                        "885197",
                        "FFAA8A",
                        "CE4C69",
                        "421737",
                        "F78972",
                        "472856",
                        "101329",
                    )
            }.map { "#$it".toColorInt() }
        val bitmap = createBitmap(1260, 2730)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        Canvas(bitmap).apply {
            scale(1.26f, 1.26f)
            fun fill(path: Path?, ax: Float, ay: Float, bx: Float, by: Float, vararg colors: Int) {
                paint.shader =
                    LinearGradient(
                        ax,
                        ay,
                        bx,
                        by,
                        colors.map { shades[it] }.toIntArray(),
                        null,
                        Shader.TileMode.CLAMP,
                    )
                if (path == null) drawRect(0f, 0f, 1000f, 2200f, paint) else drawPath(path, paint)
            }
            fill(null, 150f, -50f, 800f, 1230f, 0, 1, 3, 2)
            val arc =
                Path().apply {
                    moveTo(-10f, 1270f)
                    cubicTo(440f, 790f, 840f, 1160f, 1020f, 130f)
                    lineTo(1020f, 2200f)
                    lineTo(-10f, 2200f)
                    close()
                }
            fill(arc, 260f, 890f, 630f, 1510f, 2, 5, 3, 4)
            val wave =
                Path().apply {
                    moveTo(-50f, 1740f)
                    cubicTo(80f, 1000f, 1030f, 1240f, 1050f, 510f)
                    lineTo(1050f, 2200f)
                    lineTo(-50f, 2200f)
                    close()
                }
            fill(wave, 420f, 1080f, 830f, 1840f, 2, 3, 4, 0)
            for (i in 0..4) {
                val n = i * 18f
                val ribbon =
                    Path().apply {
                        moveTo(-50f, 1950f + n)
                        cubicTo(100f + n, 1260f, 800f + n, 1370f + n, 1110f, 740f + n * 2)
                        lineTo(1110f, 2200f)
                        lineTo(-50f, 2200f)
                        close()
                    }
                fill(
                    ribbon,
                    250f,
                    1330f + n,
                    720f,
                    2020f,
                    if (i == 0) 5 else 6,
                    if (i == 4) 0 else 4,
                    7,
                )
                paint.shader =
                    LinearGradient(
                        0f,
                        1700f,
                        900f,
                        1150f,
                        0x08FFFFFF,
                        0x79FFFFFF,
                        Shader.TileMode.CLAMP,
                    )
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = if (i == 0) 2f else .9f
                drawPath(ribbon, paint)
                paint.style = Paint.Style.FILL
            }
            paint.shader =
                RadialGradient(910f, 550f, 730f, 0x60FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            drawRect(0f, 0f, 1000f, 2200f, paint)
        }
        return bitmap
    }
}

internal enum class WallpaperResult(val label: String) {
    Saved("zapisano"),
    NotAllowed("zmiana zablokowana przez system"),
    Missing("wybierz zdjęcie ponownie"),
    Failed("błąd zapisu"),
}

internal fun Context.writeWallpaper(
    paper: Paper,
    target: Int,
    width: Int,
    height: Int,
): WallpaperResult {
    val manager = getSystemService(android.app.WallpaperManager::class.java)
    return try {
        when {
            !manager.isWallpaperSupported || !manager.isSetWallpaperAllowed ->
                WallpaperResult.NotAllowed
            !Pictures.exists(this, paper.source) -> WallpaperResult.Missing
            else -> {
                val image = Pictures.render(this, paper, width, height).image
                if (manager.setBitmap(image, null, false, target) > 0) WallpaperResult.Saved
                else WallpaperResult.Failed
            }
        }
    } catch (_: SecurityException) {
        WallpaperResult.NotAllowed
    } catch (_: Exception) {
        WallpaperResult.Failed
    }
}
