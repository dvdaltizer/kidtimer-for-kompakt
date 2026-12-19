package app.kompakt.kidtimer.ui

import android.content.res.Resources
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import app.kompakt.kidtimer.R
import app.kompakt.kidtimer.model.Dial
import kotlin.math.cos
import kotlin.math.sin

/**
 * What's left, in words a child hears, in the phone's language: whole minutes rounded up ("7 min"), and under a minute
 * the seconds ("45 sec").
 */
fun leftWords(res: Resources, ms: Long): String =
    if (ms >= Dial.MINUTE) res.getString(R.string.length_min, Dial.minutesLeft(ms).toInt())
    else res.getString(R.string.length_sec, ((ms.coerceAtLeast(0) + 999) / 1000).toInt())

/**
 * The timer's face, drawn to look friendly for a child: a thick round rim, the time left as a solid black slice from the
 * top (anticlockwise, so its edge sweeps clockwise back to the top), round dots around the outside (big ones with the
 * minutes beside them) and, in the middle, the timer's [picture] on a white button, waiting for the end. Black and
 * white only, for the panel's one-bit fast mode. (When the time is up, the kid screen shows the picture big instead.)
 *
 * It fills the width it's given; the rim's radius is what's left inside the dots and [numbers].
 */
@Composable
fun Disc(dial: Dial, shownMs: Long, modifier: Modifier = Modifier, numbers: Boolean = true, picture: Picture? = null) {
    val context = LocalContext.current
    val bold = remember {
        val id = context.resources.getIdentifier("lato_bold", "font", context.packageName)
        (if (id != 0) runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() else null) ?: Typeface.DEFAULT_BOLD
    }
    val marks = remember(dial) { dial.marks() }
    val said = if (shownMs <= 0) stringResource(R.string.times_up)
        else stringResource(R.string.time_left, leftWords(context.resources, shownMs))
    Canvas(modifier.semantics { contentDescription = said }) {
        val c = Offset(size.width / 2, size.height / 2)
        val ring = 4.dp.toPx()
        val gap = 6.dp.toPx()
        val dots = 14.dp.toPx()
        val labelSize = (if (numbers) 23 else 0).dp.toPx()
        val labelRoom = if (numbers) labelSize * 1.45f else 0f
        val r = size.minDimension / 2 - gap - dots - labelRoom
        // The time left.
        val sweep = dial.sweep(shownMs)
        if (sweep > 0f) drawArc(Color.Black, -90f - sweep, sweep, useCenter = true, topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r))
        drawCircle(Color.Black, r, c, style = Stroke(ring))
        fun at(degrees: Float, radius: Float): Offset {
            val a = Math.toRadians(degrees.toDouble())
            return Offset(c.x - radius * sin(a).toFloat(), c.y - radius * cos(a).toFloat())
        }
        // Round dots, not hairline ticks: big ones where a number is, small ones between.
        for (m in marks) drawCircle(Color.Black, (if (m.major) 4.5 else 2.0).dp.toPx(), at(dial.angle(m.ms), r + gap + dots / 2))
        if (numbers) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = bold; textSize = labelSize; color = android.graphics.Color.BLACK; textAlign = Paint.Align.CENTER
            }
            val middle = (paint.descent() + paint.ascent()) / 2
            for (m in marks) {
                val label = m.label ?: continue
                val p = at(dial.angle(m.ms), r + gap + dots + labelRoom / 2)
                drawContext.canvas.nativeCanvas.drawText(label, p.x, p.y - middle, paint)
            }
        }
        // The character in the middle, on a white button ringed in black, over the slice.
        if (picture != null) {
            val hub = r * 0.36f
            drawCircle(Color.White, hub, c)
            drawCircle(Color.Black, hub, c, style = Stroke(3.dp.toPx()))
            val side = hub * 1.3f
            drawPixelArt(picture, 0, Color.Black, Offset(c.x - side / 2, c.y - side / 2), Size(side, side))
        }
    }
}
