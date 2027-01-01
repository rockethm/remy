package remy.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class EngineTest {
    private val zone = TimeZone.of("America/Sao_Paulo")
    private fun t(s: String) = LocalDateTime.parse(s).toInstant(zone)
    private fun at(s: String, z: TimeZone = zone) = Engine(LocalDateTime.parse(s).toInstant(z), z)
    private val pill = Reminder(name = "Losartan", category = Category.MED, times = listOf(480, 1200), alert = Alert.FULL_SCREEN)
    private val walk = Reminder(name = "Walk", category = Category.MOVE, times = listOf(480), nag = true, snooze = 10)

    // Thursday, December 31
    private fun start(vararg r: Reminder) = r.fold(Book()) { b, x -> at("2026-12-30T21:00").save(b, x) }

    @Test fun `a new reminder only gets the times still to come today`() {
        val b = at("2026-12-31T13:00").save(Book(), pill)
        assertEquals(listOf(1200), b.doses.map { it.minute })
        assertEquals(t("2026-12-31T20:00"), at("2026-12-31T13:00").nextWake(b))
    }

    @Test fun `the next wake reaches into the following days`() {
        val b = at("2026-12-31T21:00").save(Book(), pill.copy(repeat = Repeat.DAYS, days = setOf(2)))
        assertEquals(t("2027-01-06T08:00"), at("2026-12-31T21:00").nextWake(b))
        assertNull(at("2026-12-31T21:00").nextWake(Book()))
    }

    @Test fun `the same weekday next week is still found`() {
        val e = at("2026-12-31T21:00")
        assertEquals(t("2027-01-07T08:00"), e.nextWake(e.save(Book(), pill.copy(repeat = Repeat.DAYS, days = setOf(3)))))
    }

    @Test fun `everything due together rings together, and only once`() {
        val e = at("2026-12-31T08:00")
        val f = e.fire(start(pill, walk))
        assertEquals(2, f.ring.size)
        assertTrue(f.notify.isEmpty())
        val again = at("2026-12-31T08:01").fire(f.book)
        assertTrue(again.ring.isEmpty() && again.notify.isEmpty())
    }

    @Test fun `a notification comes back until it is answered`() {
        var b = at("2026-12-31T08:00").fire(start(walk)).also { assertEquals(1, it.notify.size) }.book
        assertEquals(t("2026-12-31T08:10"), at("2026-12-31T08:00").nextWake(b))
        val f = at("2026-12-31T08:10").fire(b)
        assertEquals(1, f.notify.size)
        b = at("2026-12-31T08:12").done(f.book, f.notify.map { it.id })
        assertEquals(t("2027-01-01T08:00"), at("2026-12-31T08:12").nextWake(b))
    }

    @Test fun `a new dose stops the older one from nagging, but not a snooze`() {
        val r = walk.copy(times = listOf(480, 485))
        val b = at("2026-12-31T08:00").fire(start(r)).book
        val f = at("2026-12-31T08:05").fire(b)
        assertEquals(listOf(485), f.notify.map { it.minute })
        assertNull(f.book.doses.first { it.minute == 480 }.againAt)
        val s = at("2026-12-31T08:01").snooze(b, listOf(b.doses.first { it.minute == 480 }.id), 30)
        val g = at("2026-12-31T08:05").fire(s).book
        assertEquals(t("2026-12-31T08:31"), g.doses.first { it.minute == 480 }.againAt)
    }

    @Test fun `snooze rings again at the chosen time, also past midnight`() {
        val r = pill.copy(times = listOf(1430))
        val f = at("2026-12-31T23:50").fire(start(r))
        val e = at("2026-12-31T23:51")
        val b = e.snooze(f.book, f.ring.map { it.id }, 15)
        assertEquals(t("2027-01-01T00:06"), e.nextWake(b))
        val g = at("2027-01-01T00:06").fire(b)
        assertEquals(LocalDate(2026, 12, 31), g.ring.single().date)
    }

    @Test fun `snoozed before it rings, past midnight, it still counts for its own day`() {
        val r = pill.copy(times = listOf(480, 1320))
        var b = at("2026-12-31T08:00").fire(at("2026-12-30T23:00").save(Book(), r)).book
        b = at("2026-12-31T08:01").done(b, b.doses.filter { it.minute == 480 }.map { it.id })
        val id = b.doses.first { it.minute == 1320 }.id
        b = at("2026-12-31T14:00").snooze(b, listOf(id), 150)
        assertEquals(t("2027-01-01T00:30"), at("2026-12-31T14:00").nextWake(b))
        // Nothing rings at the old time.
        assertTrue(at("2026-12-31T22:00").fire(b).let { it.ring.isEmpty() && it.notify.isEmpty() })

        val e = at("2027-01-01T00:10")
        b = e.fill(b)
        val new = LocalDate(2027, 1, 1)
        var h = History(b, new, t("2027-01-01T00:10"), zone)
        assertEquals(listOf(id), h.carried.map { it.id })
        assertTrue(h.isOver(h.carried.single()))
        assertEquals(listOf(480, 1320), h.on(new).map { it.minute })
        assertTrue(h.on(new).all { it.date == new })
        assertEquals(Level.SOME, h.level(LocalDate(2026, 12, 31)))

        val f = at("2027-01-01T00:30").fire(b)
        assertEquals(LocalDate(2026, 12, 31), f.ring.single().date)
        b = at("2027-01-01T00:31").done(f.book, listOf(id))
        h = History(b, new, t("2027-01-01T00:31"), zone)
        assertEquals(Level.ALL, h.level(LocalDate(2026, 12, 31)))
        assertEquals(Level.NONE, h.level(new))
        assertEquals(1, h.streak())
        // The day after, it is gone from Today.
        assertTrue(History(b, LocalDate(2027, 1, 2), t("2027-01-02T00:10"), zone).carried.isEmpty())
    }

    @Test fun `a streak waits for a dose snoozed past midnight`() {
        val r = pill.copy(times = listOf(1320))
        var b = at("2026-12-30T22:00").fire(at("2026-12-29T23:00").save(Book(), r)).book
        b = at("2026-12-30T22:01").done(b, b.doses.map { it.id })
        b = at("2026-12-31T14:00").let { e -> e.fill(b).let { e.snooze(it, listOf(it.doses.last().id), 180) } }
        fun streak(s: String) = at(s).let { e -> History(e.fill(b), e.today, t(s), zone).streak() }
        assertEquals(1, streak("2027-01-01T00:30"))
        assertEquals(0, streak("2027-01-01T01:30"))
    }

    @Test fun `an early snooze can be taken back, and follows edits`() {
        val e = at("2026-12-31T14:00")
        val b = e.fill(at("2026-12-30T23:00").save(Book(), pill.copy(times = listOf(1320))))
        val ids = b.doses.map { it.id }
        val s = e.snooze(b, ids, 30)
        assertEquals(t("2026-12-31T22:00"), e.nextWake(e.unsnooze(s, ids)))
        val r = s.reminders.single()
        // Another name keeps the snooze. Another time replaces the dose, so that it can't come twice.
        assertEquals(t("2026-12-31T22:30"), e.nextWake(e.save(s, r.copy(name = "New"))))
        assertEquals(listOf(1260), e.save(s, r.copy(times = listOf(1260))).doses.map { it.minute })
        assertTrue(e.turn(s, r.id, false).doses.isEmpty())
        // Once its own time has passed, there is nothing to go back to.
        val late = at("2026-12-31T22:10")
        assertEquals(s, late.unsnooze(s, ids))
    }

    @Test fun `an alert found late is a notification, and an old one is silent`() {
        val f = at("2026-12-31T09:00").fire(start(pill))
        assertTrue(f.ring.isEmpty())
        assertEquals(1, f.notify.size)
        val g = at("2027-01-03T21:00").fire(start(pill))
        assertEquals(listOf(LocalDate(2027, 1, 3)), g.notify.map { it.date }.distinct())
        assertEquals(8, g.book.doses.size)
        assertTrue(g.book.doses.all { it.alerted })
    }

    @Test fun `editing keeps the past and moves what is still to come`() {
        var b = at("2026-12-31T08:00").fire(start(pill)).book
        b = at("2026-12-31T08:01").done(b, b.doses.filter { it.minute == 480 }.map { it.id })
        val r = b.reminders.single()
        b = at("2026-12-31T12:00").save(b, r.copy(times = listOf(420, 1260)))
        assertEquals(listOf(480 to Status.DONE, 1260 to Status.OPEN), b.doses.map { it.minute to it.status })
    }

    @Test fun `turning off silences it, and turning on doesn't ring the past`() {
        var b = at("2026-12-31T08:00").fire(start(walk)).book
        b = at("2026-12-31T08:05").turn(b, 1, false)
        assertNull(at("2026-12-31T08:05").nextWake(b))
        b = at("2026-12-31T09:00").turn(b, 1, true)
        assertEquals(t("2027-01-01T08:00"), at("2026-12-31T09:00").nextWake(b))
        assertTrue(at("2026-12-31T09:00").fire(b).notify.isEmpty())
    }

    @Test fun `days while it is off are not planned`() {
        val b = at("2026-12-31T07:00").turn(start(pill), 1, false)
        assertTrue(at("2027-01-02T07:00").fill(b).doses.isEmpty())
    }

    @Test fun `deleting keeps past days`() {
        val b = at("2027-01-02T12:00").delete(start(pill), 1)
        assertEquals(5, b.doses.size)
        assertNull(at("2027-01-02T12:00").nextWake(b))
    }

    @Test fun `taking back an answer`() {
        val e = at("2026-12-31T08:30")
        var b = e.fire(start(pill)).book
        val ids = b.doses.map { it.id }
        b = e.reopen(e.done(b, ids), ids)
        assertEquals(t("2026-12-31T20:00"), e.nextWake(b))
    }

    @Test fun `a clock that was wrong and set back doesn't stop reminders`() {
        val b = at("2028-01-01T07:00").fill(start(pill))
        val e = at("2026-12-31T07:00")
        val f = e.fill(b)
        assertEquals(LocalDate(2026, 12, 31), f.filledTo)
        assertEquals(t("2026-12-31T08:00"), e.nextWake(f))
    }

    @Test fun `another time zone keeps the wall clock time`() {
        val tokyo = TimeZone.of("Asia/Tokyo")
        val e = at("2027-01-01T07:00", tokyo)
        assertEquals(LocalDateTime.parse("2027-01-01T08:00").toInstant(tokyo), e.nextWake(e.fire(start(pill)).book))
    }

    @Test fun `a time skipped by daylight saving still alerts`() {
        val ny = TimeZone.of("America/New_York")
        val b = at("2027-03-13T12:00", ny).save(Book(), pill.copy(times = listOf(150)))
        val e = at("2027-03-14T00:10", ny)
        assertEquals(LocalDateTime.parse("2027-03-14T03:30").toInstant(ny), e.nextWake(e.fill(b)))
    }

    @Test fun `intervals cover the day`() {
        val r = pill.copy(repeat = Repeat.HOURS, everyHours = 8, times = listOf(1200))
        assertEquals(listOf(240, 720, 1200), r.allTimes)
        assertEquals("Every 8 hours from 20:00", r.describe(LocalDate(2026, 12, 31)))
    }

    @Test fun `streaks ignore skips and days off, and stop at a miss`() {
        val e = at("2027-01-05T12:00")
        var b = e.fill(start(walk))
        fun on(d: Int) = b.doses.filter { it.date.day == d }.map { it.id }
        b = e.done(b, on(2) + on(3) + on(5))
        b = e.skip(b, on(4))
        val h = History(b, e.today, t("2027-01-05T12:00"), zone)
        assertEquals(3, h.streak())
        assertEquals(Level.NOTHING, h.level(LocalDate(2027, 1, 4)))
        assertEquals(Level.NONE, h.level(LocalDate(2027, 1, 1)))
        assertEquals(75, h.percent(2027, 1))
        assertNull(h.percent(2026, 11))
    }

    @Test fun `a backup comes back the same, and junk is refused`() {
        val b = at("2026-12-31T08:00").fire(start(pill, walk)).book
        val read = Backup.read(Backup.write(b, Settings(snooze = 15)))
        assertEquals(b, read.book)
        assertEquals(15, read.settings.snooze)
        assertThrows(IllegalArgumentException::class.java) { Backup.read("{}") }
        assertThrows(IllegalArgumentException::class.java) { Backup.read("hello") }
    }

    private val call = Reminder(name = "Call the bank", repeat = Repeat.ONCE, date = LocalDate(2027, 1, 20), times = listOf(600, 900))

    @Test fun `once comes on its day and never again`() {
        val b = at("2026-12-31T21:00").save(Book(), call)
        assertTrue(b.doses.isEmpty())
        // Further ahead than any repeating reminder looks.
        assertEquals(t("2027-01-20T10:00"), at("2026-12-31T21:00").nextWake(b))
        val f = at("2027-01-20T10:00").fire(b)
        assertEquals(listOf(600), f.notify.map { it.minute })
        val done = at("2027-01-20T10:05").done(f.book, listOf(1))
        assertTrue(done.isOver(done.reminders.single()))
        assertNull(at("2027-01-20T10:05").nextWake(done))
        assertEquals(1, at("2027-01-25T10:00").fill(done).doses.size)
        assertTrue(!at("2027-01-20T10:06").reopen(done, listOf(1)).let { it.isOver(it.reminders.single()) })
    }

    @Test fun `once later today is planned right away`() {
        val e = at("2027-01-20T09:00")
        val b = e.save(Book(), call)
        assertEquals(t("2027-01-20T10:00"), e.nextWake(b))
        assertNull(e.nextWake(e.turn(b, 1, false)))
    }

    @Test fun `missed once waits on Today until it is answered`() {
        fun history(b: Book, now: String) = History(b, LocalDateTime.parse(now).date, t(now), zone)
        val b = at("2027-01-22T09:00").fill(at("2026-12-31T21:00").save(Book(), call))
        assertEquals(1, history(b, "2027-01-22T09:00").carried.size)
        val done = at("2027-01-22T09:00").done(b, listOf(1))
        assertEquals(1, history(done, "2027-01-22T20:00").carried.size)
        assertTrue(history(done, "2027-01-23T09:00").carried.isEmpty())
        assertTrue(history(at("2027-01-22T09:00").delete(b, 1), "2027-01-22T09:00").carried.isEmpty())
        // A missed day of something that repeats does not wait.
        assertTrue(history(at("2027-01-22T09:00").fill(start(walk)), "2027-01-22T09:00").carried.isEmpty())
    }

    @Test fun `moving once takes its late dose along`() {
        val e = at("2027-01-22T09:00")
        val late = e.fill(at("2026-12-31T21:00").save(Book(), call))
        val saved = late.reminders.single()
        assertEquals(1, e.save(late, saved.copy(name = "Call them")).doses.size)
        val moved = e.save(late, saved.copy(date = LocalDate(2027, 1, 25)))
        assertTrue(moved.doses.isEmpty())
        assertEquals(t("2027-01-25T10:00"), e.nextWake(moved))
        // An answered one stays in History.
        assertEquals(1, e.save(e.done(late, listOf(1)), saved.copy(date = LocalDate(2027, 1, 25))).doses.size)
        // Turning a repeating reminder into one that comes once keeps its missed days.
        val days = e.fill(start(walk))
        assertEquals(days.doses.size, e.save(days, days.reminders.single().copy(repeat = Repeat.ONCE, date = LocalDate(2027, 1, 25))).doses.size)
    }

    @Test fun `once in words, and in a backup`() {
        fun words(day: LocalDate) = call.describe(day)
        assertEquals("Once, today at 10:00", words(LocalDate(2027, 1, 20)))
        assertEquals("Once, tomorrow at 10:00", words(LocalDate(2027, 1, 19)))
        assertEquals("Once on Wed, Jan 20 at 10:00", words(LocalDate(2027, 1, 1)))
        assertEquals("Once on Wed, Jan 20, 2027 at 10:00", words(LocalDate(2026, 12, 31)))
        assertTrue(call.isPast(t("2027-01-20T10:00"), zone))
        assertTrue(!call.isPast(t("2027-01-20T09:59"), zone))
        val b = at("2026-12-31T21:00").save(Book(), call)
        assertEquals(b, Backup.read(Backup.write(b, Settings())).book)
        assertThrows(IllegalArgumentException::class.java) { Backup.read(Backup.write(b.copy(reminders = b.reminders.map { it.copy(date = null) }), Settings())) }
    }

    @Test fun `coral became orange`() {
        val coral = Settings(accent = 0xFFFF7A66)
        assertEquals(0xFFFF7A00, Backup.readSettings(Backup.writeSettings(coral)).accent)
        assertEquals(0xFFFF7A00, Backup.read(Backup.write(Book(), coral)).settings.accent)
        assertEquals(Settings().accent, Backup.readSettings(null).accent)
    }

    @Test fun `dose text`() {
        assertEquals("1 tablet", pill.detail)
        assertEquals("1.5 tablets", pill.copy(amount = 1.5).detail)
        assertEquals("5 ml", pill.copy(amount = 5.0, unit = DoseUnit.ML).detail)
        assertEquals("", walk.detail)
        assertEquals(10.minutes, walk.snooze.minutes)
    }
}
