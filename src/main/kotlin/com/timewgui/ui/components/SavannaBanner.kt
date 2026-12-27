package com.timewgui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.sin
import kotlin.time.Duration.Companion.minutes

private const val SUNRISE = 6f
private const val SUNSET = 19.5f

/** Hour shown when the landscape doesn't follow the clock: the sun just above the horizon. */
internal const val FIXED_HOUR = 18.4f

/** Colors of the landscape at one time of day. */
internal data class SavannaSky(
    val top: Color,
    val horizon: Color,
    val hills: Color,
    val ground: Color,
    val trees: Color,
    /** 0 = no stars, 1 = all. */
    val stars: Float,
)

/** Hour of the day to look. In between, colors are mixed. The last entry equals the first, one day later. */
private val Skies = listOf(
    0f to SavannaSky(Color(0xFF0B1230), Color(0xFF2A3363), Color(0xFF151A38), Color(0xFF0E1122), Color(0xFF05070F), 1f),
    4.8f to SavannaSky(Color(0xFF141C44), Color(0xFF4A3E6E), Color(0xFF1E2042), Color(0xFF141527), Color(0xFF07080F), 0.8f),
    6.3f to SavannaSky(Color(0xFF4F6299), Color(0xFFF2A37E), Color(0xFF6B4F62), Color(0xFF4F3828), Color(0xFF1E1410), 0f),
    8.5f to SavannaSky(Color(0xFF5B9FCC), Color(0xFFF7DDAE), Color(0xFF93906F), Color(0xFFB98C45), Color(0xFF3A2E17), 0f),
    12.5f to SavannaSky(Color(0xFF3D8CC8), Color(0xFFCDE5EC), Color(0xFF8FA07A), Color(0xFFCB9F4E), Color(0xFF3F3A1C), 0f),
    16.5f to SavannaSky(Color(0xFF5E9AC2), Color(0xFFF6D591), Color(0xFF9A8558), Color(0xFFBC8638), Color(0xFF35240F), 0f),
    18.4f to SavannaSky(Color(0xFFD4760A), Color(0xFFF5C84A), Color(0xFF8A4E1C), Color(0xFF4A2C14), Color(0xFF1A0F08), 0f),
    19.8f to SavannaSky(Color(0xFF3B2C60), Color(0xFFCB6240), Color(0xFF45294A), Color(0xFF241520), Color(0xFF0D0709), 0.3f),
    21.3f to SavannaSky(Color(0xFF0F1738), Color(0xFF343A6A), Color(0xFF191D3C), Color(0xFF101325), Color(0xFF05070F), 1f),
    24f to SavannaSky(Color(0xFF0B1230), Color(0xFF2A3363), Color(0xFF151A38), Color(0xFF0E1122), Color(0xFF05070F), 1f),
)

internal fun savannaSkyAt(hour: Float): SavannaSky {
    val h = hour.coerceIn(0f, 24f)
    val next = Skies.indexOfFirst { it.first >= h }.coerceAtLeast(1)
    val (fromHour, from) = Skies[next - 1]
    val (toHour, to) = Skies[next]
    val t = (h - fromHour) / (toHour - fromHour)
    return SavannaSky(
        top = lerp(from.top, to.top, t),
        horizon = lerp(from.horizon, to.horizon, t),
        hills = lerp(from.hills, to.hills, t),
        ground = lerp(from.ground, to.ground, t),
        trees = lerp(from.trees, to.trees, t),
        stars = from.stars + (to.stars - from.stars) * t,
    )
}

/** How far the sun or moon is on its way across the sky, from 0 (rising) to 1 (setting), and which of the two it is. */
internal fun skyBodyAt(hour: Float): Pair<Boolean, Float> =
    if (hour in SUNRISE..SUNSET) {
        true to (hour - SUNRISE) / (SUNSET - SUNRISE)
    } else {
        val night = 24f - SUNSET + SUNRISE
        false to ((hour - SUNSET + 24f) % 24f) / night
    }

/** The savanna landscape. With [followsClock] its light, sun, moon and stars match the time of day. Decorative. */
@Composable
fun SavannaBanner(followsClock: Boolean, modifier: Modifier = Modifier) {
    val hour by produceState(if (followsClock) currentHour() else FIXED_HOUR, followsClock) {
        value = if (followsClock) currentHour() else FIXED_HOUR
        while (followsClock) {
            delay(1.minutes)
            value = currentHour()
        }
    }
    val sky = remember(hour) { savannaSkyAt(hour) }
    Canvas(modifier = modifier.clipToBounds()) { drawSavanna(sky, hour) }
}

