package remy.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import remy.core.Category
import remy.core.Dose
import remy.core.Reminder
import remy.core.Repeat
import remy.core.Status
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DbTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Makes a database the way an older version left it, from the schema that was saved with that version. */
    private fun old(version: Int, vararg rows: String) {
        val file = context.getDatabasePath("remy.db").apply { parentFile!!.mkdirs(); delete() }
        val schema = JSONObject(File("schemas/remy.app.Db/$version.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val t = tables.getJSONObject(i)
                fun make(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", t.getString("tableName")))
                make(t.getString("createSql"))
                t.optJSONArray("indices")?.let { l -> for (k in 0 until l.length()) make(l.getJSONObject(k).getString("createSql")) }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            rows.forEach(db::execSQL)
            db.version = version
        }
    }

    @Test fun `data from before one-time reminders is kept`() = runBlocking {
        old(
            1,
            "INSERT INTO reminder VALUES (7, 'Losartan', 'MED', 'bell', 1.5, 'TABLET', 'DAYS', '0,2', 8, '480,1200', 'FULL_SCREEN', 15, 1, 1, 0)",
            "INSERT INTO dose VALUES (3, 7, '2026-12-30', 480, 'DONE', 1000, NULL, 1, NULL)",
            "INSERT INTO meta VALUES (0, '2026-12-31')",
        )
        val db = openDb(context)
        val b = db.book().load()
        val r = b.reminders.single()
        assertEquals(listOf("Losartan", Category.MED, 1.5, Repeat.DAYS, setOf(0, 2), listOf(480, 1200), null), listOf(r.name, r.category, r.amount, r.repeat, r.days, r.times, r.date))
        assertEquals(Status.DONE, b.doses.single().status)
        assertEquals(LocalDate(2026, 12, 31), b.filledTo)
        val call = Reminder(8, "Call", repeat = Repeat.ONCE, date = LocalDate(2027, 1, 20))
        val next = b.copy(reminders = b.reminders + call, doses = b.doses + Dose(4, 8, LocalDate(2027, 1, 20), 480))
        db.book().save(b, next)
        assertEquals(next, db.book().load())
        db.close()
    }
}
