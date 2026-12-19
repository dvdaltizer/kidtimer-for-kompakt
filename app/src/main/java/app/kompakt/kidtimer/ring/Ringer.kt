package app.kompakt.kidtimer.ring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import app.kompakt.kidtimer.KidActivity
import app.kompakt.kidtimer.KidTimerApp
import app.kompakt.kidtimer.R
import app.kompakt.kidtimer.model.Timer
import app.kompakt.kidtimer.model.VOLUME_STEPS
import app.kompakt.kidtimer.sound.AlarmLevel
import app.kompakt.kidtimer.sound.Loop
import app.kompakt.kidtimer.sound.Sounds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A timer is up: plays its character's call and its tune round and round (starting a little softer, louder over a few
 * seconds), buzzes, and shows its kid screen, until Stop. It stops by itself after ten minutes. If another timer ends while one rings, its kid
 * screen comes up too and the one sound goes on; Stop ends every timer that's up.
 *
 * While it rings it holds the phone's sound (transient focus), so a podcast or White noise pauses and comes back after.
 */
object Ringer {
    private const val TAG = "KidTimerRing"
    private const val CHANNEL = "ringing"
    const val NOTIFICATION = 1
    /** A ring stops by itself after this long, counted from the time the timer ended. */
    const val SILENCE_AFTER_MS = 10 * 60_000L
    private const val FADE_MS = 6_000L
    private const val START_VOLUME = 0.45f

    private val _ringing = MutableStateFlow<List<Int>>(emptyList())
    /** The timers ringing now, by id, the latest to end last. */
    val ringing: StateFlow<List<Int>> = _ringing

    private val main = Handler(Looper.getMainLooper())
    private var loop: Loop? = null
    private var wake: PowerManager.WakeLock? = null
    private var service: Service? = null
    private var startedAt = 0L
    private var focus: AudioFocusRequest? = null
    /**
     * The app's one AudioManager and Vibrator. Android matches a focus request to its release, and a buzz to its cancel,
     * by the instance that made it: in Clock, started through the ringing service's and stopped through the app's, the
     * sound stayed held and the buzz went on after Stop. So both ends use the app's.
     */
    private val audio get() = KidTimerApp.context.getSystemService(AudioManager::class.java)
    private val vibrator get() = KidTimerApp.context.getSystemService(Vibrator::class.java)

