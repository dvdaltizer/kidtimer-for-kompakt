package app.kompakt.kidtimer.ring

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import app.kompakt.kidtimer.KidTimerApp

/** A timer is up: ring. An exact alarm lets the app start its ringing service from the background. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        // A wake-up left from a timer since cancelled finds nothing due, and only sets the next one.
        if (KidTimerApp.store.timers.value.any { it.done(now) && it.id !in Ringer.ringing.value }) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, RingService::class.java)) }
                .onFailure { Log.w("KidTimerRing", "ringing without its service: $it"); Ringer.ringWithoutService(context.applicationContext) }
        } else Schedule.set(context)
    }
}

/** After a restart or an update, the timers' wake-up is set again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Schedule.again(context)
}
