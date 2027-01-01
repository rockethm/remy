package remy.app

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.datetime.LocalDate
import remy.core.Alert
import remy.core.Book
import remy.core.Category
import remy.core.Dose
import remy.core.DoseUnit
import remy.core.Reminder
import remy.core.Repeat
import remy.core.Status
import kotlin.time.Instant

@Entity(tableName = "reminder")
data class ReminderRow(
    @PrimaryKey val id: Long,
    val name: String,
    val category: String,
    val ownIcon: String,
    val amount: Double,
    val unit: String,
    val repeat: String,
    val days: String,
    val everyHours: Int,
    val times: String,
    val alert: String,
    val snooze: Int,
    val nag: Boolean,
    val on: Boolean,
    val deleted: Boolean,
    /** Since version 2. Only set on a reminder that comes once. */
    val date: String? = null,
)

@Entity(tableName = "dose", indices = [Index("reminderId", "date", "minute", unique = true)])
data class DoseRow(
    @PrimaryKey val id: Long,
    val reminderId: Long,
    val date: String,
    val minute: Int,
    val status: String,
    val answeredAt: Long?,
    val snoozedTo: Long?,
    val alerted: Boolean,
    val againAt: Long?,
)

@Entity(tableName = "meta")
data class MetaRow(@PrimaryKey val id: Int = 0, val filledTo: String?)

@Dao
interface BookDao {
    @Query("SELECT * FROM reminder ORDER BY id") suspend fun reminders(): List<ReminderRow>
    @Query("SELECT * FROM dose ORDER BY id") suspend fun doses(): List<DoseRow>
    @Query("SELECT * FROM meta WHERE id = 0") suspend fun meta(): MetaRow?
    @Upsert suspend fun putReminders(rows: List<ReminderRow>)
    @Upsert suspend fun putDoses(rows: List<DoseRow>)
    @Upsert suspend fun putMeta(row: MetaRow)
    @Query("DELETE FROM reminder WHERE id IN (:ids)") suspend fun dropReminders(ids: List<Long>)
    @Query("DELETE FROM dose WHERE id IN (:ids)") suspend fun dropDoses(ids: List<Long>)

    @Transaction
    suspend fun load() = Book(
        reminders().map { it.toModel() }, doses().map { it.toModel() }, meta()?.filledTo?.let(LocalDate::parse),
    )

    /** Writes only what differs between the two. */
    @Transaction
    suspend fun save(old: Book, new: Book) {
        val r = old.reminders.associateBy { it.id }
        val d = old.doses.associateBy { it.id }
        // Removals first, so that a new dose can take the place of a removed one. Chunks stay under SQLite's variable limit.
        (d.keys - new.doses.mapTo(HashSet()) { it.id }).chunked(500).forEach { dropDoses(it) }
        (r.keys - new.reminders.mapTo(HashSet()) { it.id }).chunked(500).forEach { dropReminders(it) }
        putReminders(new.reminders.filter { r[it.id] != it }.map { it.toRow() })
        putDoses(new.doses.filter { d[it.id] != it }.map { it.toRow() })
        if (old.filledTo != new.filledTo) putMeta(MetaRow(filledTo = new.filledTo?.toString()))
    }
}

@Database(entities = [ReminderRow::class, DoseRow::class, MetaRow::class], version = 2, autoMigrations = [AutoMigration(from = 1, to = 2)])
abstract class Db : RoomDatabase() {
    abstract fun book(): BookDao
}

fun openDb(context: Context): Db =
    Room.databaseBuilder<Db>(context, context.getDatabasePath("remy.db").absolutePath)
        .setDriver(AndroidSQLiteDriver())
        .build()

private fun ints(s: String) = s.split(',').filter { it.isNotEmpty() }.map { it.toInt() }

private fun ReminderRow.toModel() = Reminder(
    id, name, Category.valueOf(category), ownIcon, amount, DoseUnit.valueOf(unit), Repeat.valueOf(repeat), ints(days).toSet(),
    everyHours, ints(times), date?.let(LocalDate::parse), Alert.valueOf(alert), snooze, nag, on, deleted,
)

private fun Reminder.toRow() = ReminderRow(
    id, name, category.name, ownIcon, amount, unit.name, repeat.name, days.joinToString(","), everyHours,
    times.joinToString(","), alert.name, snooze, nag, on, deleted, date?.toString(),
)

private fun DoseRow.toModel() = Dose(
    id, reminderId, LocalDate.parse(date), minute, Status.valueOf(status), answeredAt?.let(Instant::fromEpochMilliseconds),
    snoozedTo?.let(Instant::fromEpochMilliseconds), alerted, againAt?.let(Instant::fromEpochMilliseconds),
)

private fun Dose.toRow() = DoseRow(
    id, reminderId, date.toString(), minute, status.name, answeredAt?.toEpochMilliseconds(), snoozedTo?.toEpochMilliseconds(),
    alerted, againAt?.toEpochMilliseconds(),
)
