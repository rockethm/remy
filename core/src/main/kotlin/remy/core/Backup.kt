package remy.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Settings(
    val defaultAlert: Alert = Alert.NOTIFICATION,
    val snooze: Int = 10,
    val hideNames: Boolean = true,
    val ringInSilent: Boolean = true,
    val louder: Boolean = true,
    val ringFor: Int = 5,
    val accent: Long = 0xFFCDF24B,
    val black: Boolean = false,
    val labels: Boolean = true,
    val light: Boolean = false,
    /** The person allowed the app to go online, which it only does to look for updates. */
    val online: Boolean = false,
    /** Look for an update by itself, at most once a week, when the app is opened. */
    val weekly: Boolean = false,
)

/** Orange took the place of coral in 0.1.6. */
private fun Settings.current() = if (accent == 0xFFFF7A66) copy(accent = 0xFFFF7A00) else this

@Serializable
data class Backup(val version: Int = VERSION, val book: Book, val settings: Settings) {
    companion object {
        const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun write(book: Book, settings: Settings): String = json.encodeToString(serializer(), Backup(VERSION, book, settings))

        /** Throws [IllegalArgumentException] when the text isn't a backup this version can use. */
        fun read(text: String): Backup {
            val b = json.decodeFromString(serializer(), text)
            require(b.version in 1..VERSION) { "Made by a newer version of the app" }
            require(b.book.reminders.map { it.id }.let { it.size == it.toSet().size }) { "Repeated reminders" }
            require(b.book.doses.map { it.id }.let { it.size == it.toSet().size }) { "Repeated doses" }
            val known = b.book.reminders.mapTo(HashSet()) { it.id }
            require(b.book.doses.all { it.reminderId in known && it.minute in 0 until DAY }) { "Broken doses" }
            require(b.book.reminders.all { r ->
                r.id > 0 && r.times.isNotEmpty() && r.times.all { it in 0 until DAY } && r.days.isNotEmpty() && r.days.all { it in 0..6 } &&
                    r.everyHours in 1..24 && r.snooze in 1..DAY && (!r.once || r.date != null)
            }) { "Broken reminders" }
            return b.copy(settings = b.settings.current())
        }

        fun writeSettings(s: Settings) = json.encodeToString(Settings.serializer(), s)
        fun readSettings(text: String?) = runCatching { json.decodeFromString(Settings.serializer(), text!!).current() }.getOrDefault(Settings())
    }
}
