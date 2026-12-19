package app.kompakt.kidtimer.model

import android.content.Context
import app.kompakt.kidtimer.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** The parent's last choices, kept as one small record: the next timer starts with them. */
data class Prefs(
    /** The length last chosen, in seconds (a quick choice is whole minutes; Other can be any minutes and seconds). */
    val seconds: Int = 600,
    /** The end sound's id (see `sound/Tunes.kt`). */
    val sound: String = "jungle",
    /** The end picture's id (see `ui/Pictures.kt`). */
    val picture: String = "smiley",
    /** The character makes its sound (see `sound/Calls.kt`) before the tune. */
    val voices: Boolean = true,
    /**
     * How loud every timer's end sound is, 1 to [VOLUME_STEPS] (4 is 40 %): the phone's alarm volume while it plays. One
     * for the whole app, shown on Home.
     */
    val volume: Int = 4,
)

/** A timer's volume runs from 1 to this, shown as tenths ("40 %"). */
const val VOLUME_STEPS = 10

/**
 * A timer running (or ringing): its [name], its whole length and when it ends (ms since 1970, so it survives a restart
 * of the phone), with the sound and picture it was started with, and whether the picture's character makes its sound.
 */
data class Timer(val id: Int, val name: String, val totalMs: Long, val endsAt: Long, val sound: String, val picture: String,
                 val voice: Boolean = true) {
    fun left(now: Long) = (endsAt - now).coerceAtLeast(0)
    fun done(now: Long) = now >= endsAt
    /** The kid screen's disc: a whole turn is the whole time, so it starts full. */
    val face get() = Dial(totalMs)
}

class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("kidtimer", Context.MODE_PRIVATE)
    private val _values = MutableStateFlow(loadPrefs())
    private val _timers = MutableStateFlow(loadTimers())
    val values: StateFlow<Prefs> = _values
    val now: Prefs get() = _values.value
    /** The timers running or ringing, the soonest to end first. */
    val timers: StateFlow<List<Timer>> = _timers

    fun get(id: Int): Timer? = _timers.value.firstOrNull { it.id == id }

    fun update(change: (Prefs) -> Prefs) {
        val v = change(_values.value)
        _values.value = v
        prefs.edit().putString("prefs", JSONObject().apply {
            put("seconds", v.seconds); put("sound", v.sound); put("picture", v.picture); put("voices", v.voices); put("volume", v.volume)
        }.toString()).apply()
    }

    /** Starts a timer of the chosen length, sound and picture, called [name] or, left blank, "Timer 1", "Timer 2"… */
    fun start(name: String = "", now: Long = System.currentTimeMillis()): Timer {
        val p = _values.value
        val id = prefs.getInt("nextId", 1)
        prefs.edit().putInt("nextId", id + 1).apply()
        val t = Timer(id, name.trim().ifEmpty { nextName() }, p.seconds * 1000L, now + p.seconds * 1000L, p.sound, p.picture,
            p.voices)
        setTimers(_timers.value + t)
        return t
    }

    /** The name a timer left unnamed gets: "Timer" (in the phone's language) and the lowest number no running timer has. */
    fun nextName(): String {
        val taken = _timers.value.map { it.name }.toSet()
        return generateSequence(1) { it + 1 }.map { context.getString(R.string.timer_n, it) }.first { it !in taken }
    }

    /** Timer [id] runs [ms] longer: it ends later, and its disc's whole turn grows with it, so the disc stays true. */
    fun extend(id: Int, ms: Long) = setTimers(_timers.value.map { if (it.id == id) it.copy(totalMs = it.totalMs + ms, endsAt = it.endsAt + ms) else it })

    fun remove(ids: Collection<Int>) {
        if (ids.isNotEmpty()) setTimers(_timers.value.filter { it.id !in ids })
    }

    /**
     * The timers that went off and haven't been stopped yet, kept on disk at once, so a ring Android cut short (the app
     * killed while it rang) comes back rather than being cleared as a timer that ended long ago (see Schedule.again).
     */
    var ringingIds: Set<Int>
        get() = prefs.getString("ringing", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet()
        set(v) { prefs.edit().putString("ringing", v.sorted().joinToString(",")).commit() }

    private fun setTimers(list: List<Timer>) {
        val sorted = list.sortedWith(compareBy({ it.endsAt }, { it.id }))
        _timers.value = sorted
        prefs.edit().putString("timers", JSONArray().apply {
            for (t in sorted) put(JSONObject().apply {
                put("id", t.id); put("name", t.name); put("total", t.totalMs); put("endsAt", t.endsAt)
                put("sound", t.sound); put("picture", t.picture); put("voice", t.voice)
            })
        }.toString()).remove("run").apply()
    }

    private fun loadPrefs(): Prefs {
        val o = prefs.getString("prefs", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return Prefs()
        val d = Prefs()
        return Prefs(
            // Up to 1.5.2 the length was kept in minutes.
            seconds = (if (o.has("seconds")) o.optInt("seconds") else o.optInt("minutes", d.seconds / 60) * 60).coerceIn(1, MAX_SECONDS),
            sound = o.optString("sound", d.sound),
            picture = o.optString("picture", d.picture),
            voices = o.optBoolean("voices", d.voices),
            volume = o.optInt("volume", d.volume).coerceIn(1, VOLUME_STEPS),
        )
    }

    private fun loadTimers(): List<Timer> {
        val a = prefs.getString("timers", null)?.let { runCatching { JSONArray(it) }.getOrNull() }
        if (a != null) return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Timer(o.optInt("id"), o.optString("name"), o.optLong("total"), o.optLong("endsAt"), o.optString("sound"),
                o.optString("picture", "smiley"), o.optBoolean("voice", true)).takeIf { it.totalMs > 0 }
        }
        // Up to 1.1.0 there was one timer, kept as "run".
        val o = prefs.getString("run", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return emptyList()
        return listOfNotNull(Timer(0, context.getString(R.string.timer_n, 1), o.optLong("total"), o.optLong("endsAt"), o.optString("sound"), "smiley").takeIf { it.totalMs > 0 })
    }

    companion object {
        /** The quick choices on the first screen, in minutes. */
        val QUICK = listOf(1, 2, 5, 10, 15, 20, 30, 60)
        /** Three hours is the longest a timer can be typed. */
        const val MAX_SECONDS = 180 * 60

        /** The length [digits] typed from the right stand for, in seconds: the last two are seconds, the rest minutes (2 3 0 is 2:30). */
        fun seconds(digits: String): Int {
            val d = digits.padStart(3, '0')
            return d.dropLast(2).toInt() * 60 + d.takeLast(2).toInt()
        }

        /** The digits typed so far with one more [digit], or null if that's past three hours (a leading 0 is dropped). */
        fun typed(digits: String, digit: Int): String? {
            val v = (digits + digit).trimStart('0')
            return if (v.isNotEmpty() && v.length <= 5 && seconds(v) <= MAX_SECONDS) v else null
        }
    }
}
