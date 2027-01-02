package remy.app

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.util.DataSource
import remy.core.Category
import remy.core.Alert
import remy.core.Reminder
import remy.core.Status
import java.io.File
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/** The Android side: one system alarm, the notification buttons, and what happens around a restart. */
@RunWith(RobolectricTestRunner::class)
class AlarmFlowTest {
    private val app = RuntimeEnvironment.getApplication() as App
    private val store get() = app.store
    private val zone = TimeZoneContext.System.currentTimeZone()
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val notes = shadowOf(app.getSystemService(NotificationManager::class.java))

    private fun minute(ahead: Int) = (Clock.System.now() + ahead.minutes).toLocalDateTime(zone).let { it.hour * 60 + it.minute }

    @After fun quiet() = Ring.clear()

    init {
        shadowOf(app as Application).grantPermissions("android.permission.POST_NOTIFICATIONS")
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    /** A reminder due right now: saved a little ahead of time, then moved back. */
    private fun due(r: Reminder) = runBlocking {
        val m = minute(0)
        store.change { b -> save(b, r.copy(times = listOf(m))) }
        val id = store.book.value!!.reminders.last().id
        store.change { b ->
            val dose = remy.core.Dose((b.doses.maxOfOrNull { it.id } ?: 0) + 1, id, today, m)
            b.copy(doses = b.doses.filterNot { it.reminderId == id } + dose)
        }
        store.book.value!!.doses.last()
    }

    private fun press(title: String) {
        val n = notes.allNotifications.last()
        val a = n.actions.first { it.title.toString().startsWith(title) }
        val intent: Intent = shadowOf(a.actionIntent).savedIntent
        runBlocking { handle(store, app, intent) }
    }

    @Test fun `saving sets one exact alarm, and it survives a restart`() = runBlocking {
        store.change { save(it, Reminder(name = "Losartan", category = Category.MED, times = listOf(480, 1200))) }
        val at = alarms.scheduledAlarms.single()
        assertNotNull(at.alarmClockInfo)
        val fresh = Store(app)
        fresh.wake()
        assertEquals(store.book.value, fresh.book.value)
        assertEquals(at.triggerAtMs, alarms.scheduledAlarms.single().triggerAtMs)
    }

    @Test fun `a notification can be snoozed and then taken`() = runBlocking {
        val d = due(Reminder(name = "Vitamin D", category = Category.MED, snooze = 20))
        store.wake()
        assertEquals("Vitamin D", notes.allNotifications.single().extras.getString("android.title"))
        press("Snooze 20")
        assertTrue(notes.allNotifications.isEmpty())
        val again = store.book.value!!.doses.first { it.id == d.id }.againAt!!
        assertEquals(20.0, (again - Clock.System.now()).inWholeSeconds / 60.0, 0.1)
        assertEquals(again.toEpochMilliseconds(), alarms.scheduledAlarms.single().triggerAtMs)

        // Put the snooze in the past, as if the time had come.
        store.change { b -> b.copy(doses = b.doses.map { if (it.id == d.id) it.copy(againAt = Clock.System.now(), snoozedTo = Clock.System.now()) else it }) }
        store.wake()
        press("Take")
        assertEquals(Status.DONE, store.book.value!!.doses.first { it.id == d.id }.status)
        assertTrue(notes.allNotifications.isEmpty())
    }

    @Test fun `a full-screen alarm starts ringing and stops once answered`() = runBlocking {
        val d = due(Reminder(name = "Eye drops", category = Category.MED, alert = Alert.FULL_SCREEN))
        store.wake()
        assertEquals(listOf(d.id), Ring.ids.value)
        val started = shadowOf(app as Application).nextStartedService
        assertEquals(RingService::class.java.name, started.component!!.className)
        val service = Robolectric.buildService(RingService::class.java, started).create().startCommand(0, 1)
        val n = shadowOf(service.get()).lastForegroundNotification
        assertNotNull(n.fullScreenIntent)
        assertEquals(listOf("Take", "Snooze 10 min", "Skip"), n.actions.map { it.title.toString() })
        store.change { done(it, listOf(d.id)) }
        assertTrue(Ring.ids.value.isEmpty())
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
        Unit
    }

    private val copy = DataSource.toDataSource(app, Uri.fromFile(File(app.createDeviceProtectedStorageContext().filesDir, "alarm-sound")))
    private val usual = DataSource.toDataSource(app, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))