private fun currentHour(): Float = LocalTime.now().toSecondOfDay() / 3600f

private fun DrawScope.drawSavanna(sky: SavannaSky, hour: Float) {
    val w = size.width
    val h = size.height
    val horizon = h * 0.74f

    drawRect(Brush.verticalGradient(listOf(sky.top, sky.horizon), startY = 0f, endY = horizon))

    if (sky.stars > 0f) {
        // Fixed positions that look random
        for (i in 0 until 90) {
            val x = (i * 0.6180340f % 1f) * w
            val y = (i * 0.7548777f % 1f) * horizon * 0.85f
            drawCircle(Color.White.copy(alpha = sky.stars * (0.35f + (i % 5) * 0.13f)), (0.6f + i % 3 * 0.35f).dp(this), Offset(x, y))
        }
    }

    val (isSun, way) = skyBodyAt(hour)
    val body = Offset(w * (0.08f + 0.84f * way), horizon - sin(way * PI).toFloat() * horizon * 0.78f)
    if (isSun) {
        drawCircle(Color(0xFFFFE9A8).copy(alpha = 0.35f), h * 0.2f, body)
        drawCircle(Color(0xFFFFF1C2), h * 0.135f, body)
    } else {
        val radius = h * 0.095f
        val disc = Path().apply { addOval(Rect(body, radius)) }
        val shadow = Path().apply { addOval(Rect(body + Offset(radius * 0.55f, -radius * 0.25f), radius)) }
        drawPath(Path.combine(PathOperation.Difference, disc, shadow), Color(0xFFE9ECF5))
    }

    val hills = Path().apply {
        moveTo(0f, horizon)
        cubicTo(w * 0.10f, horizon - h * 0.10f, w * 0.20f, horizon - h * 0.13f, w * 0.34f, horizon - h * 0.02f)
        cubicTo(w * 0.50f, horizon - h * 0.02f, w * 0.60f, horizon - h * 0.20f, w * 0.72f, horizon - h * 0.18f)
        cubicTo(w * 0.84f, horizon - h * 0.16f, w * 0.90f, horizon - h * 0.04f, w, horizon - h * 0.06f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(hills, sky.hills)
    drawRect(sky.ground, Offset(0f, horizon), Size(w, h - horizon))

    acacia(Offset(w * 0.13f, h * 0.90f), h * 0.62f, sky.trees)
    acacia(Offset(w * 0.27f, h * 0.80f), h * 0.30f, sky.trees)
    acacia(Offset(w * 0.66f, h * 0.79f), h * 0.26f, sky.trees)
    acacia(Offset(w * 0.86f, h * 0.93f), h * 0.72f, sky.trees)

    // Grass in front
    var x = 0f
    var i = 0
    while (x < w) {
        val blade = h * (0.05f + (i * 0.6180340f % 1f) * 0.07f)
        val lean = ((i * 0.7548777f % 1f) - 0.5f) * blade
        drawLine(sky.trees, Offset(x, h), Offset(x + lean, h - blade), 1.2f.dp(this), StrokeCap.Round)
        x += 5f.dp(this)
        i++
    }
}

/** An umbrella acacia standing on [foot]: a trunk that forks into spread branches under a wide, flat crown. */
private fun DrawScope.acacia(foot: Offset, height: Float, color: Color) {
    val fork = foot - Offset(0f, height * 0.42f)
    val crown = foot.y - height * 0.80f
    val spread = height * 0.72f
    val trunk = Stroke(width = height * 0.055f, cap = StrokeCap.Round)
    val branch = Stroke(width = height * 0.028f, cap = StrokeCap.Round)
    drawPath(
        Path().apply {
            moveTo(foot.x, foot.y)
            quadraticTo(foot.x + height * 0.05f, foot.y - height * 0.2f, fork.x, fork.y)
        },
        color, style = trunk
    )
    for (side in listOf(-0.72f, -0.32f, 0.18f, 0.62f)) {
        drawPath(
            Path().apply {
                moveTo(fork.x, fork.y)
                quadraticTo(fork.x + spread * side * 0.35f, crown + height * 0.16f, fork.x + spread * side, crown)
            },
            color, style = branch
        )
    }
    // Three flat layers make the crown
    for ((dx, dy, width) in listOf(Triple(0f, 0f, 2f), Triple(-0.38f, -0.07f, 1.05f), Triple(0.30f, -0.10f, 1.2f))) {
        val layer = Size(spread * width, height * 0.15f)
        drawOval(color, Offset(foot.x + spread * dx - layer.width / 2, crown + height * dy - layer.height * 0.7f), layer)
    }
}

private fun Float.dp(scope: DrawScope): Float = this * scope.density
