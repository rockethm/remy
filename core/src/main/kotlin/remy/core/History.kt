package remy.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

enum class Level { NOTHING, NONE, SOME, ALL }

/** Read-only view of what happened, for everything or for a single reminder. */
class History(private val book: Book, private val today: LocalDate, private val now: Instant, private val zone: TimeZone) {
    private val shown = book.reminders.filter { it.active }.mapTo(HashSet()) { it.id }

    // Today leaves out what is still open on a reminder that has been turned off.
    private val byDay = book.doses
        .filter { it.date < today || it.status != Status.OPEN || it.reminderId in shown }
        .groupBy { it.date }

    val first: LocalDate = byDay.keys.minOrNull() ?: today

    fun on(date: LocalDate, reminder: Long? = null): List<Dose> =
        byDay[date].orEmpty().filter { reminder == null || it.reminderId == reminder }.sortedBy { it.dueAt(zone) }

    /** Snoozed past midnight. It still counts for the day it was planned for. */
    fun isOver(d: Dose) = d.snoozedTo?.let { it.toLocalDateTime(zone).date > d.date } == true

    /** What comes only once stays on Today until it is answered, and for the rest of that day. */
    private fun waits(d: Dose) = book.reminder(d.reminderId)?.let { it.once && it.date == d.date } == true &&
        (d.status == Status.OPEN || d.answeredAt?.toLocalDateTime(zone)?.date == today)

    /** Doses of earlier days that were snoozed into [today], or are still waiting. Today lists them, but doesn't count them. */
    val carried: List<Dose> = book.doses.filter {
        it.date < today && (it.snoozedTo?.toLocalDateTime(zone)?.date == today || waits(it)) && (it.status != Status.OPEN || it.reminderId in shown)
    }.sortedBy { it.dueAt(zone) }

    fun isLate(d: Dose) = d.status == Status.OPEN && d.dueAt(zone) < now

    /** Skipped doses don't count, for or against. */
    fun level(date: LocalDate, reminder: Long? = null): Level {
        val l = on(date, reminder).filter { it.status != Status.SKIPPED }
        val done = l.count { it.status == Status.DONE }
        return when {
            l.isEmpty() -> Level.NOTHING
            done == l.size -> Level.ALL
            done > 0 -> Level.SOME
            else -> Level.NONE
        }
    }

    /**
     * Days in a row with everything done. Days with nothing planned don't break it, and
     * neither does an unfinished today
     * or a day that can still be saved, because its last dose was snoozed past midnight.
     */
    fun streak(reminder: Long? = null): Int {
        var n = if (level(today, reminder) == Level.ALL) 1 else 0
        var day = today - DatePeriod(days = 1)
        while (day >= first) {
            when (level(day, reminder)) {
                Level.ALL -> n++
                Level.NOTHING -> {}
                else -> if (on(day, reminder).any(::isLate)) return n
            }
            day -= DatePeriod(days = 1)
        }
        return n
    }

    /** Percent done of what was due in the month, or null when nothing was. */
    fun percent(year: Int, month: Int, reminder: Long? = null): Int? {
        val l = byDay.filterKeys { it.year == year && it.month.ordinal + 1 == month }.keys.flatMap { on(it, reminder) }
        val done = l.count { it.status == Status.DONE }
        val all = done + l.count(::isLate)
        return if (all == 0) null else Math.round(done * 100f / all)
    }
}
