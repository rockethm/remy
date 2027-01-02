package remy.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.RingtoneManager
import android.net.Uri
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import remy.app.ui.AlarmLine
import remy.app.ui.AlarmScreen
import remy.app.ui.Home
import remy.app.ui.Phone
import remy.app.ui.Problem
import remy.app.ui.Side
import remy.app.ui.Tab
import remy.app.ui.Ui
import remy.app.ui.View
import remy.core.Alert
import remy.core.Book
import remy.core.Category
import remy.core.DoseUnit
import remy.core.Engine
import remy.core.Reminder
import remy.core.Repeat
import remy.core.Settings
import java.io.File

/** Taps through the app, and draws each screen to build/screens to look at. */
@RunWith(RobolectricTestRunner::class)
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val zone = TimeZone.of("America/Sao_Paulo")
    private val now = LocalDateTime.parse("2026-12-31T13:52").toInstant(zone)
    private val store get() = (rule.activity.application as App).store
    private val ui by lazy { Ui(store) }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun sample(): Book {
        var b = Book()
        val first = Engine(LocalDateTime.parse("2026-11-15T23:59").toInstant(zone), zone)
        listOf(
            Reminder(name = "Losartan 50 mg", category = Category.MED, alert = Alert.FULL_SCREEN),
            Reminder(name = "Vitamin D", category = Category.MED, unit = DoseUnit.CAPSULE),
            Reminder(name = "Water the plants", category = Category.PLANTS, repeat = Repeat.DAYS, days = setOf(0, 3), times = listOf(630)),
            Reminder(name = "Eye drops", category = Category.MED, unit = DoseUnit.DROP, times = listOf(840, 1320), alert = Alert.FULL_SCREEN),
            Reminder(name = "Evening walk", category = Category.MOVE, times = listOf(1110)),
        ).forEach { b = first.save(b, it) }
        val e = Engine(now, zone)
        b = e.fill(b)
        val today = LocalDate(2026, 12, 31)
        val missed = setOf(3, 9, 14, 21)
        b = e.done(b, b.doses.filter { d ->
            if (d.date == today) d.minute == 480 else d.date.day !in missed || (d.minute < 800 && d.date.day != 14)
        }.map { it.id })
        return b
    }

    private fun home(book: Book, settings: Settings = Settings(), phone: Phone = Phone(null)) = rule.setContent {
        Themed { Home(ui, View(book, settings, now, zone, LocalDate(2026, 12, 31)), phone) }
    }

    @Test fun pages() {
        home(sample())
        shot("today")
        rule.runOnUiThread { ui.tab = Tab.REMINDERS }
        shot("reminders")
        rule.runOnUiThread { ui.tab = Tab.HISTORY }
        shot("history")
        rule.runOnUiThread { ui.tab = Tab.TODAY; ui.open(Side.SETTINGS) }
        shot("settings")
    }

    /** A swipe on the page's title, clear of the calendar. */
    private fun androidx.compose.ui.test.TouchInjectionScope.above(from: Float, to: Float) =
        swipe(Offset(from, 70.dp.toPx()), Offset(to, 70.dp.toPx()), 200)

    private fun swipe(act: androidx.compose.ui.test.TouchInjectionScope.() -> Unit): Tab {
        rule.onRoot().performTouchInput(act)
        rule.waitForIdle()
        return ui.tab
    }

    @Test fun swiping() {
        home(sample())
        rule.waitForIdle()
        assertEquals(Tab.TODAY, swipe { swipeRight() })
        assertEquals(Tab.TODAY, swipe { swipeUp() })
        // A short, slow drag goes back. A quick flick or a long drag moves on, by one tab.
        assertEquals(Tab.TODAY, swipe { swipeLeft(centerX, centerX - width * 0.2f, 1500) })
        assertEquals(Tab.REMINDERS, swipe { swipeLeft(centerX, centerX - width * 0.2f, 60) })
        assertEquals(Tab.HISTORY, swipe { swipeLeft() })
        assertEquals(Tab.HISTORY, swipe { above(right - 20, left + 20) })
        shot("swiped")
        // The row of filters keeps its own swipes.
        rule.onNodeWithText("Everything").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(Tab.HISTORY, ui.tab)
        rule.onRoot().performTouchInput {
            down(Offset(centerX, 70.dp.toPx()))
            repeat(10) { moveBy(Offset(width * 0.045f, 0f)) }
        }
        shot("swipe-half")
        rule.onRoot().performTouchInput { repeat(5) { moveBy(Offset(width * 0.045f, 0f)) }; advanceEventTime(500); up() }
        rule.waitForIdle()
        assertEquals(Tab.REMINDERS, ui.tab)
        // The dock still works, and a swipe does nothing on a page beside the tabs.
        rule.onNodeWithText("Today").performClick()
        rule.waitForIdle()
        assertEquals(Tab.TODAY, ui.tab)
        rule.runOnUiThread { ui.open(Side.SETTINGS) }
        assertEquals(Tab.TODAY, swipe { swipeLeft() })
        assertEquals(Side.SETTINGS, ui.side)
    }

    @Test fun months() {
        home(sample())
        rule.runOnUiThread { ui.tab = Tab.HISTORY }
        rule.waitForIdle()
        val card = { rule.onNodeWithContentDescription("December 2026") }
        // The newest month gives way a little and comes back. The tab never changes.
        card().performTouchInput { swipeLeft() }
        rule.waitForIdle()
        card().assertIsDisplayed()
        card().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(width * 0.09f, 0f)) }
        }
        shot("month-half")
        rule.onRoot().performTouchInput { advanceEventTime(500); up() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("November 2026").assertIsDisplayed()
        rule.onNodeWithText("Monday, November 30").performScrollTo()
        assertEquals(Tab.HISTORY, ui.tab)
        rule.onNodeWithContentDescription("November 2026").performScrollTo().performTouchInput { swipeRight() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("November 2026").assertIsDisplayed()
        shot("month-november")
        rule.onNodeWithContentDescription("Next month").performClick()
        rule.waitForIdle()
        card().assertIsDisplayed()
        // A day of the month on show can be picked.
        rule.onNodeWithContentDescription("Monday, December 14", substring = true).performClick()
        rule.onNodeWithText("Monday, December 14").assertExists()
    }

    @Test fun snoozeEarly() {
        val b = sample()
        home(b)
        // The evening's eye drops, at 22:00. It is 13:52.
        val d = b.doses.last { it.minute == 1320 }
        rule.onNodeWithText("22:00 · 1 drop").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Snooze to 22:10").assertIsDisplayed()
        rule.onNodeWithText("Instead of 22:00").assertIsDisplayed()
        shot("snooze")
        rule.onNodeWithText("2 h").performClick()
        rule.onNodeWithContentDescription("Snooze for longer").performClick()
        rule.onNodeWithText("After midnight, but it still counts for Thursday").assertIsDisplayed()
        assertEquals(150, ui.snoozing!!.minutes)
        shot("snooze-late")
        rule.runOnUiThread { ui.snoozing = null }
        rule.waitForIdle()
        assertEquals(1320, d.minute)
    }

    @Test fun afterMidnight() {
        var b = sample()
        b = Engine(now, zone).snooze(b, listOf(b.doses.last { it.minute == 1320 }.id), 150)
        home(b)
        rule.onNodeWithText("00:30 · counts for Thursday").assertExists()
        rule.onNodeWithText("00:30 · counts for Thursday").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Tonight at 00:30, first 22:00").assertIsDisplayed()
        rule.onNodeWithText("Back to 22:00").assertIsDisplayed()
    }

    @Test fun nextDay() {
        var b = sample()
        b = Engine(now, zone).snooze(b, listOf(b.doses.last { it.minute == 1320 }.id), 150)
        val later = LocalDateTime.parse("2027-01-01T00:08").toInstant(zone)
        b = Engine(later, zone).fill(b)
        rule.setContent { Themed { Home(ui, View(b, Settings(), later, zone, LocalDate(2027, 1, 1)), Phone(null)) } }
        rule.onNodeWithText("From yesterday").assertIsDisplayed()
        rule.onNodeWithText("Counts for Thursday").assertIsDisplayed()
        rule.onNodeWithContentDescription("0 of 5 done today").assertExists()
        shot("next-day")
    }

    @Test fun light() {
        store.set { it.copy(light = true) }
        home(sample(), Settings(light = true), Phone(Problem("battery", "Reminders may be late", "Battery limits can delay this app", "Turn off battery limits", null)))
        shot("light-today")
        rule.runOnUiThread { ui.startSnooze(View(sample(), Settings(), now, zone, LocalDate(2026, 12, 31)).book.doses.last { it.minute == 1320 }, sample().reminders[3]) }
        shot("light-snooze")
        rule.runOnUiThread { ui.snoozing = null; ui.tab = Tab.REMINDERS }
        shot("light-reminders")
        rule.runOnUiThread { ui.tab = Tab.HISTORY; ui.say("Snoozed to 14:30") {} }
        shot("light-history")
        rule.runOnUiThread { ui.tab = Tab.TODAY; ui.open(Side.SETTINGS) }
        shot("light-settings")
        rule.onNodeWithText("Navigation labels").performScrollTo()
        shot("light-settings-2")
        rule.onNodeWithText("Pure black background").assertDoesNotExist()
        rule.runOnUiThread { ui.edit(Reminder(id = 9, name = "Eye drops", category = Category.MED, alert = Alert.FULL_SCREEN)) }
        shot("light-form")
    }

    @Test fun orange() {
        store.set { it.copy(accent = 0xFFFF7A00) }
        home(sample(), Settings(accent = 0xFFFF7A00))
        shot("orange-today")
        store.set { it.copy(light = true) }
        shot("orange-light-today")
        rule.runOnUiThread { ui.tab = Tab.HISTORY }
        shot("orange-light-history")
        rule.runOnUiThread { ui.open(Side.SETTINGS) }
        rule.onNodeWithContentDescription("Orange").performScrollTo().assertIsDisplayed()
        shot("orange-light-settings")
    }

    @Test fun lightAlarm() {
        store.set { it.copy(light = true, accent = 0xFF4FA8FF) }
        alarm("light-alarm", three)
    }

    @Test fun updates() {
        val asked = mutableListOf<String>()
        store.updates.web = { asked += it; RELEASE.byteInputStream() }
        rule.setContent {
            val s by store.settings.collectAsState()
            Themed { Home(ui, View(sample(), s, now, zone, LocalDate(2026, 12, 31)), Phone(null)) }
        }
        rule.runOnUiThread { ui.open(Side.SETTINGS) }
        rule.onNodeWithContentDescription("Check for updates").performClick()
        rule.onNodeWithText("Let Remy go online?").assertIsDisplayed()
        shot("update-ask")
        rule.onNodeWithText("Not now").performClick()
        rule.waitForIdle()
        assertEquals(emptyList<String>(), asked)
        rule.onNodeWithContentDescription("Check for updates").performClick()
        rule.onNodeWithText("Allow and check").performClick()
        rule.waitUntil { store.updates.state.value is Update.Found }
        assertEquals(1, asked.size)
        rule.onNodeWithText("Remy 9.0.0 is out").assertIsDisplayed()
        rule.onNodeWithText("New: a test.").assertIsDisplayed()
        shot("update-found")
        rule.onNodeWithText("Download update").performClick()
        rule.onNodeWithText("Let Remy install updates?").assertIsDisplayed()
        shot("update-install")
        rule.runOnUiThread { ui.ask = null; ui.close() }
        rule.onNodeWithContentDescription("Settings, update available").assertIsDisplayed()
        rule.runOnUiThread { ui.open(Side.SETTINGS) }
        rule.onNodeWithText("Go online for updates").performScrollTo().performClick()
        assertEquals(Update.Idle, store.updates.state.value)
        assertEquals(false, store.settings.value.online)
    }

    @Test fun sound() {
        home(sample())
        rule.runOnUiThread { ui.open(Side.SETTINGS) }
        rule.onNodeWithText("The phone’s own alarm sound").performScrollTo().performClick()
        val picker = shadowOf(rule.activity).nextStartedActivityForResult.intent
        assertEquals(RingtoneManager.ACTION_RINGTONE_PICKER, picker.action)
        val sound = Uri.parse("content://media/internal/audio/media/42?title=Morning")
        shadowOf(rule.activity.contentResolver).registerInputStream(sound, "la la la".byteInputStream())
        rule.runOnUiThread { shadowOf(rule.activity).receiveResult(picker, Activity.RESULT_OK, Intent().putExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, sound)) }
        rule.waitUntil { store.tones.picked.value != null }
        rule.onNodeWithText(store.tones.picked.value!!.name).assertIsDisplayed()
        shot("sound")
    }

    @Test fun setup() {
        var phone by mutableStateOf(Phone(null, over = false, notes = false, battery = false))
        rule.setContent { Themed { Home(ui, View(Book(), Settings(), now, zone, LocalDate(2026, 12, 31)), phone) } }
        rule.onNodeWithContentDescription("Allow: Open over other apps").assertIsDisplayed()
        phone = Phone(null, over = false, battery = false)
        rule.onNodeWithText("Not now").assertIsDisplayed()
        shot("setup")
        phone = Phone(null)
        rule.onNodeWithText("Start").performClick()
        rule.onNodeWithText("Start").assertDoesNotExist()
        rule.onNodeWithContentDescription("New reminder").assertIsDisplayed()
    }

    @Test fun setupAgain() {
        var phone by mutableStateOf(Phone(null))
        rule.setContent { Themed { Home(ui, View(Book(), Settings(), now, zone, LocalDate(2026, 12, 31)), phone) } }
        fun shown(p: Phone): Boolean {
            phone = p
            rule.waitForIdle()
            return ui.setup
        }
        val off = { Phone(null, over = false) }
        assertEquals(false, shown(Phone(null)))
        // Turned off later, even without the app restarting.
        assertEquals(true, shown(off()))
        rule.onNodeWithText("Not now").performClick()
        assertEquals(false, shown(off()))
        // Something else goes missing.
        assertEquals(true, shown(Phone(null, over = false, battery = false)))
        rule.onNodeWithText("Not now").performClick()
        // Allowed, then turned off again.
        assertEquals(false, shown(Phone(null)))
        assertEquals(true, shown(off()))
        rule.onNodeWithText("Not now").performClick()
        // The next version asks once more.
        store.version++
        assertEquals(true, shown(off()))
        shown(Phone(null))
        rule.onNodeWithText("Start").performClick()
        // Turned off on purpose, from the app's own settings.
        rule.runOnUiThread { ui.open(Side.SETTINGS) }
        assertEquals(false, shown(off()))
        rule.runOnUiThread { ui.close() }
        assertEquals(false, shown(off()))
    }

    @Test fun empty() {
        home(Book())
        shot("empty")
    }

    @Test fun form() {
        val b = sample()
        home(b)
        rule.onNodeWithContentDescription("New reminder").performClick()
        rule.onNodeWithContentDescription("Name").performTextInput("Vitamin C")
        rule.onNodeWithText("Dose").assertDoesNotExist()
        shot("form-new")
        rule.onNodeWithText("Medication").performScrollTo().performClick()
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Interval").performClick()
        rule.onNodeWithText("08:00, 16:00, 00:00").assertIsDisplayed()
        rule.onNodeWithText("Some days").performClick()
        shot("form")
        rule.onNodeWithText("Add time").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Hour up").performClick()
        shot("time")
        rule.onNodeWithText("Set time").performClick()
        rule.onNodeWithText("Full-screen alarm").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf(480, 1260), ui.draft.times)
        rule.onNodeWithText("Add time").performScrollTo()
        shot("form-times")
        assertEquals(1.5, ui.draft.amount, 0.0)
        shot("form-alarm")
        rule.onNodeWithText("Preview the alarm").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("3 reminders").assertIsDisplayed()
        shot("preview")
        rule.onNodeWithText("Skip all 3").performClick()
        rule.onNodeWithText("Save reminder").performClick()
        rule.waitUntil { store.book.value?.reminders?.any { it.name == "Vitamin C" } == true }
    }

    @Test fun once() {
        home(sample())
        rule.onNodeWithContentDescription("New reminder").performClick()
        rule.onNodeWithContentDescription("Name").performTextInput("Call the bank")
        rule.onNodeWithText("Once").performClick()
        rule.waitForIdle()
        // 08:00 has passed today, so it starts on tomorrow.
        assertEquals(LocalDate(2027, 1, 1), ui.draft.date)
        rule.onNodeWithText("Add time").assertDoesNotExist()
        shot("once")
        store.set { it.copy(light = true) }
        shot("once-light")
        store.set { it.copy(light = false) }
        rule.onNodeWithContentDescription("Change the date").performClick()
        shot("once-date")
        rule.onNodeWithText("In a week").performClick()
        rule.onNodeWithText("Set to Thu, Jan 7, 2027").performClick()
        rule.waitForIdle()
        assertEquals(LocalDate(2027, 1, 7), ui.draft.date)
        // Too late to save with a time that is over, by the phone's own clock.
        rule.runOnUiThread { ui.draft = ui.draft.copy(date = LocalDate(2020, 1, 1)) }
        rule.onNodeWithText("Save reminder").performClick()
        rule.onNodeWithText("That time has already passed. Pick a later one").assertIsDisplayed()
        rule.runOnUiThread { ui.draft = ui.draft.copy(date = LocalDate(2099, 1, 7)) }
        rule.onNodeWithText("Save reminder").performClick()
        rule.waitUntil { store.book.value?.reminders?.any { it.name == "Call the bank" && it.date == LocalDate(2099, 1, 7) } == true }
    }

    @Test fun onceWaits() {
        val call = Reminder(name = "Call the bank", category = Category.OTHER, ownIcon = "phone", repeat = Repeat.ONCE, date = LocalDate(2026, 12, 30), times = listOf(600))
        val b = Engine(now, zone).fill(Engine(LocalDateTime.parse("2026-12-29T12:00").toInstant(zone), zone).save(Book(), call))
        home(b)
        rule.onNodeWithText("From yesterday").assertIsDisplayed()
        shot("once-waits")
        rule.runOnUiThread { ui.tab = Tab.REMINDERS }
        rule.onNodeWithText("Once on Wed, Dec 30 at 10:00").assertIsDisplayed()
        assertEquals(0, View(Engine(now, zone).done(b, listOf(1)), Settings(), now, zone, LocalDate(2026, 12, 31)).reminders.size)
        // Turned back on after its time, it asks for a new one.
        rule.runOnUiThread { ui.turn(b.reminders.single().copy(on = false)) }
        rule.onNodeWithText("Its time has passed. Pick a new one").assertIsDisplayed()
    }

    @Test fun formOver() {
        store.declined = setOf("over")
        home(sample(), phone = Phone(null, over = false))
        rule.runOnUiThread { ui.edit(Reminder(id = 9, name = "Eye drops", category = Category.MED, alert = Alert.FULL_SCREEN)) }
        rule.onNodeWithText("Preview the alarm").performScrollTo()
        rule.runOnUiThread { ui.say("Switch blocked? Open Remy’s app info, tap ⋮, then Allow restricted settings") }
        shot("form-over")
    }

    @Test fun other() {
        home(sample())
        rule.runOnUiThread { ui.edit(Reminder(id = 9, name = "Call the bank", category = Category.OTHER, ownIcon = "phone")) }
        shot("other")
    }

    private fun alarm(name: String, lines: List<AlarmLine>, act: () -> Unit = {}) {
        rule.mainClock.autoAdvance = false
        rule.setContent { Themed { AlarmScreen(lines, 10, {}, {}, {}, { _, _ -> }) } }
        rule.mainClock.advanceTimeBy(300)
        act()
        rule.mainClock.advanceTimeBy(800)
        rule.runOnUiThread { }
        val v = rule.activity.window.decorView
        rule.runOnUiThread {
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private val three = listOf(AlarmLine(1, "Losartan 50 mg", "1 tablet", true, 480), AlarmLine(2, "Vitamin D", "1 capsule", true, 480), AlarmLine(3, "Omega 3", "1 capsule", true, 480))

    @Test fun alarmOne() = alarm("alarm", listOf(AlarmLine(1, "Eye drops", "1 drop in each eye", true, 840)))

    @Test fun alarmChoose() = alarm("alarm-choose", three) {
        rule.onNodeWithText("Choose which", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("Vitamin D").performClick()
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("Take 2 of 3").assertIsDisplayed()
    }

    @org.robolectric.annotation.Config(qualifiers = "w360dp-h500dp-xhdpi")
    @Test fun alarmShort() = alarm("alarm-short", three) {
        listOf("Take all 3", "Skip all 3").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
    }
}
