package com.patronhubdevs.modernclock.ui.clock

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner as LifecycleOwnerLocal
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.material3.Text
import com.patronhubdevs.modernclock.core.time.ClockFormat
import com.patronhubdevs.modernclock.data.db.ClockThemeEntity
import com.patronhubdevs.modernclock.ui.theme.fontFamilyFor
import kotlinx.coroutines.delay
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.sin

/** Resolved visual style of a clock face (from a [ClockThemeEntity]). */
data class ClockStyle(
    val face: String,
    val fg: Color,
    val bg: Color,
    val accent: Color,
    val fontFamily: FontFamily,
    val fontScale: Float,
    val animation: String,
    val background: String,
) {
    val isAnalog get() = face.startsWith("ANALOG")
}

fun ClockThemeEntity.toStyle() = ClockStyle(
    face = face, fg = Color(foregroundArgb), bg = Color(backgroundArgb), accent = Color(accentArgb),
    fontFamily = fontFamilyFor(fontKey), fontScale = fontScale, animation = animation, background = background,
)

val DefaultStyle = ClockStyle("DIGITAL_BOLD", Color.White, Color.Black, Color(0xFF7DD3FC), FontFamily.SansSerif, 1f, "FADE", "SOLID")

/**
 * Ticking time source. Updates on the second boundary (or every frame for a smooth second hand) and
 * only while the lifecycle is STARTED, so a backgrounded app does no work.
 */
@Composable
fun rememberNow(perFrame: Boolean = false, zone: ZoneId = ZoneId.systemDefault()): State<ZonedDateTime> {
    val owner = LifecycleOwnerLocal.current
    return produceState(ZonedDateTime.now(zone), perFrame, zone, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = ZonedDateTime.now(zone)
                if (perFrame) androidx.compose.runtime.withFrameMillis { } else delay(1000L - (System.currentTimeMillis() % 1000L))
            }
        }
    }
}

@Composable
fun Modifier.faceBackground(style: ClockStyle): Modifier = when (style.background) {
    "SOLID" -> this.background(style.bg)
    "GRADIENT" -> this.background(Brush.verticalGradient(listOf(style.bg, lerp(style.bg, style.accent, 0.35f))))
    else -> this
}

@Composable
fun ClockFace(style: ClockStyle, now: ZonedDateTime, use24Hour: Boolean, showSeconds: Boolean, modifier: Modifier = Modifier, smoothSeconds: Boolean = true) {
    val a11y = ClockFormat.timeText(now, use24Hour, false)
    if (style.isAnalog) AnalogFace(style, now, showSeconds, smoothSeconds, modifier.semantics { contentDescription = "Clock, $a11y" })
    else DigitalFace(style, now, use24Hour, showSeconds, modifier.semantics { contentDescription = "Clock, $a11y" })
}

@Composable
fun DigitalFace(style: ClockStyle, now: ZonedDateTime, use24Hour: Boolean, showSeconds: Boolean, modifier: Modifier = Modifier) {
    val parts = ClockFormat.timeParts(now, use24Hour)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val stacked = style.face == "DIGITAL_STACKED"
        val divisor = when { stacked -> 2.4f; showSeconds -> 4.4f; else -> 3.2f }
        val size = (maxWidth.value / divisor * style.fontScale).coerceIn(32f, 260f).sp
        val weight = if (style.face == "DIGITAL_THIN") FontWeight.ExtraLight else FontWeight.Bold
        val textStyle = TextStyle(fontFamily = style.fontFamily, fontWeight = weight, fontSize = size, color = style.fg, textAlign = TextAlign.Center)
        val small = TextStyle(fontFamily = style.fontFamily, fontWeight = FontWeight.Medium, fontSize = size * 0.32f, color = style.accent)

        val enter = when (style.animation) {
            "SLIDE" -> slideInVertically { it / 3 } + fadeIn()
            "FADE" -> fadeIn()
            else -> fadeIn(snap())
        }
        val exit = when (style.animation) { "SLIDE" -> slideOutVertically { -it / 3 } + fadeOut(); "FADE" -> fadeOut(); else -> fadeOut(snap()) }

        if (stacked) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(parts.hours, style = textStyle)
                AnimatedContent(parts.minutes, transitionSpec = { enter togetherWith exit }, label = "minutes") { Text(it, style = textStyle.copy(color = style.accent)) }
                if (showSeconds) Text(parts.seconds, style = small)
                parts.amPm?.let { Text(it, style = small) }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                Text(parts.hours + ":", style = textStyle)
                AnimatedContent(parts.minutes, transitionSpec = { enter togetherWith exit }, label = "minutes") { Text(it, style = textStyle) }
                Column(Modifier.padding(start = 6.dp, bottom = (size.value * 0.08f).dp), horizontalAlignment = Alignment.Start) {
                    if (showSeconds) Text(parts.seconds, style = small)
                    parts.amPm?.let { Text(it, style = small) }
                }
            }
        }
    }
}

