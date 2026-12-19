package app.kompakt.kidtimer

import android.app.Application
import android.content.Context
import app.kompakt.kidtimer.model.Store
import app.kompakt.kidtimer.ring.Ringer
import app.kompakt.kidtimer.ring.Schedule

class KidTimerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        store = Store(this)
        Ringer.channel(this)
        // After an update or a restart the wake-up may have been dropped; setting it again costs nothing.
        Schedule.again(this)
    }

    companion object {
        private lateinit var instance: KidTimerApp
        /** The app's own context: the one AudioManager and Vibrator that start a ring also stop it (see Ringer). */
        val context: Context get() = instance
        lateinit var store: Store
            private set
    }
}