    /** What an alarm tries to play, in order, until one works. */
    private fun played(broken: DataSource? = null): List<DataSource> {
        val tried = mutableListOf<DataSource>()
        ShadowMediaPlayer.setMediaInfoProvider { source ->
            tried += source
            ShadowMediaPlayer.MediaInfo()
        }
        if (broken != null) ShadowMediaPlayer.addException(broken, IOException("broken"))
        val scope = CoroutineScope(Job())
        Sound(app, store.settings.value, store.tones.file, scope).apply { start(); stop() }
        scope.cancel()
        return tried.distinct()
    }

    @Test fun `alarms ring with the sound that was picked`() = runBlocking {
        val sound = Uri.parse("content://media/internal/audio/media/42")
        assertEquals(listOf(usual), played())

        shadowOf(app.contentResolver).registerInputStream(sound, "la la la".byteInputStream())
        assertTrue(store.tones.pick(sound))
        assertEquals(listOf(copy), played())
        // Also after the app restarts, when the original can no longer be read.
        val again = Store(app).tones
        assertEquals(sound.toString(), again.picked.value!!.uri)
        assertEquals("la la la", File(again.file!!.path!!).readText())
        // One that can't be read changes nothing.
        val gone = Uri.parse("content://media/internal/audio/media/43")
        shadowOf(app.contentResolver).registerInputStreamSupplier(gone) { throw IOException("gone") }
        assertEquals(false, store.tones.pick(gone))
        assertEquals(sound.toString(), store.tones.picked.value!!.uri)
        assertEquals(listOf(copy), played())
        // A copy that won't play never leaves an alarm silent.
        assertEquals(usual, played(broken = copy).last())

        assertTrue(store.tones.pick(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)))
        assertNull(store.tones.picked.value)
        assertNull(Store(app).tones.picked.value)
        assertEquals(listOf(usual), played())
    }

    /** Rings with the phone unlocked and in use, and returns the service. */
    private fun ringInUse(over: Boolean): RingService {
        ShadowSettings.setCanDrawOverlays(over)
        shadowOf(app.getSystemService(PowerManager::class.java)).turnScreenOn(true)
        due(Reminder(name = "Eye drops", category = Category.MED, alert = Alert.FULL_SCREEN))
        runBlocking { store.wake() }
        return Robolectric.buildService(RingService::class.java, shadowOf(app as Application).nextStartedService).create().startCommand(0, 1).get()
    }

    @Test fun `with permission an alarm opens while the phone is in use`() {
        val service = ringInUse(over = true)
        assertEquals(AlarmActivity::class.java.name, shadowOf(app as Application).nextStartedActivity.component!!.className)
        assertEquals("on-screen", shadowOf(service).lastForegroundNotification.channelId)
        // It never opened here, as if the phone had blocked it, so the notification has to pop up.
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        assertEquals("alarms", notes.allNotifications.last().channelId)
        service.onDestroy()
    }

    @Test fun `without permission an alarm pops up as a notification`() {
        val service = ringInUse(over = false)
        assertNull(shadowOf(app as Application).nextStartedActivity)
        assertEquals("alarms", shadowOf(service).lastForegroundNotification.channelId)
        service.onDestroy()
    }

    @Test fun `an unanswered alarm leaves a notification`() = runBlocking {
        due(Reminder(name = "Eye drops", category = Category.MED, alert = Alert.FULL_SCREEN))
        store.wake()
        Ring.leaveNotes(app)
        assertTrue(Ring.ids.value.isEmpty())
        assertEquals("Eye drops", notes.allNotifications.single().extras.getString("android.title"))
    }

    @Test fun `turning everything off clears the alarm`() = runBlocking {
        store.change { save(it, Reminder(name = "Walk")) }
        store.change { turn(it, 1, false) }
        assertNull(alarms.scheduledAlarms.firstOrNull())
    }

    @Test fun `a backup restores everything, and junk changes nothing`() = runBlocking {
        store.change { save(it, Reminder(name = "Walk")) }
        val text = store.backup()
        store.change { delete(it, 1) }
        assertTrue(runCatching { store.restore("nope") }.isFailure)
        store.set { it.copy(online = true) }
        val open = store.backup()
        store.set { it.copy(online = false) }
        store.restore(open)
        assertEquals("a file can't allow going online", false, store.settings.value.online)
        store.restore(text)
        assertEquals("Walk", store.book.value!!.reminders.single { !it.deleted }.name)
        assertEquals(store.book.value, Store(app).also { it.wake() }.book.value)
    }
}
