package pl.hibanax.luma

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

@Composable
fun ToolMark(tool: Tool, side: Dp = 27.dp, color: Color = White) {
    val vector =
        when (tool) {
            Tool.Home -> Icons.Rounded.Home
            Tool.Settings -> Icons.Rounded.Settings
            Tool.Alerts -> Icons.Rounded.Notifications
            Tool.Focus -> Icons.Rounded.Person
            else -> null
        }
    if (vector != null) {
        Icon(vector, tool.title, Modifier.size(side), tint = color)
        return
    }
    Canvas(Modifier.size(side).semantics { contentDescription = tool.title }) {
        scale(size.width / 24f, Offset.Zero) {
            val stroke = Stroke(width = 1.95f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Int, y: Int, x2: Int, y2: Int) =
                drawLine(
                    color,
                    Offset(x.toFloat(), y.toFloat()),
                    Offset(x2.toFloat(), y2.toFloat()),
                    stroke.width,
                    StrokeCap.Round,
                )
            fun polygon(vararg points: Int, fill: Boolean = false) {
                val path = Path()
                path.moveTo(points[0].toFloat(), points[1].toFloat())
                for (i in 2 until points.size step 2) path.lineTo(
                    points[i].toFloat(),
                    points[i + 1].toFloat(),
                )
                drawPath(path, color, style = if (fill) Fill else stroke)
            }
            when (tool) {
                Tool.Camera -> {
                    polygon(3, 7, 8, 7, 10, 4, 14, 4, 16, 7, 21, 7, 21, 20, 3, 20, 3, 7)
                    drawCircle(color, 4f, Offset(12f, 13f), style = stroke)
                }
                Tool.Flash -> {
                    polygon(6, 3, 18, 3, 18, 7, 15, 12, 15, 21, 9, 21, 9, 12, 6, 7, 6, 3)
                    line(6, 7, 18, 7)
                    line(12, 13, 12, 16)
                }
                Tool.Network,
                Tool.Wifi -> {
                    drawCircle(color, 1.8f, Offset(12f, 19f))
                    for (r in listOf(6f, 11f, 16f)) drawArc(
                        color,
                        -130f,
                        80f,
                        false,
                        Offset(12f - r, 19f - r),
                        Size(r * 2, r * 2),
                        style = stroke,
                    )
                }
                Tool.Bluetooth -> polygon(6, 6, 17, 17, 11, 22, 11, 2, 17, 7, 6, 18)
                Tool.Data -> {
                    line(8, 3, 8, 20)
                    line(16, 3, 16, 20)
                    polygon(4, 7, 8, 3, 12, 7)
                    polygon(12, 16, 16, 20, 20, 16)
                }
                Tool.Plane ->
                    polygon(
                        2,
                        11,
                        10,
                        8,
                        10,
                        3,
                        12,
                        1,
                        14,
                        3,
                        14,
                        8,
                        22,
                        11,
                        22,
                        14,
                        14,
                        12,
                        14,
                        18,
                        17,
                        20,
                        17,
                        22,
                        12,
                        21,
                        7,
                        22,
                        7,
                        20,
                        10,
                        18,
                        10,
                        12,
                        2,
                        14,
                        fill = true,
                    )
                Tool.Music -> {
                    drawCircle(color, 3.8f, Offset(7f, 17f))
                    drawCircle(color, 3.8f, Offset(17f, 15f))
                    polygon(10, 17, 10, 5, 20, 3, 20, 15)
                    line(10, 8, 20, 6)
                }
                Tool.Clock,
                Tool.Timer -> {
                    val y = if (tool == Tool.Timer) 14 else 12
                    drawCircle(
                        color,
                        if (y == 12) 9.5f else 8f,
                        Offset(12f, y.toFloat()),
                        style = stroke,
                    )
                    polygon(12, y - 5, 12, y, 16, y + 2)
                    if (y == 14) {
                        line(10, 2, 14, 2)
                        line(12, 2, 12, 5)
                        line(19, 7, 21, 5)
                    }
                }
                Tool.Bright -> {
                    drawCircle(color, 5.3f, Offset(12f, 12f))
                    repeat(8) { rotate(45f * it, Offset(12f, 12f)) { line(12, 2, 12, 4) } }
                }
                Tool.Sound -> {
                    polygon(2, 9, 6, 9, 12, 4, 12, 20, 6, 15, 2, 15, fill = true)
                    for (r in listOf(6f, 10f)) drawArc(
                        color,
                        -40f,
                        80f,
                        false,
                        Offset(12f - r, 12f - r),
                        Size(2 * r, 2 * r),
                        style = stroke,
                    )
                }
                else -> Unit
            }
        }
    }
}
