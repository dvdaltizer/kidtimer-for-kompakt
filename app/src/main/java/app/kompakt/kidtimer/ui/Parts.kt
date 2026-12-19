package app.kompakt.kidtimer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.kidtimer.R
import com.mudita.mmd.components.switcher.SwitchMMD
import com.mudita.mmd.components.text.TextMMD
import kotlinx.coroutines.delay

// region Ticks

/** The time, changing once a minute on the minute: the most a calm screen redraws. */
@Composable
fun minuteClock(now: () -> Long = System::currentTimeMillis): Long {
    var t by remember { mutableLongStateOf(now()) }
    LaunchedEffect(Unit) {
        while (true) {
            val n = now()
            delay(60_000 - Math.floorMod(n, 60_000L) + 2)
            t = now()
        }
    }
    return t
}

// endregion

// region Rows

/** A setting that's on or off, with Mudita's switch; the whole row is the switch, so a screen reader says both as one. */
@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 74.dp)
        .toggleable(value = checked, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Switch,
            onValueChange = onChange)
        .padding(start = Space.Margin, end = Space.Margin), verticalAlignment = Alignment.CenterVertically) {
        TextMMD(label, style = MaterialTheme.typography.titleMedium, fontSize = Type.Label, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        SwitchMMD(checked = checked, onCheckedChange = null)
    }
    RowDivider()
}

/** A one-line text box at the top of its screen, so it stays above the keyboard: a 3 px line, rounded. */
@Composable
fun TextBox(value: String, onValueChange: (String) -> Unit, hint: String, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 16.dp).height(52.dp)
        .border(2.25.dp, Color.Black, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) TextMMD(hint, style = MaterialTheme.typography.titleMedium, fontSize = Type.Label, color = Grey)
        BasicTextField(value, onValueChange, singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(fontSize = Type.Label, color = Color.Black),
            cursorBrush = SolidColor(Color.Black),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = hint })
    }
}

/** Mudita's one light grey: a quieter readout beside the main one, or a hint. */
val Grey = Color(0xFF8A8A8A)

// endregion

// region Keypad

/**
 * Calculator's keys for typing a time: borderless digits three across, ⌫ at the bottom right. Typing fills from the
 * right, as a microwave's does, so 7 3 0 is 7:30: a few taps, nothing to scroll on E Ink.
 */
@Composable
fun Keypad(onDigit: (Int) -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier, keyHeight: Dp = 56.dp) {
    val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(-1, 0, -2))
    val delete = stringResource(R.string.delete)
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        for (r in rows) Row(Modifier.fillMaxWidth()) {
            for (k in r) Box(Modifier.weight(1f).height(keyHeight)
                .then(if (k == -1) Modifier else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
                    role = Role.Button) { if (k == -2) onDelete() else onDigit(k) })
                .semantics { if (k >= 0) contentDescription = "$k" else if (k == -2) contentDescription = delete },
                contentAlignment = Alignment.Center) {
                when {
                    k >= 0 -> TextMMD("$k", style = MaterialTheme.typography.titleLarge, fontSize = 32.sp, textAlign = TextAlign.Center)
                    k == -2 -> Canvas(Modifier.size(width = 34.dp, height = 24.dp)) { deleteKey() }
                }
            }
        }
    }
}

/** ⌫ drawn in lines: a tag pointing left with an × in it. */
private fun DrawScope.deleteKey() {
    val w = 2.25.dp.toPx()
    val h = size.height
    val tag = Path().apply {
        moveTo(w, h / 2); lineTo(h / 2, w); lineTo(size.width - w, w); lineTo(size.width - w, h - w); lineTo(h / 2, h - w); close()
    }
    drawPath(tag, Color.Black, style = Stroke(w, join = StrokeJoin.Round))
    val cx = (h / 2 + size.width) / 2
    val a = h * 0.18f
    drawLine(Color.Black, Offset(cx - a, h / 2 - a), Offset(cx + a, h / 2 + a), w, StrokeCap.Round)
    drawLine(Color.Black, Offset(cx + a, h / 2 - a), Offset(cx - a, h / 2 + a), w, StrokeCap.Round)
}

// endregion

// region Keys

/**
 * A secondary control as Calculator's operators: an outlined rounded key, its word bold. [on] fills it black. With
 * [chosen] set it's one choice of several (the quick lengths), and a screen reader says whether it's the chosen one.
 */
@Composable
fun Key(label: String, modifier: Modifier = Modifier, on: Boolean = false, chosen: Boolean? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val source = remember { MutableInteractionSource() }
    Box(modifier.height(52.dp)
        .then(if (on) Modifier.background(Color.Black, shape) else Modifier.outline(true, 2.dp, shape))
        .then(if (chosen != null) Modifier.selectable(chosen, interactionSource = source, indication = null, role = Role.RadioButton, onClick = onClick)
            else Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)),
        contentAlignment = Alignment.Center) {
        TextMMD(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = Type.Button, maxLines = 1,
            color = if (on) Color.White else Color.Black)
    }
}

// endregion
