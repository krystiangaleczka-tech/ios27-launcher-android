package pl.hibanax.luma

import android.content.res.Resources
import android.graphics.*
import android.graphics.drawable.*
import androidx.core.graphics.PathParser

// Synthetic providers for native monochrome, generated and legacy icon tests. Test source set only.
object SampleIcons {
    private val colors =
        listOf("0BA55B", "127DE2", "565AF1", "EE3B65", "272944", "329BCE", "D43948", "159865")
    private val paths =
        listOf(
            "M5 4L9 3L11 8L8 10Q10 14 14 16L16 13L21 15L20 19Q19 22 14 20Q5 16 3 8Q2 5 5 4Z",
            "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12 M6 18L15 15L18 6L9 9Z",
            "M2 7Q2 4 6 4H18Q22 4 22 8V14Q22 18 18 18H10L5 22V18Q2 18 2 15Z",
            "M10 5L21 3V16A4 4 0 1 1 19 13V8L12 9V18A4 4 0 1 1 10 15Z",
            "M2 5H15V19H2Z M17 9L22 6V18L17 15Z",
            "M3 4H21V21H3Z M6 8H18V10H6Z M6 13H10V17H6Z M13 13H17V17H13Z",
            "M3 19L10 8L14 14L17 10L22 19Z M15 5A2 2 0 1 1 19 5A2 2 0 1 1 15 5",
            "M2 7H7L9 4H15L17 7H22V20H2Z M7 13A5 5 0 1 1 17 13A5 5 0 1 1 7 13",
            "M2 5H22V19H2Z M4 7L12 14L20 7L12 11Z",
            "M4 3H20V21H4Z M7 7H17V9H7Z M7 11H17V13H7Z M7 15H14V17H7Z",
            "M3 5H6V8H3Z M3 11H6V14H3Z M3 17H6V20H3Z M9 5H21V8H9Z M9 11H21V14H9Z M9 17H21V20H9Z",
            "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12 M11 5V13L16 16L17 14L13 12V5Z",
            "M2 4Q6 2 11 5V21Q6 18 2 20Z M13 5Q17 2 22 4V20Q18 18 13 21Z",
            "M4 18Q0 14 5 10Q9 1 16 9Q22 9 22 15Q21 18 18 18Z",
            "M2 5H10L13 8H22V20H2Z",
            "M4 7H8Q8 1 12 1Q16 1 16 7H20L21 21H3Z M10 7H14Q14 3 12 3Q10 3 10 7",
            "M12 22Q-3 4 12 2Q27 4 12 22Z M9 9A3 3 0 1 1 15 9A3 3 0 1 1 9 9",
            "M12 21L3 12Q-1 2 8 3Q10 3 12 6Q14 3 17 3Q25 3 21 12Z",
            "M2 4H20V7H5V9H22V20H2Z M16 13H20V16H16Z",
            "M9 2H15L16 5L20 6L22 11L20 13L21 17L17 21L13 20L9 22L5 19L5 16L2 12L4 7L8 6Z M8 12A4 4 0 1 1 16 12A4 4 0 1 1 8 12",
            "M8 7A4 4 0 1 1 16 7A4 4 0 1 1 8 7 M3 21Q3 13 12 13Q21 13 21 21Z",
            "M4 2H20V22H4Z M7 5H17V9H7Z M7 12H10V15H7Z M14 12H17V15H14Z M7 17H10V20H7Z M14 17H17V20H14Z",
            "M2 10H4V14H2Z M6 6H8V18H6Z M10 2H12V22H10Z M14 9H16V15H14Z M18 6H20V18H18Z",
            "M6 3L21 12L6 21Z",
            "M2 13H22L18 19H6Z M11 2V11H4Z M13 4V11H20Z",
            "M3 7H21V19H3Z M6 13A3 3 0 1 1 12 13A3 3 0 1 1 6 13 M15 11H19V13H15Z",
        )

    fun make(n: Int, res: Resources): Drawable {
        val symbol = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        Canvas(symbol).apply {
            translate(38f, 38f)
            scale(116f / 24, 116f / 24)
            val path = PathParser.createPathFromPathData(paths[n])
            path.fillType = Path.FillType.EVEN_ODD
            drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        }
        val foreground = BitmapDrawable(res, symbol)
        if (n == 18 || n == 24) return foreground.apply { setTint(Color.rgb(25, 75, 195)) }
        val bg =
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#" + colors[n % colors.size]),
                    Color.parseColor("#" + colors[n % colors.size]),
                ),
            )
        return if (n % 3 == 0) AdaptiveIconDrawable(bg, foreground)
        else AdaptiveIconDrawable(bg, foreground, BitmapDrawable(res, symbol))
    }
}
