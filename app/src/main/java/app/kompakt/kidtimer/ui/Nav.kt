package app.kompakt.kidtimer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The grown-up's screens. [key] names a screen's saved place (which page its list is on) while it's in the stack. */
sealed interface Screen {
    val key: String

    data object Home : Screen { override val key = "home" }
    /** Another timer, while some run. */
    data object NewTimer : Screen { override val key = "new" }
    /** Typing a length (minutes and seconds) on the keys. */
    data object Length : Screen { override val key = "length" }
    data object Name : Screen { override val key = "name" }
    data object Sound : Screen { override val key = "sound" }
    data object Character : Screen { override val key = "character" }
    data object About : Screen { override val key = "about" }
    /** One of About's documents, in full. */
    data class Doc(val document: Document) : Screen { override val key get() = "doc:" + document.name }
    data object Coffee : Screen { override val key = "coffee" }
}

/**
 * A plain back stack: ← and the phone's back key go back one step. Each screen in it keeps its list's place, so ← from a
 * document lands on the page of About it was opened from; a screen that's left forgets its place ([forget]), and opened
 * again starts at the top.
 */
class Nav {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val top get() = stack.last()
    /** Told the key of each screen that's left, so its saved place can go. */
    var forget: (String) -> Unit = {}
    fun open(s: Screen) { if (top != s) stack += s }
    fun back(): Boolean = if (stack.size > 1) { forget(stack.removeAt(stack.lastIndex).key); true } else false
    /** Straight back to Home, where a ringing timer has its Stop. */
    fun home() { while (back()) Unit }

    /** The length typed on the keys so far, from the right: "230" is 2:30 ("" is none yet). */
    var typed by mutableStateOf("")
    /** The next timer's name, as typed (blank: it gets "Timer 1", "Timer 2"…). */
    var name by mutableStateOf("")
}
