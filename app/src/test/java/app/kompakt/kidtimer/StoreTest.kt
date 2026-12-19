package app.kompakt.kidtimer

import android.app.AlarmManager
import app.kompakt.kidtimer.model.Dial.Companion.MINUTE
import app.kompakt.kidtimer.model.Store
import app.kompakt.kidtimer.ring.Ringer
import app.kompakt.kidtimer.ring.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The choices and the running timers are kept, so a restart of the app (or the phone) carries on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class StoreTest {
    private fun store() = Store(RuntimeEnvironment.getApplication())

    @Test fun choicesAreKept() {
        assertEquals(4, store().now.volume)
        store().update { it.copy(seconds = 150, sound = "cuckoo", picture = "shark", volume = 9) }
        val p = store().now
        assertEquals(150, p.seconds)
        assertEquals("cuckoo", p.sound)
        assertEquals("shark", p.picture)
        assertEquals(9, p.volume)
    }

    /** One volume for the whole app, from 10 % to 100 %: the side keys and − / + can't take it past either end. */
    @Test fun theVolumeStaysBetweenOneAndTen() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals(10, Ringer.setVolume(app, 14))
        assertEquals(1, Ringer.setVolume(app, 0))
        assertEquals(5, Ringer.setVolume(app, 5))
        assertEquals(5, KidTimerApp.store.now.volume)
    }

    @Test fun timersAreKeptUntilRemoved() {
        val s = store()
        s.update { it.copy(seconds = 15 * 60, sound = "farm", picture = "train") }
        val a = s.start("Bath", now = 1_000_000)
        s.update { it.copy(seconds = 5 * 60, sound = "alarm", picture = "cat") }
        val b = s.start(now = 1_000_000)
        assertEquals(15 * MINUTE, a.totalMs)
        assertEquals(1_000_000 + 15 * MINUTE, a.endsAt)
        // Each keeps the length, sound and picture it started with; the soonest to end comes first.
        assertEquals(listOf(b, a), store().timers.value)
        assertEquals("farm" to "train", a.sound to a.picture)
        assertTrue(a.id != b.id)
        s.remove(listOf(b.id))
        assertEquals(listOf(a), store().timers.value)
        assertNull(store().get(b.id))
    }

    /** +30 s: the timer ends later and its disc's whole turn grows, so the disc still starts from full. */
    @Test fun aTimerCanRunLonger() {
        val s = store()
        s.update { it.copy(seconds = 5 * 60) }
        val a = s.start("Bath", now = 0)
        val b = s.start("Teeth", now = 10_000)
        s.extend(a.id, 30_000)
        val longer = store().get(a.id)!!
        assertEquals(5 * MINUTE + 30_000, longer.totalMs)
        assertEquals(a.endsAt + 30_000, longer.endsAt)
        // Now it ends after Teeth, so it's listed after it.
        assertEquals(listOf(b.id, a.id), store().timers.value.map { it.id })
    }

    @Test fun unnamedTimersAreNumberedFromTheLowestFree() {
        val s = store()
        val one = s.start(" ", now = 0)
        val two = s.start(now = 0)
        val bath = s.start("Bath", now = 0)
        assertEquals(listOf("Timer 1", "Timer 2", "Bath"), listOf(one.name, two.name, bath.name))
        s.remove(listOf(one.id))
        assertEquals("Timer 1", s.start(now = 0).name)
        assertEquals("Timer 3", s.nextName())
    }

    @Test fun aTimerThatEndedLongAgoIsClearedNotRung() {
        val app = RuntimeEnvironment.getApplication()
        val s = KidTimerApp.store
        s.update { it.copy(seconds = 5 * 60) }
        val t = s.start(now = System.currentTimeMillis() - 5 * MINUTE - 30_000)
        // Back within a minute of the end (the wake-up itself starting the app): it's set to ring.
        Schedule.again(app, now = t.endsAt + 30_000)
        assertNotNull(s.get(t.id))
        assertNotNull(shadowOf(app.getSystemService(AlarmManager::class.java)).nextScheduledAlarm)
        // Long after (the app was stopped, or the phone off): it's over.
        Schedule.again(app, now = t.endsAt + 10 * MINUTE)
        assertNull(s.get(t.id))
    }

    /** Up to 1.5.2 the length was kept in minutes. */
    /**
     * A timer that went off and wasn't stopped (Android closed the app while it rang) is kept within its ten minutes, so
     * its ring comes back; one past them, or from before the phone's last restart, is cleared. Before 1.1.1 it was
     * cleared after a minute, like any other.
     */
    @Test fun aRingCutShortComesBackWithinItsTenMinutes() {
        val app = RuntimeEnvironment.getApplication()
        val s = KidTimerApp.store
        s.update { it.copy(seconds = 60) }
        val cut = s.start("Shoes on", now = 0)
        val plain = s.start("Bath", now = 0)
        val old = s.start("Teeth", now = -9 * MINUTE)
        val beforeBoot = s.start("Coats", now = 0)
        s.ringingIds = setOf(cut.id, old.id, beforeBoot.id)
        val now = cut.endsAt + 3 * MINUTE
        // No restart since they ended: Bath (never went off) is cleared after its minute, Teeth after its ten.
        Schedule.again(app, now = now, bootedAt = 0)
        assertEquals(listOf("Coats", "Shoes on"), s.timers.value.map { it.name }.sorted())
        assertEquals(setOf(cut.id, beforeBoot.id), s.ringingIds)
        // The phone restarted after they ended: over, as the terms say.
        Schedule.again(app, now = now, bootedAt = beforeBoot.endsAt + 1)
        assertEquals(listOf<String>(), s.timers.value.map { it.name })
        assertEquals(setOf<Int>(), s.ringingIds)
    }

    @Test fun aLengthKeptInMinutesCarriesOn() {
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("kidtimer", 0).edit().putString("prefs", """{"minutes":7,"sound":"farm"}""").commit()
        assertEquals(420, store().now.seconds)
    }

    @Test fun theOneTimerOfEarlierVersionsCarriesOn() {
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("kidtimer", 0).edit().putString("run", """{"total":600000,"endsAt":5000000,"sound":"farm"}""").commit()
        val t = store().timers.value.single()
        assertEquals("Timer 1" to 600_000L, t.name to t.totalMs)
    }
}
