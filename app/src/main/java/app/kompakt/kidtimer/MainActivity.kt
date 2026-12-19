package app.kompakt.kidtimer

import android.media.AudioManager
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import app.kompakt.kidtimer.ring.Ringer
import app.kompakt.kidtimer.ring.Schedule
import app.kompakt.kidtimer.ui.HeaderNotice
import app.kompakt.kidtimer.ui.percent
import app.kompakt.kidtimer.ui.AboutScreen
import app.kompakt.kidtimer.ui.CharacterScreen
import app.kompakt.kidtimer.ui.CoffeeScreen
import app.kompakt.kidtimer.ui.DocumentScreen
import app.kompakt.kidtimer.ui.HomeScreen
import app.kompakt.kidtimer.ui.LengthScreen
import app.kompakt.kidtimer.ui.NameScreen
import app.kompakt.kidtimer.ui.Nav
import app.kompakt.kidtimer.ui.NewTimerScreen
import app.kompakt.kidtimer.ui.Screen
import app.kompakt.kidtimer.ui.SoundScreen
import com.mudita.mmd.ThemeMMD

/** The grown-up's screens: the timers running, a new timer's length, name, sound and character, Start, and About with its documents. */
class MainActivity : ComponentActivity() {
    private val nav = Nav()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        volumeControlStream = AudioManager.STREAM_ALARM
        setContent {
            ThemeMMD {
                App(nav, onStart = { val t = Schedule.start(this, nav.name); nav.name = ""; KidActivity.open(this, t.id) },
                    onShow = { KidActivity.open(this, it) }, onAdd = { Schedule.add(this, it) }, onCancel = { Schedule.cancel(this, it) },
                    onStop = { Ringer.stop(this) })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The kid screen takes the panel's fast mode; these screens leave it to MuditaOS.
        Eink.release(this)
    }

    /**
     * Buttons leaves Kid timer the side keys (the manifest says so). Here they set the app's one volume, as Home's Volume
     * row does (a ring hears it at once); nothing plays. Off Home, where the row isn't in view, the header says it
     * ("Volume 50%") for a moment. MuditaOS's own volume panel isn't shown: it shows the ringer's slider whatever
     * changed (on the phone, a grown-up dragged it and muted the ringer). On the kid screen the side keys don't change
     * the volume.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                val by = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) 1 else -1
                val level = Ringer.setVolume(this, KidTimerApp.store.now.volume + by)
                if (nav.top != Screen.Home && nav.top != Screen.NewTimer) HeaderNotice.show(getString(R.string.volume_level, percent(level)))
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
internal fun App(nav: Nav, onStart: () -> Unit = {}, onShow: (Int) -> Unit = {}, onAdd: (Int) -> Unit = {}, onCancel: (Int) -> Unit = {},
                 onStop: () -> Unit = {}) {
    BackHandler(enabled = nav.stack.size > 1) { nav.back() }
    // A timer rings: the grown-up's screen goes to Home, where its row has Stop, so whichever screen Kid timer was left
    // on, opening it shows Stop. Up to 1.1.0 it reopened on About or Sound, and Stop was a Back away (emulator, Dec 1).
    val ringing by Ringer.ringing.collectAsState()
    LaunchedEffect(ringing.isNotEmpty()) { if (ringing.isNotEmpty()) nav.home() }
    val places = rememberSaveableStateHolder()
    nav.forget = places::removeState
    Box(Modifier.fillMaxSize().background(Color.White).systemBarsPadding()) {
        places.SaveableStateProvider(nav.top.key) { when (val top = nav.top) {
            Screen.Home -> HomeScreen(nav, onStart, onShow, onAdd, onCancel, onStop)
            Screen.NewTimer -> NewTimerScreen(nav) { nav.back(); onStart() }
            Screen.Length -> LengthScreen(nav)
            Screen.Name -> NameScreen(nav)
            Screen.Sound -> SoundScreen(nav)
            Screen.Character -> CharacterScreen(nav)
            Screen.About -> AboutScreen(nav)
            is Screen.Doc -> DocumentScreen(top.document, nav)
            Screen.Coffee -> CoffeeScreen(nav)
        } }
    }
}
