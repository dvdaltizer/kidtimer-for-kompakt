package app.kompakt.kidtimer.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Log
import app.kompakt.kidtimer.KidTimerApp
import app.kompakt.kidtimer.model.VOLUME_STEPS
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * The end sounds as samples, made by [Tunes] and [Calls] the first time each is needed and kept in the app's files, so a
 * ring starts at once. Bump [VERSION] whenever a tune or call changes, so the old renders are made again.
 *
 * An id is a tune's ("jungle"), a character's call ([CALL] and its picture, "call-bear"), or a ring of both
 * ("jungle+bear": the call, a breath, then the tune, round and round), which is put together from the other two.
 */
object Sounds {
    private const val TAG = "KidTimerSound"
    private const val VERSION = 2
    const val CALL = "call-"
    /** The breath between a character's call and its tune. */
    private const val GAP_S = 0.35

    /** What timer [sound] with [picture] plays when it's up: the tune, after the character's call if [voice] is on. */
    fun ring(sound: String, picture: String, voice: Boolean) = if (voice) "${Tunes.byId(sound).id}+${Calls.byId(picture).id}" else Tunes.byId(sound).id
    private val made = mutableMapOf<String, ShortArray>()

    val alarm: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    /**
     * [id]'s samples. Nothing is locked while a sound is made, so asking for one never waits behind another; two
     * threads may make the same one at once, which costs only time (the file is written whole, then renamed).
     */
    fun pcm(context: Context, id: String): ShortArray {
        synchronized(made) { made[id] }?.let { return it }
        val pcm = if ('+' in id) {
            val (tune, picture) = id.split('+', limit = 2)
            val call = pcm(context, CALL + picture)
            val loop = pcm(context, tune)
            ShortArray(call.size + (GAP_S * Mix.RATE).toInt() + loop.size).also {
                call.copyInto(it)
                loop.copyInto(it, it.size - loop.size)
            }
        } else load(context, id) ?: make(id).render().also { save(context, id, it) }
        synchronized(made) { made[id] = pcm }
        return pcm
    }

    private fun make(id: String): Mix = if (id.startsWith(CALL)) Calls.byId(id.removePrefix(CALL)).make() else Tunes.byId(id).make()

    /** The file for [id], named by the tune or call it turns out to be (an unknown id falls back to the first). */
    private fun name(id: String) = if (id.startsWith(CALL)) CALL + Calls.byId(id.removePrefix(CALL)).id else Tunes.byId(id).id

    /** Makes [ids] ready ahead of time, one after another, off the main thread. */
    fun prepare(context: Context, vararg ids: String) {
        thread(name = "sounds") { for (id in ids) runCatching { pcm(context, id) }.onFailure { Log.w(TAG, "prepare $id: $it") } }
    }

    private fun file(context: Context, id: String) = File(context.noBackupFilesDir, "sounds/${name(id)}-v$VERSION.pcm")

    private fun load(context: Context, id: String): ShortArray? = runCatching {
        val bytes = file(context, id).takeIf { it.exists() }?.readBytes() ?: return null
        ShortArray(bytes.size / 2).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
    }.getOrNull()

    private fun save(context: Context, id: String, pcm: ShortArray) {
        runCatching {
            val f = file(context, id)
            f.parentFile?.mkdirs()
            f.parentFile?.listFiles()?.filter { it.name.startsWith("${name(id)}-v") && !it.name.startsWith(f.name) }?.forEach { it.delete() }
            val bytes = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            bytes.asShortBuffer().put(pcm)
            val part = File(f.path + ".part-" + Thread.currentThread().id)
            part.writeBytes(bytes.array())
            if (!part.renameTo(f)) part.delete()
        }.onFailure { Log.w(TAG, "save $id: $it") }
    }

    // region Listening while choosing

    private val main = Handler(Looper.getMainLooper())
    private var preview: Loop? = null
    /** Counts requests, so a sound that finishes being made after another was chosen (or the screen left) stays quiet. */
    private var asked = 0

    /** Plays [id] once through at volume [level], as it will sound when the time is up; at most [maxMs] of it, faded out. */
    fun listen(context: Context, id: String, level: Int, maxMs: Long = Long.MAX_VALUE) {
        stopListening()
        AlarmLevel.hold(context, this, level)
        val token = asked
        thread(name = "listen-$id") {
            val pcm = runCatching { pcm(context, id) }.getOrNull() ?: return@thread
            main.post {
                if (token != asked) return@post
                val play = runCatching { Loop(pcm, alarm, once = true).also { it.start(1f) } }.getOrNull()
                preview = play
                val whole = pcm.size * 1000L / Mix.RATE
                if (whole <= maxMs) main.postDelayed(::stopListening, whole + 300)
                else {
                    main.postDelayed({ play?.volume(0.5f) }, maxMs - 200)
                    main.postDelayed({ play?.volume(0.2f) }, maxMs - 100)
                    main.postDelayed(::stopListening, maxMs)
                }
            }
        }
    }

    fun stopListening() {
        asked++
        main.removeCallbacksAndMessages(null)
        preview?.release()
        preview = null
        AlarmLevel.release(KidTimerApp.context, this)
    }

    // endregion
}

/**
 * A timer's volume made real: while its sound plays, the phone's alarm volume is held at the timer's level (1 to
 * [VOLUME_STEPS] of the way up), and put back as it was once nothing plays. So each timer is as loud as it was set,
 * whatever the phone's alarm volume happens to be, and other alarms keep theirs. The ring and a preview each hold it as
 * their own [owner]; the latest holder's level counts, so a preview ending mid-ring gives the ring its level back.
 */
object AlarmLevel {
    private var saved: Int? = null
    private val levels = linkedMapOf<Any, Int>()

    /** The alarm volume index for [level] on a stream that goes up to [max]: never silent. */
    fun index(level: Int, max: Int) = ((level.coerceIn(1, VOLUME_STEPS) * max + VOLUME_STEPS / 2) / VOLUME_STEPS).coerceAtLeast(1)

    @Synchronized
    fun hold(context: Context, owner: Any, level: Int) {
        val am = context.getSystemService(AudioManager::class.java)
        if (saved == null) saved = am.getStreamVolume(AudioManager.STREAM_ALARM)
        levels.remove(owner)
        levels[owner] = level
        set(am, level)
    }

    @Synchronized
    fun release(context: Context, owner: Any) {
        if (levels.remove(owner) == null) return
        val am = context.getSystemService(AudioManager::class.java)
        val now = levels.values.lastOrNull()
        if (now != null) set(am, now)
        else {
            saved?.let { v -> runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, v, 0) } }
            saved = null
        }
    }

    private fun set(am: AudioManager, level: Int) {
        runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, index(level, am.getStreamMaxVolume(AudioManager.STREAM_ALARM)), 0) }
    }
}

/**
 * A sound played round and round (or [once]) by AudioTrack in static mode, whose loop points go round with no gap
 * (MediaPlayer's looping can leave one).
 */
class Loop(pcm: ShortArray, attrs: AudioAttributes, once: Boolean = false) {
    private val track: AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(attrs)
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Mix.RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(pcm.size * 2)
        .build()

    init {
        track.write(pcm, 0, pcm.size)
        if (!once) track.setLoopPoints(0, pcm.size, -1)
    }

    fun start(volume: Float) {
        volume(volume)
        track.play()
    }

    fun volume(v: Float) { runCatching { track.setVolume(v) } }

    fun release() {
        runCatching { track.stop() }
        track.release()
    }
}
