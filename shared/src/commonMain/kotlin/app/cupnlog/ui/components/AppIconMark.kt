package app.cupnlog.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

private val IconBackground = Color(0xFFF5EBDD)
private val IconForeground = Color(0xFF8B5E3C)

private data class SteamWispSpec(
    val cx: Float,
    val yBot: Float,
    val yTop: Float,
    val amp: Float,
    val wMax: Float,
    val wTip: Float,
)

private val SteamWisps = listOf(
    SteamWispSpec(cx = 8.9f, yBot = 9.5f, yTop = 5.1f, amp = 0.44f, wMax = 0.48f, wTip = 0.25f),
    SteamWispSpec(cx = 12.0f, yBot = 9.5f, yTop = 4.1f, amp = 0.48f, wMax = 0.52f, wTip = 0.27f),
    SteamWispSpec(cx = 15.1f, yBot = 9.5f, yTop = 5.1f, amp = 0.44f, wMax = 0.48f, wTip = 0.25f),
)

private fun buildWispContour(spec: SteamWispSpec, steps: Int = 24): List<Pair<Float, Float>> {
    val h = spec.yBot - spec.yTop
    val left = ArrayList<Pair<Float, Float>>(steps + 1)
    val right = ArrayList<Pair<Float, Float>>(steps + 1)

    fun sample(t: Float): FloatArray {
        val angle = 2.0 * PI * t
        val x = spec.cx - spec.amp * sin(angle).toFloat()
        val y = spec.yBot - t * h
        val dx = -spec.amp * (2.0 * PI * cos(angle)).toFloat()
        val dy = -h
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val tx = dx / len
        val ty = dy / len
        val nx = ty
        val ny = -tx
        return floatArrayOf(x, y, tx, ty, nx, ny)
    }

    for (i in 0..steps) {
        val t = i.toFloat() / steps
        val s = sample(t)
        val halfW = spec.wTip + (spec.wMax - spec.wTip) * sin(PI * t).pow(0.9).toFloat()
        left.add((s[0] + s[4] * halfW) to (s[1] + s[5] * halfW))
        right.add((s[0] - s[4] * halfW) to (s[1] - s[5] * halfW))
    }

    val topCap = ArrayList<Pair<Float, Float>>(5)
    val top = sample(1f)
    for (k in 1 until 6) {
        val a = (k.toDouble() / 6.0) * PI
        val ca = cos(a).toFloat()
        val sa = sin(a).toFloat()
        topCap.add(
            (top[0] + (top[4] * ca + top[2] * sa) * spec.wTip) to
                (top[1] + (top[5] * ca + top[3] * sa) * spec.wTip),
        )
    }

    val botCap = ArrayList<Pair<Float, Float>>(5)
    val bot = sample(0f)
    for (k in 1 until 6) {
        val a = (k.toDouble() / 6.0) * PI
        val ca = cos(a).toFloat()
        val sa = sin(a).toFloat()
        botCap.add(
            (bot[0] + (-bot[4] * ca - bot[2] * sa) * spec.wTip) to
                (bot[1] + (-bot[5] * ca - bot[3] * sa) * spec.wTip),
        )
    }

    return buildList(left.size + topCap.size + right.size + botCap.size) {
        addAll(left)
        addAll(topCap)
        addAll(right.asReversed())
        addAll(botCap)
    }
}

private val PrecomputedWisps: List<List<Pair<Float, Float>>> = SteamWisps.map { buildWispContour(it) }

/**
 * Pure-vector Cup 'n Log app icon rendered via Compose Canvas (matching
 * `ic_launcher_foreground.xml` and `AppIcon.png` exactly), keeping the Home
 * hero crisp and hardware-antialiased at any screen density on Android & iOS.
 */
@Composable
fun CupnlogAppIconMark(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(22),
        color = IconBackground,
        modifier = modifier,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            fun x(u: Float) = ((u + 4f) / 32f) * size.width
            fun y(v: Float) = ((v + 4f) / 32f) * size.height

            for (contour in PrecomputedWisps) {
                val path = Path().apply {
                    moveTo(x(contour[0].first), y(contour[0].second))
                    for (i in 1 until contour.size) {
                        lineTo(x(contour[i].first), y(contour[i].second))
                    }
                    close()
                }
                drawPath(path, color = IconForeground)
            }

            val bowl = Path().apply {
                moveTo(x(5.2f), y(11.4f))
                lineTo(x(18.8f), y(11.4f))
                lineTo(x(18.8f), y(14.6f))
                cubicTo(x(18.8f), y(18.0f), x(16.0f), y(20.2f), x(12.6f), y(20.2f))
                lineTo(x(11.4f), y(20.2f))
                cubicTo(x(8.0f), y(20.2f), x(5.2f), y(18.0f), x(5.2f), y(14.6f))
                close()
            }
            drawPath(bowl, color = IconForeground)
        }
    }
}
