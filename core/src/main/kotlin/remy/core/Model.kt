package remy.core

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** In the order the form shows them. They are saved by name. */
enum class Category(val label: String) {
    OTHER("General"), MED("Medication"), WATER("Water"), MOVE("Exercise"), FOOD("Meal"), SLEEP("Sleep"),
    VISIT("Appointment"), PLANTS("Plants"), PET("Pet")
}

enum class DoseUnit { TABLET, CAPSULE, DROP, ML }

enum class Repeat { DAILY, DAYS, HOURS, ONCE }

enum class Alert { NOTIFICATION, FULL_SCREEN }

enum class Status { OPEN, DONE, SKIPPED }

/** Times are minutes after midnight on the wall clock. Days run from Monday (0) to Sunday (6). */
@Serializable
data class Reminder(
    val id: Long = 0,
    val name: String = "",
    val category: Category = Category.OTHER,
    /** The icon picked for [Category.OTHER]. */
    val ownIcon: String = "bell",
    val amount: Double = 1.0,
    val unit: DoseUnit = DoseUnit.TABLET,
    val repeat: Repeat = Repeat.DAILY,
    val days: Set<Int> = setOf(0, 2, 4),
    val everyHours: Int = 8,
    val times: List<Int> = listOf(480),
    /** The day of a reminder that comes [Repeat.ONCE]. */
    val date: LocalDate? = null,
    val alert: Alert = Alert.NOTIFICATION,
    val snooze: Int = 10,
    val nag: Boolean = true,
    val on: Boolean = true,
    /** A deleted reminder stays, hidden, so that History can still name its past days. */
    val deleted: Boolean = false,
) {
    val active get() = on && !deleted
    val once get() = repeat == Repeat.ONCE
    /** Only the first of [times] is set by hand. */
    val single get() = once || repeat == Repeat.HOURS
    val isMed get() = category == Category.MED

    val allTimes: List<Int>
        get() = if (repeat == Repeat.HOURS) List(24 / everyHours) { (times.first() + it * everyHours * 60) % DAY }.sorted()
        else if (once) times.take(1)
        else times.distinct().sorted()

    fun fallsOn(date: LocalDate) = when (repeat) {
        Repeat.DAYS -> date.dayOfWeek.ordinal in days
        Repeat.ONCE -> date == this.date
        else -> true
    }

    /** It comes only once, and its time is over. */
    fun isPast(now: Instant, zone: TimeZone) =
        once && date?.let { it.atTime(LocalTime(times[0] / 60, times[0] % 60)).toInstant(zone) > now } != true

    val amountText: String
        get() {
            val n = if (amount % 1.0 == 0.0) amount.toInt().toString() else amount.toString()
            return "$n $unitText"
        }

    val unitText: String get() = if (unit == DoseUnit.ML) "ml" else unit.name.lowercase() + if (amount == 1.0) "" else "s"

    /** What stands next to the time: the dose of a medication, nothing for the rest. */
    val detail: String get() = if (isMed) amountText else ""
}

/** One time that a reminder was, or is, due. */
@Serializable
data class Dose(
    val id: Long = 0,
    val reminderId: Long,
    val date: LocalDate,
    val minute: Int,
    val status: Status = Status.OPEN,
    val answeredAt: Instant? = null,
    /** Where the last snooze moved it to. */
    val snoozedTo: Instant? = null,
    /** The first alert has gone out. */
    val alerted: Boolean = false,
    /** The next alert after the first one: a snooze, or "Keep reminding me". */
    val againAt: Instant? = null,
) {
    fun scheduledAt(zone: TimeZone): Instant = date.atTime(LocalTime(minute / 60, minute % 60)).toInstant(zone)
    fun dueAt(zone: TimeZone): Instant = snoozedTo ?: scheduledAt(zone)
    fun nextAlert(zone: TimeZone): Instant? = when {
        status != Status.OPEN -> null
        againAt != null -> againAt
        alerted -> null
        else -> scheduledAt(zone)
    }
}

/** Everything the person has entered, plus the last day that doses were written out for. */
@Serializable
data class Book(
    val reminders: List<Reminder> = emptyList(),
    val doses: List<Dose> = emptyList(),
    val filledTo: LocalDate? = null,
) {
    fun reminder(id: Long) = reminders.firstOrNull { it.id == id }

    /** It came once and has been answered. Taking the answer back brings it back. */
    fun isOver(r: Reminder) = r.once && doses.any { it.reminderId == r.id && it.date == r.date && it.minute in r.allTimes && it.status != Status.OPEN }
}

const val DAY = 24 * 60

fun clock(minute: Int): String = "${minute / 60 % 24}".padStart(2, '0') + ":" + "${minute % 60}".padStart(2, '0')

/** A length of time in minutes, as in "45 min" or "1 h 30". */
fun span(minutes: Int): String = if (minutes < 60) "$minutes min" else "${minutes / 60} h" + if (minutes % 60 > 0) " ${minutes % 60}" else ""

val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

/** "Today", "Tomorrow", or a date as in "Tue, Jan 5". The year is there when it isn't this one. */
fun LocalDate.near(today: LocalDate): String = when (this) {
    today -> "Today"
    today + DatePeriod(days = 1) -> "Tomorrow"
    else -> "${DAY_NAMES[dayOfWeek.ordinal].take(3)}, ${month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} $day" + if (year == today.year) "" else ", $year"
}

fun Reminder.describe(today: LocalDate): String {
    val l = allTimes.map(::clock)
    if (repeat == Repeat.HOURS) return "Every $everyHours hours from ${clock(times.first())}"
    if (once) return (date?.near(today) ?: "").let { if (',' in it) "Once on $it" else "Once, ${it.lowercase()}" } + " at ${l.first()}"
    val on = if (repeat == Repeat.DAILY) "Every day" else days.sorted().joinToString { DAY_NAMES[it].take(3) }
    return "$on at " + if (l.size > 1) l.dropLast(1).joinToString() + " and " + l.last() else l.first()
}
