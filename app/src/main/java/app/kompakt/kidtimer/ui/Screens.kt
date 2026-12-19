package app.kompakt.kidtimer.ui

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.kidtimer.KidTimerApp
import app.kompakt.kidtimer.R
import app.kompakt.kidtimer.Eink
import app.kompakt.kidtimer.model.Store
import app.kompakt.kidtimer.model.Timer
import app.kompakt.kidtimer.model.VOLUME_STEPS
import app.kompakt.kidtimer.ring.Ringer
import app.kompakt.kidtimer.sound.Calls
import app.kompakt.kidtimer.sound.Sounds
import app.kompakt.kidtimer.sound.Tunes
import com.mudita.mmd.components.text.TextMMD
import java.text.NumberFormat

/** Figures that don't shift as they change: each digit as wide as the others. */
fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

/** The value of [read], read again every [step] ms on the step (counted from [phase]), for counting screens. */
@Composable
fun ticking(step: Long, key: Any?, phase: Long = 0, read: () -> Long): Long {
    var t by remember(key) { mutableStateOf(read()) }
    LaunchedEffect(key, step, phase) {
        while (true) {
            val v = read()
            kotlinx.coroutines.delay(step - Math.floorMod(v - phase, step) + 2)
            t = read()
        }
    }
    return t
}

/** A time left as a clock counts it, rounded up to the second: 9:05, or 1:02:00 past an hour. */
fun countdown(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    val h = s / 3600
    val m = s % 3600 / 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s % 60) else "%d:%02d".format(m, s % 60)
}

/** A length as short as it can be said, in the phone's language: "10 min", "45 sec", "2:30". */
fun lengthWords(res: Resources, seconds: Int): String = when {
    seconds % 60 == 0 -> res.getString(R.string.length_min, seconds / 60)
    seconds < 60 -> res.getString(R.string.length_sec, seconds)
    else -> "%d:%02d".format(seconds / 60, seconds % 60)
}

/** A volume in the phone's own way of writing a percentage: 4 is "40%" (or "40 %"). */
fun percent(level: Int): String = NumberFormat.getPercentInstance().format(level.toDouble() / VOLUME_STEPS)

// region Home

/** How tall the new timer's rows are: under Mudita's 64 dp, so the whole page, Volume included, fits one screen. */
private val SETUP_ROW = 56.dp

/**
 * A volume as ten steps rising left to right, like a phone's volume bars: the steps up to [level] (1 to 10) stand up
 * solid, the rest are short marks along the floor (outlines would blur into grey at this size on the panel). It fills
 * whatever size it's given.
 */
@Composable
fun VolumeMeter(level: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val n = VOLUME_STEPS
        val gap = size.width * 0.05f
        val w = (size.width - gap * (n - 1)) / n
        val floor = maxOf(1.5.dp.toPx(), size.height * 0.12f)
        for (i in 0 until n) {
            val h = if (i < level) size.height * (0.3f + 0.7f * i / (n - 1)) else floor
            drawRect(Color.Black, Offset(i * (w + gap), size.height - h), Size(w, h))
        }
    }
}

/**
 * The app's one volume, for every timer: "Volume", the level as bars and as a percentage, and − / + (Mudita's small
 * outlined square step keys). The side keys change it too, and a ring hears the change at once. Nothing plays: the bars
 * say how loud. On the list of timers it sits at the foot of the screen, so the dotted line goes above it.
 */
