package app.kompakt.kidtimer.ring

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import app.kompakt.kidtimer.KidTimerApp
import app.kompakt.kidtimer.MainActivity
import app.kompakt.kidtimer.model.Timer
import app.kompakt.kidtimer.sound.Sounds

/**
 * Starts and cancels timers, and keeps one wake-up set: an alarm clock (exact, through Doze, with the screen off and
 * the app closed) for the next timer to end, which goes off as a broadcast to [AlarmReceiver].
 *
 * The alarm clock doesn't let the app open the kid screen from the background: on the phone, over the lock screen,
 * Android refused it ("Abort background activity starts"). The ringing notice's full-screen intent opens it instead
 * (see [Ringer.notification]).
 */
object Schedule {
    const val TIMER = "app.kompakt.kidtimer.TIMER"
    const val ENDS_AT = "endsAt"

    /** Starts a timer of the chosen length called [name], and has its sound ready for the end. */
    fun start(context: Context, name: String = ""): Timer {
        val t = KidTimerApp.store.start(name)
        set(context)
        Sounds.prepare(context, Sounds.ring(t.sound, t.picture, t.voice))
        return t
    }

    /** How much a timer's +30 s key adds. */
    const val EXTRA_MS = 30_000L

    /** Timer [id] runs [ms] longer (its +30 s key), and the wake-up moves with it. */
    fun add(context: Context, id: Int, ms: Long = EXTRA_MS) {
        KidTimerApp.store.extend(id, ms)
        set(context)
    }

    /** Timer [id] is cancelled; if it was ringing, the sound stops. */
    fun cancel(context: Context, id: Int) {
        if (id in Ringer.ringing.value) Ringer.stop(context)
        KidTimerApp.store.remove(listOf(id))
        set(context)
    }

    /**
     * Sets the wake-up again (after a restart, an update, or the app's start). A timer that ended more than a minute
     * ago (the phone was off, or the app was stopped) is over: it's cleared rather than ringing late, out of nowhere.
     * One that went off and wasn't stopped (Android closed the app while it rang) rings on, within its ten minutes,
     * unless the phone has been restarted since it ended.
     */
    fun again(context: Context, now: Long = System.currentTimeMillis(), bootedAt: Long = now - SystemClock.elapsedRealtime()) {
        val store = KidTimerApp.store
        val ringing = Ringer.ringing.value
        val wentOff = store.ringingIds
        store.remove(store.timers.value.filter {
            it.id !in ringing && when (it.id) {
                in wentOff -> it.endsAt < bootedAt || it.endsAt < now - Ringer.SILENCE_AFTER_MS
                else -> it.endsAt < now - STALE_MS
            }
        }.map { it.id })
        store.ringingIds = wentOff intersect store.timers.value.map { it.id }.toSet()
        set(context)
    }

    private const val STALE_MS = 60_000L

    /** The wake-up for the next timer to end that isn't ringing yet (one already past goes off at once), or none. */
    fun set(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val ringing = Ringer.ringing.value
        val next = KidTimerApp.store.timers.value.filter { it.id !in ringing }.minByOrNull { it.endsAt }
        if (next == null) { am.cancel(fire(context, 0)); return }
        val fire = fire(context, next.endsAt)
        val show = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (canExact(context)) am.setAlarmClock(AlarmManager.AlarmClockInfo(next.endsAt, show), fire)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.endsAt, fire)
    }

    /** Exact alarms are allowed (Android 12 grants them at install; the user can take it away). */
    fun canExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun fire(context: Context, endsAt: Long): PendingIntent {
        val intent = Intent(TIMER, Uri.parse("kidtimer://timer"), context, AlarmReceiver::class.java).putExtra(ENDS_AT, endsAt)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
