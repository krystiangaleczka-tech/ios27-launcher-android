package pl.hibanax.luma

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import java.time.ZonedDateTime
import kotlin.math.*

// Each drawing occupies a 100 × 100 view box. Cache only the static plate;
// hands and calendar text use the launcher's lifecycle-aware clock.
internal object IconArt {
    private val plates = mutableMapOf<Emblem, Bitmap>()

    @Synchronized
    fun plate(art: Emblem): Bitmap =
        plates.getOrPut(art) {
            val bitmap = createBitmap(256, 256)
            Canvas(bitmap).apply {
                scale(2.56f, 2.56f)
                IconPainter(this).paint(art)
            }
            bitmap
        }
}

private fun rgb(color: Int) = color or (0xff shl 24)

internal class IconPainter(private val c: Canvas) {
    private val pen =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            textAlign = Paint.Align.CENTER
        }
    private val white = 0xffffff
    private val black = 0x12141a

    private fun color(value: Int, alpha: Int = 255) {
        pen.shader = null
        pen.color = rgb(value)
        pen.alpha = alpha
    }

    private fun gradient(y: Int, end: Int, vararg colors: Int) {
        pen.alpha = 255
        pen.shader =
            LinearGradient(
                50f,
                y.toFloat(),
                50f,
                end.toFloat(),
                colors.map(::rgb).toIntArray(),
                null,
                Shader.TileMode.CLAMP,
            )
    }

    private fun light(x: Float, y: Float, radius: Float, vararg colors: Int) {
        pen.alpha = 255
        pen.shader =
            RadialGradient(
                x,
                y,
                radius,
                colors.map(::rgb).toIntArray(),
                null,
                Shader.TileMode.CLAMP,
            )
    }

    private fun base(vararg colors: Int) {
        gradient(0, 100, *colors)
        c.drawRect(0f, 0f, 100f, 100f, pen)
    }

    private fun paper() = base(white, 0xfdfdff, 0xe8ebf2)

    private fun green() = base(0x74f37b, 0x33da5c, 0x02b93d)

    private fun field(l: Int, t: Int, r: Int, b: Int, round: Int = 0) {
        c.drawRoundRect(
            l.toFloat(),
            t.toFloat(),
            r.toFloat(),
            b.toFloat(),
            round.toFloat(),
            round.toFloat(),
            pen,
        )
    }

    private fun dot(x: Number, y: Number, r: Number) =
        c.drawCircle(x.toFloat(), y.toFloat(), r.toFloat(), pen)

    private fun ring(x: Number, y: Number, r: Number, width: Float) {
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = width
        dot(x, y, r)
        pen.style = Paint.Style.FILL
    }

    private fun line(x: Number, y: Number, tx: Number, ty: Number, width: Float) {
        pen.strokeWidth = width
        c.drawLine(x.toFloat(), y.toFloat(), tx.toFloat(), ty.toFloat(), pen)
    }

    private fun path(data: String, stroke: Float = 0f) {
        val p = PathParser.createPathFromPathData(data)
        p.fillType = Path.FillType.EVEN_ODD
        if (stroke > 0f) {
            pen.style = Paint.Style.STROKE
            pen.strokeWidth = stroke
        }
        c.drawPath(p, pen)
        pen.style = Paint.Style.FILL
    }

    private fun text(label: String, x: Float, y: Float, size: Float, weight: Int = 500) {
        pen.typeface = Typeface.create(Typeface.DEFAULT, weight, false)
        pen.textSize = size
        c.drawText(label, x, y, pen)
    }

    private inline fun rotate(angle: Float, block: () -> Unit) {
        c.withRotation(angle, 50f, 50f) { block() }
    }

    private inline fun lifted(block: () -> Unit) {
        c.withTranslation(0f, 1.8f) {
            color(0x0b2754, 36)
            block()
        }
        gradient(16, 87, white, white, 0xe9f3ff)
        block()
    }

    fun paint(art: Emblem) {
        when (art) {
            Emblem.Phone -> {
                green()
                lifted {
                    path(
                        "M18 28 C20 21 24 17 31 16 Q36 15 39 22 L44 34 Q45.5 38 42 41 L37.5 45 Q35 47 37 50 C40 55 45 60 51 63 Q54 65 56 62.5 L60 58 Q63 54.5 68 56.5 L80 62 Q86 65 84 71 C82 79 75 84 67 83 C50 81 20 53 17.5 35 Q17 31 18 28 Z"
                    )
                }
            }
            Emblem.Browser -> compass()
            Emblem.Messages -> {
                green()
                lifted {
                    path(
                        "M12 46 C12 28 29 15 50 15 C71 15 88 28 88 46 C88 65 70 78 49 78 Q45 78 40 77 Q32 84 18 85 Q26 78 27 72 Q12 62 12 46Z"
                    )
                }
            }
            Emblem.VideoCall -> {
                green()
                lifted {
                    field(12, 26, 64, 74, 12)
                    path("M69 40 L83 29 Q89 25 89 32 V68 Q89 75 83 71 L69 60Z")
                }
            }
            Emblem.Music -> {
                paper()
                gradient(18, 83, 0x41434c, 0x09090d, 0x171820)
                path(
                    "M36 28 Q36 24 40 23 L73 16 Q78 15 78 20 V67 C78 82 54 84 54 73 C53 65 60 63 70 61 L70 36 L44 41 V74 C44 89 19 90 19 80 C18 71 27 69 36 68 Z"
                )
            }
            Emblem.Calendar -> paper()
            Emblem.Photos -> petals()
            Emblem.Camera -> lens()
            Emblem.Mail -> {
                base(0x4cbaff, 0x137cf9, 0x035af0)
                lifted { field(11, 23, 89, 77, 9) }
                color(0x1374de, 112)
                path("M13 73 L40 49 M87 73 L60 49", 3.1f)
                color(white)
                path("M13 28 L47 56 Q50 59 53 56 L87 28")
                color(0x0981fe)
                path("M12 29 L45 56 Q50 60 55 56 L88 29", 3.8f)
            }
            Emblem.Notes -> {
                paper()
                gradient(0, 33, 0xffe26b, 0xffb400)
                field(0, 0, 100, 29)
                color(0xbc8b05, 84)
                line(0, 29, 100, 29, 1.4f)
                color(0x9399a8)
                for (i in 0..15) line(6 * i + 4, 35, 6 * i + 6, 35, 1f)
                color(0xb9bec9)
                for (y in 50..90 step 19) line(0, y, 100, y, 1.35f)
            }
            Emblem.Tasks -> {
                paper()
                listOf(0x168afa, 0xff4b3b, 0xfcb818).forEachIndexed { index, hue ->
                    val y = 24 + index * 26
                    color(hue)
                    ring(23, y, 8.5f, 1.7f)
                    dot(23, y, 5.4)
                    color(0xb6bac3)
                    line(41, y, 90, y, 1.8f)
                }
            }
            Emblem.Clock -> dial()
            Emblem.Books -> {
                base(0xffc42c, 0xff890c, 0xf96309)
                lifted {
                    path(
                        "M12 23 Q31 17 48 27 V81 Q30 71 12 77Z M88 23 Q69 17 52 27 V81 Q70 71 88 77Z"
                    )
                }
            }
            Emblem.Weather -> {
                base(0x165bd6, 0x299bfd, 0x73cdfa)
                light(24f, 29f, 33f, 0xfff98a, 0xffd12c, 0xffaa05)
                dot(33, 38, 21)
                gradient(27, 79, white, 0xeef8ff, 0xd4eafa)
                pen.alpha = 239
                path("M30 78 C8 78 7 50 28 49 C32 22 70 21 73 50 C92 51 92 78 74 78Z")
            }
            Emblem.Files -> {
                paper()
                gradient(13, 54, 0x6acfff, 0x006be3)
                path("M12 29 Q12 20 21 20 H37 Q41 20 45 24 L50 29 H80 Q88 29 88 38 V70 H12Z")
                color(0xe9f9ff)
                field(16, 35, 84, 66, 5)
                gradient(38, 82, 0x63d4ff, 0x259cfa, 0x0172ed)
                field(11, 39, 89, 80, 10)
            }
            Emblem.Store -> {
                base(0x2ad5ff, 0x0085fa, 0x1352e8)
                lifted {
                    path(
                        "M20 33 Q20 30 25 30 H75 Q80 30 80 34 L85 76 Q85 84 78 84 H22 Q15 84 15 76Z"
                    )
                    path("M35 32 V28 C35 8 65 8 65 28 V32", 5f)
                }
                color(0x127df0)
                path("M49 40 Q50 39 51 40 L55 51 L67 56 L55 61 L50 73 L45 61 L33 56 L45 51Z")
            }
            Emblem.Maps -> {
                base(0xfaf9e6, 0xfffce9, 0xf6e8ca)
                color(0x68d384)
                path("M0 0 H39 L40 24 L0 40Z M64 66 L100 56 V100 H75Z")
                color(0x82cef9)
                path("M0 98 C43 76 72 26 100 19 V33 Q58 55 18 100 H0Z")
                color(white)
                line(-5, 40, 104, 4, 14f)
                line(27, -5, 59, 105, 14f)
                line(-6, 36, 101, 94, 15f)
                color(0xffbf46)
                line(-5, 40, 104, 4, 7f)
                color(0xb5b7c8)
                line(-3, 38, 99, 93, 4f)
                color(white)
                dot(46, 57, 29)
                gradient(29, 87, 0x20c6ff, 0x007afa, 0x0052d9)
                dot(46, 57, 25)
                color(white)
                path("M46 37 L61 73 L46 65 L31 73Z")
            }
            Emblem.Health -> {
                paper()
                gradient(15, 76, 0xff5d7a, 0xff1a4b, 0xe50332)
                path("M55 30 C40 10 16 28 30 48 Q39 60 55 70 Q73 58 81 45 C92 26 68 11 55 30Z")
            }
            Emblem.Wallet -> {
                base(0x33343a, 0x09090b)
                listOf(0xf5b94c, 0x48cddf, 0x48cb8a, 0xfc654f).forEachIndexed { index, col ->
                    color(col)
                    field(13, 18 + index * 9, 87, 74, 7)
                }
                color(0x6f7078)
                field(9, 53, 91, 86, 9)
                gradient(55, 84, 0x46474c, 0x252629)
                path(
                    "M11 55 H36 C40 55 38 63 50 63 C62 63 60 55 64 55 H89 V75 Q89 84 80 84 H20 Q11 84 11 75Z"
                )
            }
            Emblem.Settings -> gear()
            Emblem.Contacts -> {
                paper()
                listOf(0xfc524d, 0xffac20, 0x25c962, 0x178bff).forEachIndexed { index, col ->
                    color(col)
                    field(86, 10 + index * 20, 103, 30 + index * 20, 4)
                }
                gradient(0, 100, 0xd7d8dd, 0xa0a5ae)
                field(0, 0, 90, 100, 10)
                color(white, 233)
                dot(45, 50, 36)
                gradient(24, 78, 0xb5b9c3, 0x777e8d)
                dot(45, 39, 13)
                path("M20 67 C22 49 68 49 70 67 Q45 94 20 67Z")
            }
            Emblem.Calculator -> {
                base(0x48494f, 0x101115)
                for (i in 0..3) {
                    color(if (i == 3) 0xff9f0c else 0x74757a)
                    dot(31 + 38 * (i % 2), 31 + 38 * (i / 2), 17.5)
                }
                color(white)
                line(23, 31, 39, 31, 3f)
                line(31, 23, 31, 39, 3f)
                line(61, 31, 77, 31, 3f)
                line(25, 63, 37, 75, 3f)
                line(25, 75, 37, 63, 3f)
                line(61, 65, 77, 65, 3f)
                line(61, 73, 77, 73, 3f)
            }
            Emblem.Recorder -> {
                base(0x24242c, 0x020204)
                listOf(5, 9, 16, 8, 22, 32, 14, 9, 5, 11, 16, 25, 11, 8, 15, 8, 4).forEachIndexed {
                    i,
                    r ->
                    color(if (i < 8) 0xff4040 else white)
                    line(i * 5 + 10, 50 - r, i * 5 + 10, 50 + r, 2.4f)
                }
                color(0xff413f)
                line(50, 9, 50, 91, 1.3f)
            }
            Emblem.Video -> {
                base(0x404160, 0x1e1e35, 0x06060a)
                gradient(15, 85, 0x59e0ff, 0x8c74fe, 0xff4c8e)
                path("M30 25 Q30 16 40 21 L80 44 Q89 50 80 56 L40 79 Q30 84 30 75Z")
            }
        }
        // Thin upper highlight, independent of the outline and physical drop shadow.
        pen.shader = LinearGradient(0f, 0f, 0f, 31f, 0x2affffff, 0x00ffffff, Shader.TileMode.CLAMP)
        pen.alpha = 255
        field(0, 0, 100, 31)
    }

    private fun compass() {
        paper()
        light(31f, 16f, 80f, 0x52e6ff, 0x1397ff, 0x1745df)
        dot(50, 50, 43)
        color(white, 224)
        repeat(72) { i ->
            rotate(5f * i) {
                line(50, 10, 50, if (i % 3 == 0) 16 else 13, if (i % 3 == 0) 1.45f else .85f)
            }
        }
        rotate(43f) {
            color(0x001d6f, 76)
            path("M52 11 L59 51 L52 94 L44 52Z")
            color(0xff352e)
            path("M50 8 L58 50 H42 Z")
            color(white)
            path("M50 92 L42 50 H58 Z")
            color(0x54062a, 48)
            path("M50 8 V92 L58 50Z")
            color(white)
            dot(50, 50, 2)
        }
    }

    private fun petals() {
        paper()
        val hues =
            listOf(0xffb200, 0xff650c, 0xfe265a, 0xc034cb, 0x5664ef, 0x09adec, 0x1acb71, 0xcedb00)
        // The soft radial fades leave a small, bright centre.
        for ((i, hue) in hues.withIndex()) rotate(45f * i) {
            pen.shader =
                LinearGradient(
                    50f,
                    8f,
                    50f,
                    49f,
                    intArrayOf(rgb(hue), rgb(hue), hue or (100 shl 24)),
                    null,
                    Shader.TileMode.CLAMP,
                )
            pen.alpha = 205
            field(38, 7, 62, 47, 12)
        }
    }

    private fun lens() {
        base(0xf6f6fa, 0xc2c4cd, 0x989ba4)
        color(0xfafcff)
        dot(50, 51, 39.7)
        gradient(12, 89, 0x383947, 0x030308, 0x45495b)
        dot(50, 50, 39)
        color(0x05060c)
        dot(50, 50, 35.8)
        repeat(4) { i ->
            color(0x424858, 180 - i * 25)
            ring(50, 50, 34f - i * 2.7f, .8f)
        }
        light(51f, 42f, 28f, 0x3f56a9, 0x0d2046, 0x070817, 0x2d3e67)
        dot(50, 50, 23)
        light(53f, 54f, 18f, 0x010109, 0x090c15, 0x122651, 0x110e2a)
        dot(50, 50, 16)
        light(43f, 33f, 12f, 0xe2fcff, 0x49adff, 0x242786, 0x0e142b)
        c.drawOval(31f, 25f, 62f, 41f, pen)
        color(0xa6c8ff, 180)
        path("M40 65 Q53 70 62 57 Q57 73 40 65Z")
        color(white, 188)
        dot(40, 38, 2.4)
        color(0x8383ff, 135)
        dot(59, 63, 3.8)
        color(0x3c393b)
        dot(86, 14, 4.4)
        color(0xfeefb4)
        dot(86, 14, 3.3)
    }

    private fun gear() {
        base(0xfafafa, 0xccced4, 0x8c909b)
        gradient(8, 92, 0x727581, 0xfdfdfe)
        dot(50, 50, 43)
        gradient(16, 87, 0x22242a, 0x484954, 0x10121a)
        dot(50, 50, 40.5)
        repeat(36) { i ->
            rotate(i * 10f) {
                color(0xccccd2)
                line(50, 10, 50, 16, 2.1f)
            }
        }
        gradient(10, 87, white, 0xa0a5b2, 0xecedf3)
        ring(50, 50, 33, 2.6f)
        repeat(24) { i ->
            rotate(i * 15f + 7.5f) {
                color(0xcfd1db)
                line(50, 23, 50, 28, 3.5f)
            }
        }
        gradient(16, 88, 0xe5e5ea, 0x848692, 0xf4f5ff)
        ring(50, 50, 21, 5f)
        repeat(3) { i ->
            rotate(120f * i) {
                color(0xcdd1d7)
                line(50, 29, 50, 47, 5f)
            }
        }
        light(48f, 48f, 10f, 0xc3c6d0, 0x666a79, 0xdbdce6)
        dot(50, 50, 9)
        color(0x262831)
        dot(50, 50, 4)
    }

    private fun dial() {
        paper()
        for (i in 0..59) rotate(6f * i) {
            val major = i % 5 == 0
            color(if (major) black else 0x7d848a)
            line(50, 3.6f, 50, if (major) 9 else 6.6f, if (major) 1.7f else .9f)
        }
        color(black)
        for (i in 1..12) {
            val a = i * Math.PI / 6
            text(
                i.toString(),
                50f + 32.5f * sin(a).toFloat(),
                55.2f - 32.5f * cos(a).toFloat(),
                14.7f,
                590,
            )
        }
    }

    fun live(art: Emblem, now: ZonedDateTime) {
        if (art == Emblem.Calendar) {
            val day =
                listOf("Pon", "Wt", "Śr", "Czw", "Pt", "Sob", "Niedz")[now.dayOfWeek.value - 1]
            color(0xef3029)
            text(day, 50f, 27f, 21f, 560)
            color(0x111216)
            text(now.dayOfMonth.toString(), 50f, 86f, 73f, 360)
        } else if (art == Emblem.Clock) {
            color(black)
            rotate(now.hour * 30f + now.minute * .5f) { line(50, 53, 50, 29, 4.2f) }
            rotate(now.minute * 6f + now.second * .1f) { line(50, 54, 50, 13, 3f) }
            dot(50, 50, 4)
            color(0xff7b05)
            rotate(now.second * 6f) { line(50, 60, 50, 5, 1.65f) }
            dot(50, 50, 2.45)
        }
    }
}
