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
import com.timewgui.ui.theme.LocalTimewColors
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.sin
import kotlin.time.Duration.Companion.minutes

private const val SUNRISE = 6f
private const val SUNSET = 19.5f

/** Hour shown when the landscape doesn't follow the clock: the sun just above the horizon. */
internal const val FIXED_HOUR = 18.4f

/** Colors of the landscape at one time of day. The ground is the page itself. */
internal data class SavannaSky(
    val top: Color,
    val horizon: Color,
    val hills: Color,
    /** 0 = no stars, 1 = all. */
    val stars: Float,
)

// Hour of the day to look. In between, colors are mixed. The last entry equals the first, one day later. Each brightness
// has its own skies, so that neither a night sky on a light page nor a midday sky on a dark one dazzles.
private val LightSkies = listOf(
    0f to SavannaSky(Color(0xFFC3CAD8), Color(0xFFE6E4E4), Color(0xFFB9C2BE), 0f),
    4.8f to SavannaSky(Color(0xFFC3CAD8), Color(0xFFE6E4E4), Color(0xFFB9C2BE), 0f),
    6.5f to SavannaSky(Color(0xFFD3D3DE), Color(0xFFF8DEC8), Color(0xFFC6C6B6), 0f),
    9f to SavannaSky(Color(0xFFC2DDE6), Color(0xFFF1F2E6), Color(0xFFC3CFB0), 0f),
    16f to SavannaSky(Color(0xFFC2DDE6), Color(0xFFF1F2E6), Color(0xFFC3CFB0), 0f),
    18.4f to SavannaSky(Color(0xFFF3CB9C), Color(0xFFFBEBCB), Color(0xFFCDBE96), 0f),
    19.8f to SavannaSky(Color(0xFFD9CEDA), Color(0xFFF8DDC9), Color(0xFFC4BDAE), 0f),
    21.3f to SavannaSky(Color(0xFFC3CAD8), Color(0xFFE6E4E4), Color(0xFFB9C2BE), 0f),
    24f to SavannaSky(Color(0xFFC3CAD8), Color(0xFFE6E4E4), Color(0xFFB9C2BE), 0f),
)

private val DarkSkies = listOf(
    0f to SavannaSky(Color(0xFF151B26), Color(0xFF2B3338), Color(0xFF1F2826), 1f),
    4.8f to SavannaSky(Color(0xFF151B26), Color(0xFF2B3338), Color(0xFF1F2826), 1f),
    6.5f to SavannaSky(Color(0xFF39404F), Color(0xFF8A6A5A), Color(0xFF39403A), 0f),
    9f to SavannaSky(Color(0xFF35505C), Color(0xFF7C8468), Color(0xFF3D4A39), 0f),
    16f to SavannaSky(Color(0xFF35505C), Color(0xFF7C8468), Color(0xFF3D4A39), 0f),
    18.4f to SavannaSky(Color(0xFF4C3B50), Color(0xFFB8805A), Color(0xFF3F3A30), 0f),
    19.8f to SavannaSky(Color(0xFF3B3D50), Color(0xFF8A6458), Color(0xFF3A3B38), 0f),
    21.3f to SavannaSky(Color(0xFF151B26), Color(0xFF2B3338), Color(0xFF1F2826), 1f),
    24f to SavannaSky(Color(0xFF151B26), Color(0xFF2B3338), Color(0xFF1F2826), 1f),
)

internal fun savannaSkyAt(hour: Float, dark: Boolean): SavannaSky {
    val skies = if (dark) DarkSkies else LightSkies
    val h = hour.coerceIn(0f, 24f)
    val next = skies.indexOfFirst { it.first >= h }.coerceAtLeast(1)
    val (fromHour, from) = skies[next - 1]
    val (toHour, to) = skies[next]
    val t = (h - fromHour) / (toHour - fromHour)
    return SavannaSky(
        top = lerp(from.top, to.top, t),
        horizon = lerp(from.horizon, to.horizon, t),
        hills = lerp(from.hills, to.hills, t),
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

/** Trees in front and trees far away, which are fainter. */
private class Trees(val near: Color, val far: Color)

private val LightTrees = Trees(near = Color(0xFF556A5C), far = Color(0xFF929F93))
private val DarkTrees = Trees(near = Color(0xFF0A0C0A), far = Color(0xFF151815))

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
    val colors = LocalTimewColors.current
    val sky = remember(hour, colors.isDark) { savannaSkyAt(hour, colors.isDark) }
    Canvas(modifier = modifier.clipToBounds()) {
        drawSavanna(sky, hour, ground = colors.bgPrimary, trees = if (colors.isDark) DarkTrees else LightTrees)
    }
}

private fun currentHour(): Float = LocalTime.now().toSecondOfDay() / 3600f

private fun DrawScope.drawSavanna(sky: SavannaSky, hour: Float, ground: Color, trees: Trees) {
    val w = size.width
    val h = size.height
    val horizon = h * 0.74f

    drawRect(Brush.verticalGradient(listOf(sky.top, sky.horizon), startY = 0f, endY = horizon))

    if (sky.stars > 0f) {
        // Fixed positions that look random
        for (i in 0 until 20) {
            val x = (i * 0.6180340f % 1f) * w
            val y = (i * 0.7548777f % 1f) * horizon * 0.85f
            drawCircle(Color.White.copy(alpha = sky.stars * (0.25f + (i % 5) * 0.1f)), (0.6f + i % 3 * 0.35f).dp(this), Offset(x, y))
        }
    }

    val (isSun, way) = skyBodyAt(hour)
    val body = Offset(w * (0.08f + 0.84f * way), horizon - sin(way * PI).toFloat() * horizon * 0.70f)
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
    acacia(Offset(w * 0.30f, h * 0.80f), h * 0.22f, trees.far)
    acacia(Offset(w * 0.60f, h * 0.76f), h * 0.24f, trees.far)
    acacia(Offset(w * 0.655f, h * 0.75f), h * 0.18f, trees.far)

    // The page itself rises into the picture, so there is no edge between the two
    val rise = Path().apply {
        moveTo(0f, h * 0.84f)
        cubicTo(w * 0.18f, h * 0.72f, w * 0.32f, h * 0.80f, w * 0.50f, h * 0.83f)
        cubicTo(w * 0.68f, h * 0.86f, w * 0.82f, h * 0.70f, w, h * 0.80f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(rise, ground)
    acacia(Offset(w * 0.12f, h * 0.83f), h * 0.52f, trees.near)
    acacia(Offset(w * 0.87f, h * 0.80f), h * 0.62f, trees.near)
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
