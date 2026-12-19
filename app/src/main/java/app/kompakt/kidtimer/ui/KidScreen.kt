package app.kompakt.kidtimer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.kidtimer.R
import app.kompakt.kidtimer.model.Timer
import com.mudita.mmd.components.text.TextMMD
import kotlinx.coroutines.delay

/** How long a grown-up holds the lock button to leave the kid screen. */
const val HOLD_MS = 3_000L

/** Whether a grown-up is holding the lock button (it leaves after [HOLD_MS]). */
enum class Hold { None, Holding }


/**
 * What the child sees: the timer's name at the top; the disc, as big as fits and centred, emptying as time goes, with
 * the timer's character waiting in its middle; what's left under it in big type ("7 min", then "45 sec"); and, at the
 * top left, the lock button a grown-up holds for three seconds to leave. When the time is up the disc gives way to the timer's character, moving at its own pace (see [Motion]), "All done!", and,
 * while the sound plays, a big black Stop (which ends the timer and closes the screen).
 *
 * [frame] fixes the character's frame (the tests pass one); otherwise it moves. [now] is the clock (the tests pass
 * their own).
 */
@Composable
fun KidScreen(timer: Timer, ringing: Boolean, hold: Hold, onHold: (Hold) -> Unit, onLeave: () -> Unit,
              onStop: () -> Unit, frame: Int? = null, now: () -> Long = System::currentTimeMillis) {
    val shown = faceLeft(timer, now)
    val done = shown <= 0
    val picture = remember(timer.picture) { Pictures.byId(timer.picture) }
    val clock = motionClock(done && frame == null)
    val res = LocalContext.current.resources
    Box(Modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // The name, between the lock button and the edge, so it never runs under the button.
            Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 80.dp), contentAlignment = Alignment.Center) {
                TextMMD(timer.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, fontSize = Type.Label,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // The disc (or picture) and what's left under it, centred in the room there is: as big as the width allows,
            // smaller only when larger text needs the room below.
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val face = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp).aspectRatio(1f)
                if (done) Box(face.padding(28.dp), contentAlignment = Alignment.Center) {
                    if (frame != null) PixelArt(picture, Modifier.fillMaxSize(), frame)
                    else MovingPixelArt(picture, clock, seed = 0, modifier = Modifier.fillMaxSize())
                }
                else Disc(timer.face, shown, face, picture = picture)
                Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                    TextMMD(if (done) stringResource(R.string.all_done) else leftWords(res, shown), style = MaterialTheme.typography.titleLarge.tabular(),
                        fontWeight = FontWeight.Bold, fontSize = 34.sp, maxLines = 1)
                }
            }
            if (ringing) BigButton(stringResource(R.string.stop), filled = true, modifier = Modifier.padding(horizontal = 12.dp).height(64.dp), onClick = onStop)
            // How to leave, said plainly (the on-screen button, not the phone's own lock); while it's held, how it's going.
            val hint = when (hold) {
                Hold.None -> stringResource(R.string.grown_ups_hint)
                Hold.Holding -> stringResource(R.string.keep_holding)
            }
            TextMMD(hint, style = MaterialTheme.typography.bodyLarge, fontSize = Type.Small, textAlign = TextAlign.Center, maxLines = 2,
                modifier = Modifier.fillMaxWidth().padding(start = Space.Margin, end = Space.Margin, top = 12.dp, bottom = 16.dp))
        }
        LockButton(hold, onHold, onLeave)
    }
}

/**
 * The time the face shows, changing only when the wedge visibly moves (a step of about a degree, never more often
 * than every two seconds), so the panel redraws as little as it can.
 */
@Composable
fun faceLeft(timer: Timer?, now: () -> Long): Long {
    var shown by remember(timer) { mutableLongStateOf(timer?.let { it.face.shown(it.left(now())) } ?: 0L) }
    LaunchedEffect(timer) {
        val t = timer ?: return@LaunchedEffect
        val dial = t.face
        while (true) {
            val left = t.left(now())
            shown = dial.shown(left)
            if (left <= 0) break
            delay(dial.nextChangeIn(left) + 5)
        }
    }
    return shown
}

/**
 * The lock button at the top left: a padlock in an outlined key, so it reads as a button on the screen, not the phone's
 * own lock. While it's held it's black and the line below says "Keep holding…"; after [HOLD_MS] it leaves. A tap, or a
 * finger lifted sooner, does nothing. (Leaving with the finger still down is safe: the next screen never saw it land.)
 */
@Composable
private fun LockButton(hold: Hold, onHold: (Hold) -> Unit, onLeave: () -> Unit) {
    val held = hold == Hold.Holding
    val said = stringResource(R.string.lock_button)
    val leave = stringResource(R.string.leave)
    Box(Modifier.size(80.dp)
        .semantics {
            contentDescription = said
            customActions = listOf(CustomAccessibilityAction(leave) { onLeave(); true })
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                onHold(Hold.Holding)
                var lifted = false
                withTimeoutOrNull(HOLD_MS) { waitForUpOrCancellation(); lifted = true }
                onHold(Hold.None)
                if (!lifted) onLeave()
            }
        }, contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(14.dp)
        Box(Modifier.size(52.dp).then(if (held) Modifier.background(Color.Black, shape) else Modifier.border(2.25.dp, Color.Black, shape)),
            contentAlignment = Alignment.Center) {
            Padlock(Modifier.size(26.dp), if (held) Color.White else Color.Black)
        }
    }
}

/** A padlock in lines: a rounded body and its shackle, to the header icons' weight. */
@Composable
fun Padlock(modifier: Modifier, ink: Color = Color.Black) = Canvas(modifier) {
    val w = size.width
    val line = w * 0.085f
    val bodyTop = w * 0.44f
    drawRoundRect(ink, topLeft = Offset(w * 0.12f, bodyTop), size = Size(w * 0.76f, w * 0.52f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.1f), style = Stroke(line))
    val s = w * 0.24f
    drawArc(ink, 180f, 180f, useCenter = false, topLeft = Offset(w / 2 - s, w * 0.06f), size = Size(2 * s, 2 * s), style = Stroke(line))
    drawLine(ink, Offset(w / 2 - s, w * 0.06f + s), Offset(w / 2 - s, bodyTop), line)
    drawLine(ink, Offset(w / 2 + s, w * 0.06f + s), Offset(w / 2 + s, bodyTop), line)
    drawLine(ink, Offset(w / 2, bodyTop + w * 0.17f), Offset(w / 2, bodyTop + w * 0.33f), line, StrokeCap.Round)
}