@Composable
private fun VolumeRow(level: Int, lineAbove: Boolean = false) {
    val context = LocalContext.current
    val onChange = { v: Int -> Ringer.setVolume(context, v); Unit }
    val label = stringResource(R.string.volume)
    val described = stringResource(R.string.volume_level, percent(level))
    // The word and the widest percentage, measured as they'll be drawn, so the bars give way to them in any language
    // and beside a scroll bar, and "Volume" never loses its end.
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.titleMedium.copy(fontSize = Type.Label)
    val numberStyle = MaterialTheme.typography.titleMedium.tabular().copy(fontSize = Type.Label, fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    val (labelWidth, numberWidth) = remember(label, labelStyle, numberStyle, density) {
        with(density) {
            measurer.measure(label, labelStyle, maxLines = 1).size.width.toDp() to
                (measurer.measure(percent(VOLUME_STEPS), numberStyle, maxLines = 1).size.width.toDp() + 6.dp)
        }
    }
    if (lineAbove) RowDivider()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Margins, the two keys and the room round the bars, then the bars get what's left (24 to 64 dp).
        val meter = (maxWidth - 24.dp - 96.dp - 14.dp - labelWidth - numberWidth).coerceIn(24.dp, 64.dp)
        Row(Modifier.fillMaxWidth().heightIn(min = SETUP_ROW).padding(start = Space.Margin, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextMMD(label, style = labelStyle, maxLines = 2, modifier = Modifier.weight(1f).padding(vertical = 4.dp))
            SignKey(plus = false, enabled = level > 1, description = stringResource(R.string.quieter)) { onChange(level - 1) }
            Row(Modifier.semantics(mergeDescendants = true) { contentDescription = described }, verticalAlignment = Alignment.CenterVertically) {
                VolumeMeter(level, Modifier.padding(start = 6.dp).size(width = meter, height = 24.dp))
                TextMMD(percent(level), style = numberStyle, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(numberWidth))
            }
            SignKey(plus = true, enabled = level < VOLUME_STEPS, description = stringResource(R.string.louder)) { onChange(level + 1) }
        }
    }
    if (!lineAbove) RowDivider()
}

/** A small outlined square step key with − or +; its outline dotted where there's no further to go. */
@Composable
private fun SignKey(plus: Boolean, enabled: Boolean, description: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp)
        .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(40.dp).outline(enabled, 2.dp, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(16.dp)) {
                val w = 2.5.dp.toPx()
                drawLine(Color.Black, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), w, StrokeCap.Round)
                if (plus) drawLine(Color.Black, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), w, StrokeCap.Round)
            }
        }
    }
}

/**
 * The grown-up's screen. With no timer running, a new timer's choices and Start, which opens its kid screen. With
 * timers running, each one's time left (counting down a second at a time, as Clock's timers do), its name and when it
 * ends, with keys to add 30 seconds and to cancel it; tapping one shows it to the children again. + in the header makes
 * another. Both show the app's one volume (the Volume row), so how loud the timers will be is always in view.
 */
@Composable
fun HomeScreen(nav: Nav, onStart: () -> Unit, onShow: (Int) -> Unit, onAdd: (Int) -> Unit, onCancel: (Int) -> Unit, onStop: () -> Unit) {
    val timers by KidTimerApp.store.timers.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.label)) {
            if (timers.isNotEmpty()) AddSquare(stringResource(R.string.new_timer)) { nav.open(Screen.NewTimer) }
            Info(stringResource(R.string.about)) { nav.open(Screen.About) }
        }
        if (timers.isEmpty()) NewTimer(nav, onStart) else TimerList(timers, onShow, onAdd, onCancel, onStop)
    }
}

