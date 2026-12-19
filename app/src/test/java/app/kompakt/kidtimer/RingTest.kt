package app.kompakt.kidtimer

import android.app.Notification
import android.app.NotificationManager
import android.media.AudioManager
import app.kompakt.kidtimer.ring.Ringer
import app.kompakt.kidtimer.sound.AlarmLevel
import app.kompakt.kidtimer.sound.Sounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The ringing notice opens the kid screen when Android won't let the app open it itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class RingTest {
    private val notice = Ringer.notification(RuntimeEnvironment.getApplication(), 7)

    @Test fun theNoticeOpensTheKidScreen() {
        assertNotNull(notice.fullScreenIntent)
        assertEquals(7, shadowOf(notice.fullScreenIntent).savedIntent.getIntExtra(KidActivity.ID, -1))
        assertEquals(Notification.CATEGORY_ALARM, notice.category)
    }

    /** With character sounds on, a ring is the call, a breath, then the tune; off, just the tune. */
    @Test fun aRingIsTheCallThenTheTune() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals("farm+bear", Sounds.ring("farm", "bear", voice = true))
        assertEquals("farm", Sounds.ring("farm", "bear", voice = false))
        val call = Sounds.pcm(app, Sounds.CALL + "bear")
        val tune = Sounds.pcm(app, "farm")
        val ring = Sounds.pcm(app, "farm+bear")
        assertTrue(ring.size > call.size + tune.size)
        assertTrue(call.contentEquals(ring.copyOfRange(0, call.size)))
        assertTrue(tune.contentEquals(ring.copyOfRange(ring.size - tune.size, ring.size)))
    }

    /**
     * A timer's volume holds the phone's alarm volume at its level while it plays (4 of 10 is 6 of the phone's 15), and
     * puts it back after; a preview ending mid-ring gives the ring its level back.
     */
    @Test fun eachTimerPlaysAtItsOwnVolumeAndPutsTheAlarmVolumeBack() {
        val app = RuntimeEnvironment.getApplication()
        val am = app.getSystemService(AudioManager::class.java)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        assertEquals(listOf(2, 6, 15), listOf(1, 4, 10).map { AlarmLevel.index(it, 15) })
        am.setStreamVolume(AudioManager.STREAM_ALARM, 3, 0)
        val ring = Any()
        val preview = Any()
        AlarmLevel.hold(app, ring, 4)
        assertEquals(AlarmLevel.index(4, max), am.getStreamVolume(AudioManager.STREAM_ALARM))
        AlarmLevel.hold(app, preview, 10)
        assertEquals(max, am.getStreamVolume(AudioManager.STREAM_ALARM))
        AlarmLevel.release(app, preview)
        assertEquals(AlarmLevel.index(4, max), am.getStreamVolume(AudioManager.STREAM_ALARM))
        AlarmLevel.release(app, ring)
        assertEquals(3, am.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    /** Android 12 holds a new service's notice back 10 s unless it asks to be shown at once (on the phone, 1.0.1's was). */
    @Test fun theNoticeIsPostedAtOnce() {
        val now = Notification::class.java.getMethod("shouldShowForegroundImmediately").invoke(notice) as Boolean
        assertTrue(now)
    }

    /**
     * Restricted in the background, Android refuses the ringing service's foreground, so RingService posts the notice
     * by hand. Stop takes that one away too (stopForeground only takes away its own); before 1.0.1 it stayed.
     */
    @Test fun stopTakesAwayANoticePostedByHand() {
        val app = RuntimeEnvironment.getApplication()
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.notify(Ringer.NOTIFICATION, notice)
        assertEquals(1, shadowOf(nm).allNotifications.size)
        Ringer.stop(app)
        assertEquals(0, shadowOf(nm).allNotifications.size)
    }

    /** Android starts the ringing service again if it closes the app while it rings; a ring already stopped finds nothing. */
    @Test fun aRingIsHandedBackIfTheAppIsClosed() {
        val svc = org.robolectric.Robolectric.buildService(app.kompakt.kidtimer.ring.RingService::class.java).create().get()
        assertEquals(android.app.Service.START_REDELIVER_INTENT, svc.onStartCommand(null, 0, 1))
        assertTrue(Ringer.ringing.value.isEmpty())
    }

    /** Stop forgets which timers went off, so nothing comes back after it. */
    @Test fun stopForgetsWhatWentOff() {
        val app = RuntimeEnvironment.getApplication()
        KidTimerApp.store.ringingIds = setOf(3, 4)
        Ringer.stop(app)
        assertEquals(setOf<Int>(), KidTimerApp.store.ringingIds)
    }

    /** With no foreground service allowed, a timer that's up still rings, its notice opening the kid screen. */
    @Test fun aTimerRingsWithoutItsService() {
        val app = RuntimeEnvironment.getApplication()
        val nm = app.getSystemService(NotificationManager::class.java)
        val t = KidTimerApp.store.start("Shoes on", now = System.currentTimeMillis() - 2 * KidTimerApp.store.now.seconds * 1000L)
        try {
            Ringer.ringWithoutService(app)
            assertEquals(listOf(t.id), Ringer.ringing.value)
            assertEquals(setOf(t.id), KidTimerApp.store.ringingIds)
            assertNotNull(shadowOf(nm).allNotifications.single().fullScreenIntent)
        } finally {
            Ringer.stop(app)
        }
        assertTrue(Ringer.ringing.value.isEmpty())
        assertEquals(0, shadowOf(nm).allNotifications.size)
    }
}
