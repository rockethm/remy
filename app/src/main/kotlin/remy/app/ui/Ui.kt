package remy.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import remy.app.Store
import remy.app.dueMinute
import remy.core.Book
import remy.core.Dose
import remy.core.Engine
import remy.core.History
import remy.core.Reminder
import remy.core.Settings
import remy.core.Status
import remy.core.clock
import kotlin.time.Clock
import kotlin.time.Instant

enum class Tab(val label: String, val icon: String) { TODAY("Today", "today"), REMINDERS("Reminders", "bell"), HISTORY("History", "bars") }

/** Pages that open as a new column, right beside the tab they came from. */
enum class Side { SETTINGS, FORM }

class Message(val text: String, val undo: (() -> Unit)? = null)

/** The time being picked: its place in the list of times, and its value. */
data class Picking(val place: Int, val minute: Int)

/** A dose about to be snoozed, and for how long. */
data class Snoozing(val dose: Dose, val reminder: Reminder, val minutes: Int)

/** Everything a page needs to draw, at one moment. */
class View(val book: Book, val settings: Settings, val now: Instant, val zone: TimeZone, val today: LocalDate) {
    val history = History(book, today, now, zone)
    /** Leaves out what came once and has been answered. */
    val reminders = book.reminders.filter { !it.deleted && !book.isOver(it) }
}

/** What the person is looking at, and what their taps do. */
class Ui(private val store: Store) {
    var tab by mutableStateOf(Tab.TODAY)
    var side by mutableStateOf<Side?>(null)
    /** The column that was open last. It stays drawn until the view has moved away from it. */
    var lastSide by mutableStateOf<Side?>(null)
    var draft by mutableStateOf(Reminder())
    var picking by mutableStateOf<Picking?>(null)
    /** The day being picked for a reminder that comes once. */
    var dating by mutableStateOf<LocalDate?>(null)
    var snoozing by mutableStateOf<Snoozing?>(null)
    var ask by mutableStateOf<Ask?>(null)
    val updates get() = store.updates
    val tones get() = store.tones
    var preview by mutableStateOf<List<AlarmLine>?>(null)
    var message by mutableStateOf<Message?>(null)
    /** Goes up each time the app comes back to the front, to look at the phone's settings again. */
    var visits by mutableIntStateOf(0)

    /** The setup page is showing. It stays until it is answered, also when the last permission is given. */
    var setup by mutableStateOf(false)
        private set

    /** Runs each time the phone's settings were looked at. Anything missing brings up the setup page, unless it was declined. */
    fun check(phone: Phone) {
        // Forgets what was allowed since, so that it is asked for again if it is ever turned off.
        val declined = store.declined.let { old -> (old intersect phone.missing).also { if (it != old) store.declined = it } }
        val news = phone.missing - declined
        if (news.isEmpty() || setup) return
        // Something turned off from the settings page was meant to be off.
        if (side == Side.SETTINGS) store.declined = phone.missing
        else if (side == null && preview == null) setup = true
    }

    fun endSetup(phone: Phone) {
        store.declined = phone.missing
        setup = false
        message = null
    }

    fun open(s: Side) {
        side = s
        lastSide = s
        message = null
    }

    fun close() {
        side = null
        picking = null
        dating = null
        ask = null
    }

    fun say(text: String, undo: (() -> Unit)? = null) { message = Message(text, undo) }

    fun setting(f: (Settings) -> Settings) = store.set(f)

    /** Changes one dose, and offers to put it back the way it was. */
    private fun act(d: Dose, text: String, f: Engine.(Book) -> Book) {
        store.edit(f)
        say(text) { store.edit { b -> b.copy(doses = b.doses.map { if (it.id == d.id) d else it }) } }
    }

    fun toggle(d: Dose, r: Reminder, tell: Boolean = true) {
        val open = d.status != Status.DONE
        val f: Engine.(Book) -> Book = { if (open) done(it, listOf(d.id)) else reopen(it, listOf(d.id)) }
        if (tell) act(d, if (open) "${r.name} done" else "${r.name} not done", f) else store.edit(f)
    }

    fun startSnooze(d: Dose, r: Reminder) {
        message = null
        snoozing = Snoozing(d, r, LATER.firstOrNull { it >= r.snooze } ?: LATER.last())
    }

    fun snooze(d: Dose, minutes: Int) {
        snoozing = null
        val zone = TimeZoneContext.System.currentTimeZone()
        val after = Engine(Clock.System.now(), zone).snooze(Book(doses = listOf(d)), listOf(d.id), minutes).doses.single()
        val over = after.dueAt(zone).toLocalDateTime(zone).date > d.date
        act(d, "Snoozed to ${clock(after.dueMinute(zone))}" + if (over) ", counts for ${d.date.dayName()}" else "") { snooze(it, listOf(d.id), minutes) }
    }

    fun unsnooze(d: Dose) {
        snoozing = null
        act(d, "Back to ${clock(d.minute)}") { unsnooze(it, listOf(d.id)) }
    }

    /** Looks for an update, and asks before the first time it goes online. */
    fun check(online: Boolean) {
        message = null
        if (online) updates.check() else ask = Ask.ONLINE_AND_CHECK
    }

    fun allowOnline(ask: Ask) {
        setting { it.copy(online = true, weekly = it.weekly || ask == Ask.ONLINE_WEEKLY) }
        if (ask != Ask.ONLINE) updates.check()
    }

    fun goOffline() {
        setting { it.copy(online = false, weekly = false) }
        updates.stop()
        say("Remy stays offline")
    }

    /** Android has to allow installs from this app once, which makes no sense to ask before there is something to install. */
    fun download(mayInstall: Boolean) {
        message = null
        if (mayInstall) updates.download() else ask = Ask.INSTALL
    }

    fun turn(r: Reminder) {
        // Nothing would come of it, so it needs a new date first.
        if (!r.on && r.isPast(Clock.System.now(), TimeZoneContext.System.currentTimeZone())) {
            edit(r.copy(on = true))
            say("Its time has passed. Pick a new one")
        } else store.edit { turn(it, r.id, !r.on) }
    }

    fun new(s: Settings) {
        draft = Reminder(alert = s.defaultAlert, snooze = s.snooze)
        open(Side.FORM)
    }

    fun edit(r: Reminder) {
        draft = r
        open(Side.FORM)
    }

    fun save(): Boolean {
        val r = draft.copy(name = draft.name.trim())
        if (r.name.isEmpty()) {
            say("Give the reminder a name first")
            return false
        }
        // Renaming one that has already come is fine, as long as its time stays.
        val old = store.book.value?.reminder(r.id)
        val kept = old != null && old.once && old.on == r.on && old.date == r.date && old.allTimes == r.allTimes
        if (!kept && r.isPast(Clock.System.now(), TimeZoneContext.System.currentTimeZone())) {
            say("That time has already passed. Pick a later one")
            return false
        }
        store.edit { save(it, r) }
        close()
        say("${r.name} saved")
        return true
    }

    fun delete() {
        val r = draft
        val before = store.book.value ?: return
        store.edit { delete(it, r.id) }
        close()
        say("${r.name} deleted") {
            store.edit { b ->
                b.copy(
                    reminders = b.reminders.map { x -> before.reminder(r.id).takeIf { x.id == r.id } ?: x },
                    doses = b.doses.filter { it.reminderId != r.id } + before.doses.filter { it.reminderId == r.id }.let { old ->
                        val taken = b.doses.filter { it.reminderId != r.id }.mapTo(HashSet()) { it.id }
                        old.filter { it.id !in taken }
                    },
                )
            }
        }
    }
}