@Composable
private fun ColumnScope.TimerList(timers: List<Timer>, onShow: (Int) -> Unit, onAdd: (Int) -> Unit, onCancel: (Int) -> Unit,
                                   onStop: () -> Unit) {
    val context = LocalContext.current
    val ringing by Ringer.ringing.collectAsState()
    val first = timers.firstOrNull { it.id !in ringing }
    // Counts on the soonest timer's seconds, so it reaches 0:00 as it rings.
    val now = if (first != null) ticking(1_000, first.id to first.endsAt, phase = first.endsAt) { System.currentTimeMillis() }
        else minuteClock()
    val format = DateFormat.getTimeFormat(context)
    val prefs by KidTimerApp.store.values.collectAsState()
    val showLabel = stringResource(R.string.show_children)
    PagedColumn(Modifier.fillMaxWidth().weight(1f)) {
        for (t in timers) item(t.id) {
            val up = t.id in ringing
            // A time stays on one line ("9:19 AM" never splits before AM).
            val at = format.format(java.util.Date(t.endsAt)).replace(' ', '\u00A0')
            Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(start = Space.Margin, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
                        onClickLabel = showLabel) { onShow(t.id) }
                    .padding(vertical = 10.dp).semantics(mergeDescendants = true) {}) {
                    TextMMD(if (up) stringResource(R.string.row_times_up) else countdown(t.left(now)), style = MaterialTheme.typography.titleLarge.tabular(),
                        fontWeight = FontWeight.Bold, fontSize = 38.sp, maxLines = 1)
                    TextMMD(t.name + " · " + stringResource(if (up) R.string.ended_at else R.string.ends_at, at),
                        style = MaterialTheme.typography.bodyLarge, fontSize = Type.Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (up) Key(stringResource(R.string.stop), Modifier.width(120.dp), on = true, onClick = onStop)
                else {
                    WordKey(stringResource(R.string.add_30), stringResource(R.string.add_30_to, t.name)) { onAdd(t.id) }
                    CancelKey(stringResource(R.string.cancel_timer, t.name)) { onCancel(t.id) }
                }
            }
            RowDivider()
        }
    }
    // The app's volume, always in view at the foot of the list.
    VolumeRow(prefs.volume, lineAbove = true)
}

/** A small outlined key with a word in it, as Clock's timer keys: a timer's "+30 s". */
@Composable
fun WordKey(label: String, description: String, onClick: () -> Unit) {
    Box(Modifier.height(56.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }.padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.height(46.dp).border(2.dp, Color.Black, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            TextMMD(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = Type.Small, maxLines = 1)
        }
    }
}

/** A small outlined square key with a ✕, as Clock's timer keys: cancel. */
@Composable
fun CancelKey(description: String, onClick: () -> Unit) {
    Box(Modifier.size(56.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(46.dp).border(2.dp, Color.Black, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(20.dp)) {
                val w = 2.5.dp.toPx()
                drawLine(Color.Black, Offset(w, w), Offset(size.width - w, size.height - w), w, StrokeCap.Round)
                drawLine(Color.Black, Offset(size.width - w, w), Offset(w, size.height - w), w, StrokeCap.Round)
            }
        }
    }
}

/**
 * A new timer: its length (a quick choice, or Other to type one), its name, sound and character, the app's volume, and
 * Start. Sized to fit one page with no scroll bar on the phone (only larger text pages it).
 */
@Composable
private fun ColumnScope.NewTimer(nav: Nav, onStart: () -> Unit) {
    val res = LocalContext.current.resources
    val prefs by KidTimerApp.store.values.collectAsState()
    val timers by KidTimerApp.store.timers.collectAsState()
    PagedColumn(Modifier.fillMaxWidth().weight(1f)) {
        item("quick") {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val other = prefs.seconds % 60 != 0 || prefs.seconds / 60 !in Store.QUICK
                val otherSaid = stringResource(R.string.other_length)
                for (row in Store.QUICK.plus(0).chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (q in row) {
                        if (q > 0) {
                            val said = pluralStringResource(R.plurals.minutes, q, q)
                            Key(lengthWords(res, q * 60), Modifier.weight(1f).height(48.dp).semantics { contentDescription = said },
                                on = prefs.seconds == q * 60, chosen = prefs.seconds == q * 60) { KidTimerApp.store.update { it.copy(seconds = q * 60) } }
                        } else Key(if (other) lengthWords(res, prefs.seconds) else stringResource(R.string.other),
                            Modifier.weight(1f).height(48.dp).semantics { contentDescription = otherSaid },
                            on = other, chosen = other) { nav.typed = ""; nav.open(Screen.Length) }
                    }
                }
            }
            RowDivider()
        }
        item("name") {
            ListRow(stringResource(R.string.name), nav.name.ifEmpty { remember(timers) { KidTimerApp.store.nextName() } }, opens = true,
                height = SETUP_ROW) { nav.open(Screen.Name) }
        }
        item("sound") {
            ListRow(stringResource(R.string.sound), stringResource(Tunes.label(Tunes.byId(prefs.sound))), opens = true, height = SETUP_ROW) {
                nav.open(Screen.Sound)
            }
        }
        item("picture") {
            ListRow(stringResource(R.string.character), stringResource(Pictures.byId(prefs.picture).label), opens = true, height = SETUP_ROW) {
                nav.open(Screen.Character)
            }
        }
        item("volume") { VolumeRow(prefs.volume) }
        item("start") {
            BigButton(stringResource(R.string.start), filled = true, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).height(56.dp),
                onClick = onStart)
        }
    }
}

