package app.kompakt.kidtimer.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.kidtimer.R
import com.mudita.mmd.components.text.TextMMD

// Mudita's building blocks, as in Clearcast's ui/Common.kt: keep the measurements in step (Space.kt).

/**
 * Text sizes measured from Mudita's App Layout on the Kompakt (1 dp = 1.33 px): list labels and the words in
 * buttons both have a 21 px cap height, about 22 sp (Lato); buttons' words are bold.
 */
object Type {
    /** A screen's title, a sheet's title, a finished state's headline: 25 px caps, bold. */
    val Title = 26.sp
    val Label = 22.sp
    val Button = 22.sp
    /** A row's second line (Notes' preview line): 18 px caps. */
    val Small = 19.sp
    /** A name under an icon in the app screen's grid (18 px caps). */
    val Grid = 18.sp
}

/**
 * A word for the header to show in place of its title for a moment ("Volume 70%" as the side keys change it), so
 * nothing new appears and nothing moves.
 */
object HeaderNotice {
    var text by mutableStateOf<String?>(null)
        private set
    private val main = Handler(Looper.getMainLooper())
    private val clear = Runnable { text = null }

    fun show(words: String, forMs: Long = 2_500) {
        text = words
        main.removeCallbacks(clear)
        main.postDelayed(clear, forMs)
    }

    fun hide() {
        main.removeCallbacks(clear)
        text = null
    }
}

/** The header, as in Mudita's own apps: a bold title, plain icons on the right, a thick rule underneath. */
@Composable
fun Header(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    // 3 dp of the row above the middle, so title and ← sit 2 px lower, where Mudita's do.
    Row(Modifier.fillMaxWidth().height(Space.Header).padding(start = if (onBack != null) 0.dp else Space.Margin, end = 8.dp, top = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) BackSlot(onBack)
        TextMMD(HeaderNotice.text ?: title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, fontSize = 26.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) { actions() }
    }
    Box(Modifier.fillMaxWidth().height(Space.Rule).background(Color.Black))
}

/** MuditaOS's ←, [Space.BackSlot] wide; nothing shows while it's pressed, as in Mudita's apps. */
@Composable
fun BackSlot(onBack: () -> Unit) {
    val back = stringResource(R.string.back)
    Box(Modifier.width(Space.BackSlot).fillMaxHeight()
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onBack)
        .semantics { contentDescription = back }, contentAlignment = Alignment.CenterStart) {
        // A long, thin arrow (35 × 31 px, 3 px lines), 25 px from the edge.
        Canvas(Modifier.padding(start = 19.dp).size(width = 26.dp, height = 23.dp)) {
            val w = 2.25.dp.toPx()
            val mid = size.height / 2
            drawLine(Color.Black, Offset(w / 2, mid), Offset(size.width, mid), w, StrokeCap.Square)
            drawLine(Color.Black, Offset(w / 2, mid), Offset(mid, w / 2), w, StrokeCap.Square)
            drawLine(Color.Black, Offset(w / 2, mid), Offset(mid, size.height - w / 2), w, StrokeCap.Square)
        }
    }
}

/** A header icon: a 48 dp target, no pressed look, acting when the finger lifts. */
@Composable
fun PressIcon(description: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.size(48.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) { icon() }
}

/** Mudita's "add": a white plus on a black rounded square. */
@Composable
fun AddSquare(description: String, onClick: () -> Unit) = PressIcon(description, onClick) {
    Box(Modifier.size(34.dp).background(Color.Black, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(18.dp)) {
            val w = 2.dp.toPx()
            drawLine(Color.White, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), w)
            drawLine(Color.White, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), w)
        }
    }
}

/** About: a small "i" in a circle, drawn to the same line as the other header icons. */
@Composable
fun Info(description: String, onClick: () -> Unit) = PressIcon(description, onClick) {
    Canvas(Modifier.size(28.dp)) {
        val w = size.width
        val line = w * 0.085f
        drawCircle(Color.Black, radius = w * 0.44f, center = Offset(w / 2, w / 2), style = Stroke(line))
        drawCircle(Color.Black, radius = line * 0.75f, center = Offset(w / 2, w * 0.30f))
        drawLine(Color.Black, Offset(w / 2, w * 0.45f), Offset(w / 2, w * 0.72f), strokeWidth = line, cap = StrokeCap.Round)
    }
}

/**
 * A word in an outlined box at the top right, as App Layout has "Preview": 36 dp high, a 3 px line, 9 dp corners,
 * the word bold, 10 dp in from the sides.
 */
@Composable
fun HeaderButton(label: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).padding(end = 4.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Box(Modifier.height(36.dp).border(2.25.dp, Color.Black, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center) {
            TextMMD(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = Type.Button, maxLines = 1)
        }
    }
}

/** The fine dotted line Mudita's lists use between rows: black, 3 px on, 2 px off. */
@Composable
fun Dotted(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawLine(Color.Black, Offset(0f, 0.5f), Offset(size.width, 0.5f), strokeWidth = 1f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 2f)))
    }
}

/** A row's dotted divider: from under its text to just short of the scroll bar. */
@Composable
fun RowDivider(start: Dp = Space.Margin) = Dotted(Modifier.padding(start = start, end = Space.DividerEnd))

