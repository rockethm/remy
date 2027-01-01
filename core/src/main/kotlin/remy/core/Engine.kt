package remy.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** An alert found later than this (the phone was off) comes as a notification, never as a ringing alarm. */
private val RING_LATE = 30.minutes

/** An alert found later than this stays silent. The dose still shows as late or missed. */
private val NOTIFY_LATE = 12.hours

/** "Keep reminding me" gives up after this long. */
private val NAG_FOR = 24.hours

/** What has to happen now. Doses in [ring] share one full-screen alarm; each in [notify] gets its own notification. */
data class Fired(val book: Book, val ring: List<Dose>, val notify: List<Dose>)

/**
 * All the rules of the app, as functions from one [Book] to the next.
 *
 * Doses are written out day by day and never rebuilt, so changing a reminder can't rewrite the past.
 */
class Engine(private val now: Instant, private val zone: TimeZone) {
    val today: LocalDate = now.toLocalDateTime(zone).date

    private fun at(date: LocalDate, minute: Int) = date.atTime(LocalTime(minute / 60, minute % 60)).toInstant(zone)

    private fun Book.plus(slots: List<Pair<Reminder, Pair<LocalDate, Int>>>): Book {
        val taken = doses.mapTo(HashSet()) { Triple(it.reminderId, it.date, it.minute) }
        var id = doses.maxOfOrNull { it.id } ?: 0
        val new = slots.filter { (r, s) -> taken.add(Triple(r.id, s.first, s.second)) }
            .map { (r, s) -> Dose(++id, r.id, s.first, s.second) }
        return if (new.isEmpty()) this else copy(doses = doses + new)
    }

    /** Writes out every day up to today. Run this before anything else. */
    fun fill(book: Book): Book {
        val last = book.filledTo
        if (last == today) return book
        // The clock was wrong and has been set back: drop what was planned for days that haven't come.
        if (last != null && last > today) {
            val kept = book.copy(doses = book.doses.filterNot { it.date > today && it.status == Status.OPEN }, filledTo = today)
            return kept.plus(slots(kept, today).filter { (_, s) -> at(s.first, s.second) > now })
        }
        var day = if (last == null) today else maxOf(last + DatePeriod(days = 1), today - DatePeriod(days = 60))
        val slots = ArrayList<Pair<Reminder, Pair<LocalDate, Int>>>()
        while (day <= today) {
            slots += slots(book, day)
            day += DatePeriod(days = 1)
        }
        return book.plus(slots).copy(filledTo = today)
    }

    private fun slots(book: Book, day: LocalDate) =
        book.reminders.filter { it.active && it.fallsOn(day) }.flatMap { r -> r.allTimes.map { r to (day to it) } }

    /** Collects every alert that is due, and marks it as sent. */
    fun fire(start: Book): Fired {
        val book = fill(start)
        val due = book.doses.filter { d -> book.reminder(d.reminderId)?.active == true && d.nextAlert(zone)?.let { it <= now } == true }
        if (due.isEmpty()) return Fired(book, emptyList(), emptyList())
        fun late(d: Dose) = now - d.nextAlert(zone)!!
        val loud = due.filter { late(it) <= NOTIFY_LATE }
        val fresh = loud.filter { late(it) <= RING_LATE }
        // One full-screen alarm takes along everything else that is due with it.
        val rings = fresh.any { book.reminder(it.reminderId)!!.alert == Alert.FULL_SCREEN }
        val ringing = if (rings) fresh.mapTo(HashSet()) { it.id } else emptySet<Long>()
        val dueIds = due.mapTo(HashSet()) { it.id }
        // The newest due dose of each reminder. Older ones stop nagging once it arrives.
        val newest = due.groupBy { it.reminderId }.mapValues { (_, l) -> l.maxOf { it.scheduledAt(zone) } }
        val doses = book.doses.map { d ->
            val r = book.reminder(d.reminderId)
            val older = newest[d.reminderId]?.let { d.scheduledAt(zone) < it } == true
            when {
                d.id in dueIds -> {
                    val next = now + (r?.snooze ?: 10).minutes
                    val nags = r != null && r.nag && r.alert == Alert.NOTIFICATION && !older && next < d.dueAt(zone) + NAG_FOR
                    d.copy(alerted = true, againAt = if (nags) next else null)
                }
                older && d.status == Status.OPEN && d.againAt != null && d.againAt != d.snoozedTo -> d.copy(againAt = null)
                else -> d
            }
        }
        val after = doses.associateBy { it.id }
        val sent = loud.map { after.getValue(it.id) }.sortedBy { it.dueAt(zone) }
        return Fired(book.copy(doses = doses), sent.filter { it.id in ringing }, sent.filter { it.id !in ringing })
    }

