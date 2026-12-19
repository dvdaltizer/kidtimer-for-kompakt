package app.kompakt.kidtimer.ui

import androidx.compose.ui.unit.dp

/**
 * Spacing measured from MuditaOS's own apps on the Kompakt (480 × 800 px at 213 dpi, so 1 dp = 1.33 px).
 * Change these together: the screens line up with Mudita's only while they agree.
 */
object Space {
    /** Text and icons from the screen's edge: 22 px. */
    val Margin = 16.dp
    /** The header row; its thick rule starts 133 px down. */
    val Header = 64.dp
    /** The header's thick rule: 4 px. */
    val Rule = 3.dp
    /** Where a header's title starts after ←: 85 px. */
    val BackSlot = 64.dp
    /** A one-line row, divider to divider: 85 px. */
    val Row = 64.dp
    /** Above and below a row's text; a two-line row comes to about 96 px, as in SMS. */
    val RowPad = 14.dp
    /** Where a row's text starts after its icon (and where its dotted divider starts): 86 px. */
    val IconColumn = 64.dp
    /** Dotted dividers stop this far short of the scroll bar, or of the screen's edge without one. */
    val DividerEnd = 8.dp
    /** White space above a section's title. */
    val Section = 28.dp
    /** How much of the last row stays at the top after a page turn, as in Mudita's Phone app (about 32 px). */
    val PageSliver = 24.dp
    /** Room after the scroll bar, so its track is centred 442 px across. */
    val GutterEnd = 4.dp
}