@Composable
fun NewTimerScreen(nav: Nav, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.new_timer), onBack = { nav.back() })
        NewTimer(nav, onStart)
    }
}

// endregion

// region Choosing

/**
 * Other: a length typed on Calculator's keys from the right, as Clock's timers are: the last two digits are seconds, the
 * rest minutes (2 3 0 is 2:30, 4 5 is 0:45), up to three hours. Seconds past 59 count on (9 0 is 1:30). Done stays
 * outlined in dots until there's a length to keep.
 */
@Composable
fun LengthScreen(nav: Nav) {
    val res = LocalContext.current.resources
    val d = nav.typed.padStart(3, '0')
    val min = d.dropLast(2).trimStart('0').ifEmpty { "0" }
    val sec = d.takeLast(2)
    val ink = if (nav.typed.isEmpty()) Grey else Color.Black
    val total = Store.seconds(nav.typed)
    val said = remember(min, sec, res) {
        res.getQuantityString(R.plurals.minutes, min.toInt(), min.toInt()) + " " + res.getQuantityString(R.plurals.seconds, sec.toInt(), sec.toInt())
    }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.time), onBack = { nav.back() })
        PagedColumn(Modifier.fillMaxWidth()) {
            item("typed") {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp).semantics(mergeDescendants = true) { contentDescription = said },
                    horizontalArrangement = Arrangement.Center) {
                    LengthPart(min, if (min.length > 2) "000" else "00", stringResource(R.string.unit_min), ink, Alignment.End)
                    TextMMD(":", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, fontSize = 52.sp, color = ink)
                    LengthPart(sec, "00", stringResource(R.string.unit_sec), ink, Alignment.Start)
                }
            }
            item("keys") {
                Keypad(onDigit = { digit -> Store.typed(nav.typed, digit)?.let { nav.typed = it } }, onDelete = { nav.typed = nav.typed.dropLast(1) },
                    keyHeight = 52.dp)
            }
            item("done") {
                BigButton(stringResource(R.string.done), filled = true, enabled = total > 0,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp).height(56.dp)) {
                    KidTimerApp.store.update { it.copy(seconds = total.coerceIn(1, Store.MAX_SECONDS)) }
                    nav.back()
                }
            }
        }
    }
}

/**
 * One part of a typed length: its figures (in the room [widest] takes, so typing moves nothing, set against the colon
 * by [side]) over a small "min" or "sec".
 */
@Composable
private fun LengthPart(figures: String, widest: String, unit: String, ink: Color, side: Alignment.Horizontal) {
    Column(horizontalAlignment = side) {
        Box(contentAlignment = if (side == Alignment.End) Alignment.CenterEnd else Alignment.CenterStart) {
            TextMMD(widest, style = MaterialTheme.typography.titleLarge.tabular(), fontWeight = FontWeight.Bold, fontSize = 52.sp,
                color = Color.Transparent, maxLines = 1)
            TextMMD(figures, style = MaterialTheme.typography.titleLarge.tabular(), fontWeight = FontWeight.Bold, fontSize = 52.sp,
                color = ink, maxLines = 1)
        }
        TextMMD(unit, style = MaterialTheme.typography.bodyLarge, fontSize = Type.Small, color = Grey)
    }
}