private fun <T> snap() = androidx.compose.animation.core.snap<T>()

private fun polar(c: Offset, deg: Float, len: Float): Offset {
    val rad = Math.toRadians(deg.toDouble())
    return Offset(c.x + len * sin(rad).toFloat(), c.y - len * cos(rad).toFloat())
}

@Composable
fun AnalogFace(style: ClockStyle, now: ZonedDateTime, showSeconds: Boolean, smooth: Boolean, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    Canvas(modifier.aspectRatio(1f)) {
        val c = center
        val r = size.minDimension / 2f * 0.94f
        val h = now.hour % 12; val m = now.minute; val s = now.second
        val secFloat = if (smooth) s + now.nano / 1_000_000_000f else s.toFloat()
        val minFloat = m + secFloat / 60f
        val hourFloat = h + minFloat / 60f

        drawCircle(style.fg.copy(alpha = 0.07f), r)
        drawCircle(style.fg.copy(alpha = 0.45f), r, style = Stroke(width = r * 0.018f))

        val bar = style.face == "ANALOG_BAR"
        val minimal = style.face == "ANALOG_MINIMAL"
        for (i in 0 until 60) {
            val major = i % 5 == 0
            if (minimal && i % 15 != 0) continue
            if (bar && !major) continue
            val len = when { bar -> r * 0.14f; major -> r * 0.10f; else -> r * 0.04f }
            val w = when { bar -> r * 0.045f; major -> r * 0.025f; else -> r * 0.01f }
            val col = if (major && (bar || i % 15 == 0)) style.accent else style.fg.copy(alpha = if (major) 0.9f else 0.5f)
            drawLine(col, polar(c, i * 6f, r * 0.96f - len), polar(c, i * 6f, r * 0.96f), strokeWidth = w, cap = StrokeCap.Round)
        }
        if (style.face == "ANALOG_CLASSIC") {
            val fontPx = r * 0.15f
            val ts = TextStyle(color = style.fg, fontFamily = style.fontFamily, fontWeight = FontWeight.Medium, fontSize = with(density) { fontPx.toSp() })
            for (n in 1..12) {
                val p = polar(c, n * 30f, r * 0.72f)
                val layout = measurer.measure(n.toString(), ts)
                drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
            }
        }
        val handW = if (minimal) r * 0.018f else r * 0.04f
        drawLine(style.fg, c, polar(c, hourFloat * 30f, r * 0.50f), strokeWidth = handW * 1.3f, cap = StrokeCap.Round)
        drawLine(style.fg, c, polar(c, minFloat * 6f, r * 0.74f), strokeWidth = handW, cap = StrokeCap.Round)
        if (showSeconds) {
            drawLine(style.accent, polar(c, secFloat * 6f + 180f, r * 0.14f), polar(c, secFloat * 6f, r * 0.84f), strokeWidth = r * 0.013f, cap = StrokeCap.Round)
        }
        drawCircle(style.accent, r * 0.035f, c)
    }
}
