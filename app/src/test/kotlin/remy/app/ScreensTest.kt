package remy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.geometry.Offset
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
import remy.app.ui.AlarmLine
import remy.app.ui.AlarmScreen
import remy.app.ui.Home
import remy.app.ui.Phone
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
            Reminder(name = "Losartan 50 mg", alert = Alert.FULL_SCREEN),
            Reminder(name = "Vitamin D", unit = DoseUnit.CAPSULE),
            Reminder(name = "Water the plants", category = Category.PLANTS, repeat = Repeat.DAYS, days = setOf(0, 3), times = listOf(630)),
            Reminder(name = "Eye drops", unit = DoseUnit.DROP, times = listOf(840, 1320), alert = Alert.FULL_SCREEN),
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
        assertEquals(Tab.HISTORY, swipe { swipeLeft() })
        shot("swiped")
        // The row of filters keeps its own swipes.
        rule.onNodeWithText("Everything").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(Tab.HISTORY, ui.tab)
        rule.onRoot().performTouchInput {
            down(center)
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

    @Test fun formOver() {
        store.declined = setOf("over")
        home(sample(), phone = Phone(null, over = false))
        rule.runOnUiThread { ui.edit(Reminder(id = 9, name = "Eye drops", alert = Alert.FULL_SCREEN)) }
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
