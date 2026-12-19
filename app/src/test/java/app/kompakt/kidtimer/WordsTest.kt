package app.kompakt.kidtimer

import app.kompakt.kidtimer.model.Dial.Companion.MINUTE
import app.kompakt.kidtimer.model.Store
import app.kompakt.kidtimer.ui.leftWords
import app.kompakt.kidtimer.ui.lengthWords
import app.kompakt.kidtimer.ui.percent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Lengths, what's left and the volume in the phone's language (scripts/words.py), as short as they can be said. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class WordsTest {
    private val res get() = RuntimeEnvironment.getApplication().resources

    @Test fun lengthsAreSaidShortly() {
        assertEquals(listOf("10 min", "45 sec", "2:30", "1:05"), listOf(600, 45, 150, 65).map { lengthWords(res, it) })
    }

    /** Under the disc: minutes rounded up, and in the last minute the seconds. */
    @Test fun whatsLeftIsMinutesThenSeconds() {
        assertEquals(listOf("7 min", "2 min", "1 min", "59 sec", "1 sec"),
            listOf(6 * MINUTE + 20_000, MINUTE + 1, MINUTE, 58_200L, 1L).map { leftWords(res, it) })
    }

    @Test fun theVolumeIsAPercentage() = assertEquals(listOf("10%", "40%", "100%"), listOf(1, 4, 10).map { percent(it) })

    @Test @Config(qualifiers = "pl") fun inPolish() {
        assertEquals(listOf("10 min", "45 sek.", "2:30"), listOf(600, 45, 150).map { lengthWords(res, it) })
        assertEquals("Minutnik 1", Store(RuntimeEnvironment.getApplication()).nextName())
        assertEquals("5 minut", res.getQuantityString(R.plurals.minutes, 5, 5))
        assertEquals("2 minuty", res.getQuantityString(R.plurals.minutes, 2, 2))
    }

    @Test @Config(qualifiers = "de") fun inGerman() {
        assertEquals(listOf("10 Min.", "45 Sek."), listOf(600, 45).map { lengthWords(res, it) })
        assertEquals("Noch 7 Min.", res.getString(R.string.time_left, leftWords(res, 6 * MINUTE + 1)))
    }

    /** The app's name and the label under its icon are the same in every language. */
    @Test @Config(qualifiers = "fr") fun theNamesStay() {
        assertEquals("Kid Timer", res.getString(R.string.app_name))
        assertEquals("Kid timer", res.getString(R.string.label))
    }
}