/**
 * A list row, as Mudita's: [label] left and [value] right on one baseline, and a › when the row opens another screen.
 * A plain row is 64 dp, as Mudita's ([height] makes it shorter where a page must fit).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListRow(label: String, value: String? = null, opens: Boolean = false, height: Dp? = null, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = height ?: Space.Row)
        .then(if (onClick != null) Modifier.combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
            role = Role.Button, onClick = onClick) else Modifier)
        .semantics(mergeDescendants = true) {}
        .padding(end = Space.Margin), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).padding(start = Space.Margin, top = 12.dp, bottom = 12.dp)) {
            TextMMD(label, style = MaterialTheme.typography.titleMedium, fontSize = Type.Label, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).alignByBaseline())
            if (value != null) TextMMD(value, style = MaterialTheme.typography.titleMedium, fontSize = Type.Label, textAlign = TextAlign.End,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp).widthIn(max = 190.dp).alignByBaseline())
        }
        if (opens) Chevron(Modifier.padding(start = 12.dp))
    }
    RowDivider()
}

/** Mudita's ›: a thin chevron, 6 × 13 dp, at the end of a row that opens another screen. */
@Composable
fun Chevron(modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 8.dp, height = 14.dp)) {
        val w = 1.6.dp.toPx()
        drawLine(Color.Black, Offset(w, w), Offset(size.width - w, size.height / 2), w, StrokeCap.Round)
        drawLine(Color.Black, Offset(size.width - w, size.height / 2), Offset(w, size.height - w), w, StrokeCap.Round)
    }
}

/**
 * A key's outline: solid while it can be used, dotted (pure black dots, short gaps) while it can't. Mudita's E Ink
 * guidelines rule out grey and low-contrast disabled states; dots are their suggested way round it (Clock 1.0.3).
 */
fun Modifier.outline(enabled: Boolean, width: Dp, shape: Shape): Modifier =
    if (enabled) border(width, Color.Black, shape)
    else drawBehind {
        val w = width.toPx()
        val o = shape.createOutline(androidx.compose.ui.geometry.Size(size.width - w, size.height - w), layoutDirection, this)
        translate(w / 2, w / 2) {
            drawOutline(o, Color.Black, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w, w * 1.4f))))
        }
    }

/**
 * A full-width button as in Mudita's sheets: 48 dp high, a 3 px line and rounded corners, the word bold. [filled] is
 * the black one (a screen's one commit). While it can't be used it's outlined in dots, never faded.
 */
@Composable
fun BigButton(label: String, filled: Boolean = false, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.fillMaxWidth().height(48.dp)
        .then(if (filled && enabled) Modifier.background(Color.Black, shape) else Modifier.outline(enabled, 2.25.dp, shape))
        .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        TextMMD(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = Type.Button, maxLines = 1,
            overflow = TextOverflow.Ellipsis, color = if (filled && enabled) Color.White else Color.Black)
    }
}

/** One line of fixed height for a short message under a button, so a message never moves anything. */
@Composable
fun StatusLine(text: String) {
    Box(Modifier.fillMaxWidth().height(24.dp).padding(horizontal = Space.Margin), contentAlignment = Alignment.CenterStart) {
        if (text.isNotEmpty()) TextMMD(text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Mudita's radio circle, drawn as its System Language list has it: 26 dp, a 3 px ring, a 19 px dot. */
@Composable
fun RadioCircle(selected: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.size(26.dp)) {
        val ring = 2.25.dp.toPx()
        drawCircle(Color.Black, radius = (size.minDimension - ring) / 2, style = Stroke(ring))
        if (selected) drawCircle(Color.Black, radius = 7.dp.toPx())
    }
}

/**
 * One choice of several, as Mudita's System Language list: the circle on the 16 dp margin, the label at 80 px, the
 * dotted line from 76 px; the whole row is the control, so a screen reader says the label and whether it's chosen.
 */
@Composable
fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = Space.Row)
        .selectable(selected = selected, interactionSource = remember { MutableInteractionSource() }, indication = null,
            role = Role.RadioButton, onClick = onClick).padding(end = Space.Margin),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(60.dp).padding(start = Space.Margin), contentAlignment = Alignment.CenterStart) { RadioCircle(selected) }
        TextMMD(label, style = MaterialTheme.typography.titleMedium, fontSize = Type.Label,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
    }
    Dotted(Modifier.padding(start = 57.dp, end = Space.DividerEnd))
}

/** Who made it, and the verse it was made under: centred, quiet, as in Clearcast's About, in the phone's language. */
@Composable
fun Credits() {
    Column(Modifier.fillMaxWidth().padding(start = Space.Margin, end = Space.Margin, top = 22.dp, bottom = 8.dp)
        .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Top) {
        TextMMD(stringResource(R.string.credits_made_with_love), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        TextMMD(stringResource(R.string.credits_by), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
        Box(Modifier.padding(vertical = 16.dp).width(48.dp).height(1.dp).background(Color.Black))
        TextMMD(stringResource(R.string.credits_verse), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        TextMMD(stringResource(R.string.credits_verse_reference), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        TextMMD("2026", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
    }
}
