package remy.app

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import remy.core.Backup
import remy.core.Book
import remy.core.Engine
import remy.core.Settings
import remy.core.Status
import kotlin.time.Clock

class App : Application() {
    val store by lazy { Store(this) }

    override fun onCreate() {
        super.onCreate()
        Notifier(this).createChannels()
    }
}

val Context.store get() = (applicationContext as App).store

/** The one place that changes data. Every change is saved, and the next alarm is set again after it. */
class Store(private val context: Context) {
    // Readable before the first unlock, so reminders still work when the phone restarts overnight.
    private val early = context.createDeviceProtectedStorageContext()
    private val prefs = early.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val db by lazy { openDb(early) }
    private val lock = Mutex()
    private val notifier = Notifier(context)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _book = MutableStateFlow<Book?>(null)
    val book: StateFlow<Book?> = _book
    private val _settings = MutableStateFlow(Backup.readSettings(prefs.getString("json", null)))
    val settings: StateFlow<Settings> = _settings

    val tones = Tones(context, early, early.getSharedPreferences("tone", Context.MODE_PRIVATE))

    val updates by lazy { Updates(context, scope, early.getSharedPreferences("updates", Context.MODE_PRIVATE)) { settings.value.online } }

    /**
     * The permissions the person said "Not now" to. It holds until the next version of the app, which asks once more.
     * Not part of a backup, as a new phone needs them again.
     */
    var declined: Set<String>
        get() = if (prefs.getLong("declinedIn", 0) == version) prefs.getStringSet("declined", null).orEmpty().toSet() else emptySet()
        set(v) = prefs.edit().putStringSet("declined", v).putLong("declinedIn", version).apply()
    internal var version = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    private fun engine() = Engine(Clock.System.now(), TimeZoneContext.System.currentTimeZone())
    private suspend fun loaded() = _book.value ?: db.book().load().also { _book.value = it }

    fun set(f: (Settings) -> Settings) {
        _settings.value = f(_settings.value)
        prefs.edit().putString("json", Backup.writeSettings(_settings.value)).apply()
    }

    /** Sends whatever is due and sets the next alarm. Safe to call at any time, and as often as needed. */
    suspend fun wake() = lock.withLock {
        val old = loaded()
        val e = engine()
        val fired = e.fire(old)
        _book.value = fired.book
        // Alarm and alert before saving: if saving fails, a repeated alert is better than a lost one.
        Alarms.set(context, e.nextWake(fired.book))
        val zone = TimeZoneContext.System.currentTimeZone()
        fired.notify.forEach { d -> fired.book.reminder(d.reminderId)?.let { notifier.show(it, d, zone, settings.value.hideNames) } }
        if (fired.ring.isNotEmpty()) Ring.start(context, fired.ring.map { it.id })
        db.book().save(old, fired.book)
    }

    suspend fun change(f: Engine.(Book) -> Book) = lock.withLock {
        val old = loaded()
        val e = engine()
        val new = e.f(e.fill(old))
        db.book().save(old, new)
        _book.value = new
        Alarms.set(context, e.nextWake(new))
        val now = new.doses.associateBy { it.id }
        val settled = old.doses.filter { a ->
            val b = now[a.id]
            a.status == Status.OPEN && (b == null || b.status != Status.OPEN || b.snoozedTo != a.snoozedTo || new.reminder(b.reminderId)?.active != true)
        }.map { it.id }
        settled.forEach(notifier::cancel)
        Ring.drop(settled)
    }

    fun edit(f: Engine.(Book) -> Book) {
        scope.launch { change(f) }
    }

    fun backup(): String = Backup.write(_book.value ?: Book(), settings.value)

    suspend fun restore(text: String) {
        val b = Backup.read(text)
        change { b.book }
        // Going online is a choice for this phone, so a file can't make it.
        set { b.settings.copy(online = it.online, weekly = it.weekly) }
        // What was missed since the backup was made should not all alert at once.
        change { book ->
            leave(fill(book), fill(book).doses.filter { it.status == Status.OPEN && it.dueAt(TimeZoneContext.System.currentTimeZone()) < Clock.System.now() }.map { it.id })
        }
    }

    fun log(what: String, e: Throwable) = Log.e("remy", what, e)
}