/** The new timer's name. Left blank, it's "Timer" and the next free number, shown as the hint. */
@Composable
fun NameScreen(nav: Nav) {
    val hint = remember { KidTimerApp.store.nextName() }
    var text by remember { mutableStateOf(nav.name) }
    fun done() { nav.name = text.trim(); nav.back() }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.name), onBack = { nav.back() }) { HeaderButton(stringResource(R.string.save)) { done() } }
        TextBox(text, { text = it.take(30) }, hint, onDone = ::done)
    }
}

/**
 * The end sounds, each played through once when chosen, at the app's volume; and above them
 * whether the character makes its sound first (turned on, it plays it).
 */
@Composable
fun SoundScreen(nav: Nav) {
    val context = LocalContext.current
    val prefs by KidTimerApp.store.values.collectAsState()
    DisposableEffect(Unit) {
        Sounds.prepare(context, *Tunes.all.map { it.id }.toTypedArray())
        onDispose { Sounds.stopListening() }
    }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.sound), onBack = { nav.back() })
        PagedColumn(Modifier.fillMaxWidth()) {
            item("voices") {
                SwitchRow(stringResource(R.string.character_sounds), prefs.voices) { on ->
                    KidTimerApp.store.update { it.copy(voices = on) }
                    if (on) Sounds.listen(context, Sounds.CALL + prefs.picture, prefs.volume) else Sounds.stopListening()
                }
            }
            for (t in Tunes.all) item(t.id) {
                ChoiceRow(stringResource(Tunes.label(t)), prefs.sound == t.id) {
                    KidTimerApp.store.update { it.copy(sound = t.id) }
                    Sounds.listen(context, t.id, prefs.volume)
                }
            }
        }
    }
}

/**
 * The characters, three across as on Mudita's app screen, each moving at its own pace so they look alive (and never in
 * step); the chosen one is filled black. Choosing one plays its sound, if character sounds are on. While it's open the
 * panel is in its one-bit fast mode, as the kid screen is, so the little movements redraw cleanly.
 */
@Composable
fun CharacterScreen(nav: Nav) {
    val context = LocalContext.current
    val prefs by KidTimerApp.store.values.collectAsState()
    DisposableEffect(Unit) {
        Eink.mode(context, Eink.FAST)
        Sounds.prepare(context, *Calls.all.map { Sounds.CALL + it.id }.toTypedArray())
        onDispose { Sounds.stopListening(); Eink.release(context) }
    }
    val clock = motionClock(true)
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.character), onBack = { nav.back() })
        PagedColumn(Modifier.fillMaxWidth()) {
            for ((r, row) in Pictures.all.chunked(3).withIndex()) item(row.first().id) {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for ((c, p) in row.withIndex()) CharacterTile(p, chosen = prefs.picture == p.id, clock, seed = r * 3 + c) {
                        KidTimerApp.store.update { it.copy(picture = p.id) }
                        if (prefs.voices) Sounds.listen(context, Sounds.CALL + p.id, prefs.volume)
                    }
                }
            }
        }
    }
}

/** How wide a character's tile and its name are. */
private val TILE = 108.dp

@Composable
private fun CharacterTile(picture: Picture, chosen: Boolean, clock: androidx.compose.runtime.State<Long>, seed: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val name = stringResource(picture.label)
    // A long name (Schmetterling, Księżniczka) gets smaller type rather than an ellipsis: a child reads it whole.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val base = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
    val style = remember(name, base, density) {
        val wide = with(density) { measurer.measure(name, base, maxLines = 1, softWrap = false).size.width.toDp() }
        if (wide <= TILE) base else base.copy(fontSize = (18f * (TILE / wide)).coerceAtLeast(12f).sp)
    }
    Column(Modifier.width(TILE)
        .selectable(chosen, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = onClick)
        .semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).then(if (chosen) Modifier.background(Color.Black, shape) else Modifier.border(2.dp, Color.Black, shape)).padding(10.dp)) {
            MovingPixelArt(picture, clock, seed, Modifier.fillMaxSize(), inverted = chosen)
        }
        TextMMD(name, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp))
    }
}

// endregion