    fun channel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.times_up), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false); setBypassDnd(true); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
    }

    /** The timer ending latest of those that are up now, if any. */
    fun due(now: Long = System.currentTimeMillis()): Timer? = KidTimerApp.store.timers.value.filter { it.done(now) }.maxByOrNull { it.endsAt }

    /**
     * A timer is up: from [RingService], or with [svc] null when Android refused the service (see AlarmReceiver).
     * Also when Android hands back a ring it cut short by closing the app: the timers that went off and weren't
     * stopped are still saved, so they ring on for what's left of their ten minutes; one whose ten minutes ran out
     * meanwhile is over, as if it had rung them out.
     */
    fun ring(context: Context, svc: Service?) {
        if (svc != null) service = svc
        val now = System.currentTimeMillis()
        val store = KidTimerApp.store
        val waiting = store.timers.value.filter { it.done(now) && it.id !in _ringing.value }
        // Those that rang before Android closed the app: their ring started when they ended.
        val before = store.ringingIds
        val over = waiting.filter { it.id in before && now - it.endsAt >= SILENCE_AFTER_MS }
        if (over.isNotEmpty()) {
            store.remove(over.map { it.id })
            store.ringingIds = store.ringingIds - over.map { it.id }.toSet()
        }
        val up = waiting - over.toSet()
        if (up.isEmpty()) {
            if (_ringing.value.isEmpty()) stop(context)
            return
        }
        val first = _ringing.value.isEmpty()
        _ringing.value = _ringing.value + up.map { it.id }
        store.ringingIds = store.ringingIds + up.map { it.id }
        val latest = up.last()
        if (first) {
            if (wake == null) wake = KidTimerApp.context.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KidTimer:ringing").apply { acquire(SILENCE_AFTER_MS + 60_000) }
            play(latest)
            // Ten minutes from when it started ringing: a ring handed back after Android closed the app goes on for what's
            // left of them, not ten more; a first ring, even a late one, gets all ten.
            val started = up.minOf { if (it.id in before) it.endsAt else now }
            val left = (SILENCE_AFTER_MS - (now - started)).coerceAtLeast(5_000)
            main.postDelayed({ Log.i(TAG, "silenced"); stop(KidTimerApp.context) }, left)
        }
        show(context, latest.id)
        Schedule.set(context)
    }

    /**
     * Android refused the ringing service: with "Alarms & reminders" taken away, the wake-up isn't an exact alarm, and
     * starting a foreground service from the background throws. Up to 1.1.0 that closed the app and the timer never
     * rang (seen on the emulator, Dec 1, 2026; CompactClock 1.0.5 found it first). It rings without the service: the
     * notice, posted by hand, opens the kid screen with Stop.
     */
    fun ringWithoutService(context: Context) {
        val due = due() ?: return
        runCatching { context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(context, due.id)) }
            .onFailure { Log.w(TAG, "notice: $it") }
        ring(context, null)
    }

    /** Stop pressed (or ten minutes went by): sound and buzz stop, and the timers that were up are done. */
    fun stop(context: Context) {
        main.removeCallbacksAndMessages(null)
        loop?.release()
        loop = null
        vibrator?.cancel()
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
        AlarmLevel.release(context, this)
        wake?.let { if (it.isHeld) it.release() }
        wake = null
        service?.let { it.stopForeground(Service.STOP_FOREGROUND_REMOVE); it.stopSelf() }
        service = null
        // The notice may have been posted by hand (see RingService), which stopForeground doesn't take away.
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
        KidTimerApp.store.remove(_ringing.value)
        KidTimerApp.store.ringingIds = emptySet()
        _ringing.value = emptyList()
        Schedule.set(context)
    }

    private fun play(timer: Timer) {
        val context = KidTimerApp.context
        val attrs = Sounds.alarm
        Sounds.stopListening()
        AlarmLevel.hold(context, this, KidTimerApp.store.now.volume)
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).build()
            .also { audio.requestAudioFocus(it) }
        loop = runCatching { Loop(Sounds.pcm(context, Sounds.ring(timer.sound, timer.picture, timer.voice)), attrs).also { it.start(START_VOLUME) } }
            .onFailure { Log.w(TAG, "sound: $it") }.getOrNull()
        startedAt = System.currentTimeMillis()
        louder()
        // Bouncy, like the sounds: two short buzzes and a longer one, then a rest.
        vibrator?.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 180, 140, 180, 140, 500, 900), 0), attrs)
    }

    /** The app's volume is now [level] (1 to 10, from Home's − / + or the side keys): kept, and heard at once if it rings. */
    fun setVolume(context: Context, level: Int): Int {
        val v = level.coerceIn(1, VOLUME_STEPS)
        KidTimerApp.store.update { it.copy(volume = v) }
        if (_ringing.value.isNotEmpty()) AlarmLevel.hold(context, this, v)
        return v
    }

    private fun louder() {
        val l = loop ?: return
        val f = ((System.currentTimeMillis() - startedAt).toFloat() / FADE_MS).coerceIn(0f, 1f)
        l.volume(START_VOLUME + (1 - START_VOLUME) * f)
        if (f < 1f) main.postDelayed(::louder, 500)
    }

    private fun show(context: Context, id: Int) {
        runCatching {
            context.startActivity(KidActivity.ringing(context, id).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        }.onFailure { Log.i(TAG, "kid screen not opened directly: $it") }
    }

    /**
     * The service's notice. MuditaOS doesn't show notices, but opens its full-screen screen: timer [id]'s kid screen,
     * whenever Android refuses [show] (none of the app's windows showing, as over the lock screen). Posted at once:
     * Android 12 holds a just-started service's notice back 10 s, and on the phone the kid screen came 10 s after the
     * sound. On MuditaOS 2.0, once Home has been pressed under the Kalm launcher, Android refuses [show] every time, so
     * the kid screen always rides on this notice: 10.2 s after the sound without "at once", 0.2 s with it (emulator
     * under Kalm, Nov 21).
     */
    fun notification(context: Context, id: Int): Notification {
        val open = PendingIntent.getActivity(context, 1, KidActivity.ringing(context, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.times_up))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(open)
            .apply { if (id != -1) setFullScreenIntent(open, true) }
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
            .build()
    }
}

/** Keeps the app alive while it rings (Android lets an exact alarm start it from the background). */
class RingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val due = Ringer.due()
        val n = Ringer.notification(this, due?.id ?: -1)
        if (Build.VERSION.SDK_INT >= 34) startForeground(Ringer.NOTIFICATION, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(Ringer.NOTIFICATION, n)
        // Restricted in the background (DuraSpeed's "Restricted", or Android's battery setting), Android refuses the
        // foreground without a word, and also the kid screen opened directly. No notice means no full-screen kid screen:
        // on the emulator the tune played with the screen dark, and kept playing after Android stopped the service 70 s
        // later. Posting the same notice by hand is always allowed, and its full-screen intent opens the kid screen; when
        // the foreground was allowed, this only updates it. Clock 1.0.3 found and fixed the same fault. Only when a timer is
        // up: with none, the service stops at once below, and a notice posted by hand would stay behind.
        if (due != null) {
            getSystemService(NotificationManager::class.java).notify(Ringer.NOTIFICATION, n)
            Ringer.ring(this, this)
        } else if (Ringer.ringing.value.isEmpty()) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        // If Android closes the app while it rings, it starts this again: the ring goes on for what's left of its ten
        // minutes. Up to 1.1.0 (START_NOT_STICKY) it ended for good, with nothing on screen (emulator, Dec 1, 2026).
        // Android 12 may hand back rings already stopped too: those find nothing due and stop at once.
        return START_REDELIVER_INTENT
    }
}