    /** When the app has to wake up next, or null when nothing is planned. */
    fun nextWake(book: Book): Instant? {
        val open = book.doses.filter { book.reminder(it.reminderId)?.active == true }.mapNotNull { it.nextAlert(zone) }
        val later = book.reminders.filter { it.active }.mapNotNull { r ->
            if (r.once) r.date?.takeIf { it > today }?.let { at(it, r.allTimes.first()) }
            else (1..8).map { today + DatePeriod(days = it) }.firstOrNull(r::fallsOn)?.let { at(it, r.allTimes.first()) }
        }
        return (open + later).minOrNull()
    }

    private fun Book.change(ids: Collection<Long>, f: (Dose) -> Dose) =
        copy(doses = doses.map { if (it.id in ids) f(it) else it })

    fun done(book: Book, ids: Collection<Long>) = book.change(ids) {
        it.copy(status = Status.DONE, answeredAt = now, againAt = null, alerted = true)
    }

    fun skip(book: Book, ids: Collection<Long>) = book.change(ids) {
        it.copy(status = Status.SKIPPED, answeredAt = now, againAt = null, alerted = true)
    }

    /** Takes back an answer. It only alerts again if its time is still to come. */
    fun reopen(book: Book, ids: Collection<Long>) = book.change(ids) {
        val ahead = it.dueAt(zone) > now
        it.copy(status = Status.OPEN, answeredAt = null, alerted = !ahead || it.snoozedTo != null, againAt = it.snoozedTo.takeIf { ahead })
    }

    /** Snoozing something that is still ahead moves it on from its own time. */
    fun snooze(book: Book, ids: Collection<Long>, minutes: Int) = book.change(ids) {
        if (it.status != Status.OPEN) return@change it
        val until = maxOf(now, it.dueAt(zone)) + minutes.minutes
        it.copy(snoozedTo = until, againAt = until, alerted = true)
    }

    /** Puts a dose that was snoozed early back to its own time, if that is still to come. */
    fun unsnooze(book: Book, ids: Collection<Long>) = book.change(ids) {
        if (it.status != Status.OPEN || it.scheduledAt(zone) <= now) return@change it
        it.copy(snoozedTo = null, againAt = null, alerted = false)
    }

    /** Left open on purpose: it stays on Today, but doesn't alert again. */
    fun leave(book: Book, ids: Collection<Long>) = book.change(ids) { it.copy(againAt = null, alerted = true) }

    /** Its own time is still to come, also when it has been snoozed early. */
    private fun Dose.ahead() = status == Status.OPEN && (!alerted || snoozedTo != null) && scheduledAt(zone) > now

    /**
     * Adds or replaces a reminder. What already happened today stays; the rest of today follows the new times. An early snooze stays if its time does.
     * One that comes once and is moved takes its open dose along, so it isn't late any more.
     */
    fun save(start: Book, draft: Reminder): Book {
        val book = fill(start)
        val r = if (draft.id == 0L) draft.copy(id = (book.reminders.maxOfOrNull { it.id } ?: 0) + 1) else draft
        val old = book.reminder(r.id)
        fun stays(d: Dose) = r.active && r.fallsOn(d.date) && d.minute in r.allTimes
        val next = book.copy(
            reminders = if (old != null) book.reminders.map { if (it.id == r.id) r else it } else book.reminders + r,
            doses = book.doses.filterNot {
                val moved = old?.once == true && r.active && it.status == Status.OPEN && it.date == old.date && !stays(it)
                it.reminderId == r.id && (moved || it.ahead() && !(it.snoozedTo != null && stays(it)))
            },
        )
        if (!r.active || !r.fallsOn(today)) return next
        return next.plus(r.allTimes.filter { at(today, it) > now }.map { r to (today to it) })
    }

    fun turn(start: Book, id: Long, on: Boolean): Book {
        val r = start.reminder(id) ?: return start
        return save(quiet(fill(start), id, on), r.copy(on = on))
    }

    /** Past days stay in History. */
    fun delete(start: Book, id: Long): Book {
        val r = start.reminder(id) ?: return start
        return save(quiet(fill(start), id, false), r.copy(on = false, deleted = true))
    }

    private fun quiet(book: Book, id: Long, on: Boolean) = if (on) book else
        leave(book, book.doses.filter { it.reminderId == id && it.status == Status.OPEN && !it.ahead() }.map { it.id })
}
