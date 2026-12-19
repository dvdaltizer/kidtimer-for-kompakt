package app.kompakt.kidtimer

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.kompakt.kidtimer.ring.Ringer
import app.kompakt.kidtimer.ui.Hold
import app.kompakt.kidtimer.ui.KidScreen
import com.mudita.mmd.ThemeMMD

/**
 * The kid screen for one timer: the whole screen, over the lock screen, kept on, in the panel's one-bit fast mode.
 *
 * Opened by a grown-up (Start, or a timer's Show) it's locked: Back does nothing, and a grown-up leaves by holding the
 * lock button at the top left for three seconds. Once the time is up, Stop (or either side key) ends the timer and
 * the screen closes, with no hold: back to the grown-up's timers, or, if the ring opened it over something else, back
 * to that. When another timer ends while it's showing, that timer's screen takes its place.
 *
 * There's no screen pinning: on MuditaOS it asked at every Start, still let the control panel open, and locked the
 * phone on leaving. Home leaves the kid screen; the timers run on and ring as ever.
 */
class KidActivity : ComponentActivity() {
    private var locked by mutableStateOf(false)
    private var hold by mutableStateOf(Hold.None)
    private var id by mutableIntStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        take(intent)
        // A child can't go back out; a grown-up holds the lock button. While it rings, only Stop ends it.
        onBackPressedDispatcher.addCallback(this) { if (!locked && Ringer.ringing.value.isEmpty()) finish() }
        setContent {
            ThemeMMD {
                val timers by KidTimerApp.store.timers.collectAsState()
                val ringing by Ringer.ringing.collectAsState()
                val timer = timers.firstOrNull { it.id == id }
                // Stopped, cancelled or never there: nothing left to show.
                if (timer == null) LaunchedEffect(Unit) { close() }
                else KidScreen(timer, ringing = id in ringing, hold, onHold = { hold = it }, onLeave = ::leave, onStop = { Ringer.stop(this) })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent?) {
        val i = intent?.getIntExtra(ID, -1) ?: -1
        if (i != -1) id = i
        if (intent?.getBooleanExtra(LOCK, false) == true) locked = true
    }

    override fun onResume() {
        super.onResume()
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        Eink.mode(this, Eink.FAST)
    }

    override fun onPause() {
        Eink.release(this)
        super.onPause()
    }

    /** The timer is over: back to the grown-up's timers if a grown-up opened this, else to whatever was showing. */
    private fun close() {
        if (locked) startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        finish()
    }

    /** A grown-up held the lock button: quieten, and go back to the grown-up's screen. */
    private fun leave() {
        hold = Hold.None
        locked = false
        if (Ringer.ringing.value.isNotEmpty()) Ringer.stop(this)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        finish()
    }

    /** The side keys never change the volume here (a child could turn the end sound off). While it rings either stops it. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && Ringer.ringing.value.isNotEmpty()) Ringer.stop(this)
        return true
    }

    companion object {
        /** Which timer to show. */
        const val ID = "id"
        /** Opened by a grown-up: lock it. */
        const val LOCK = "lock"

        /** Opens timer [id]'s kid screen, locked. */
        fun open(context: Context, id: Int) = context.startActivity(Intent(context, KidActivity::class.java).putExtra(ID, id).putExtra(LOCK, true))

        /** Timer [id]'s kid screen as its ring opens it (not locked, unless a grown-up had it open already). */
        fun ringing(context: Context, id: Int): Intent =
            Intent(context, KidActivity::class.java).putExtra(ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
