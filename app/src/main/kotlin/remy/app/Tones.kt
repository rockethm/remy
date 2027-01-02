package remy.app

import android.content.Context
import android.content.SharedPreferences
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** A sound picked from the phone's list. */
data class Tone(val uri: String, val name: String)

/**
 * The sound of full-screen alarms, when the person picked one in place of the phone's own alarm sound.
 *
 * The app keeps a copy of it, as the original can't be read before the first unlock, and may be deleted one day.
 * It is not part of a backup, as another phone has other sounds.
 *
 * @param early storage that can be read before the first unlock
 */
class Tones(private val context: Context, early: Context, private val prefs: SharedPreferences) {
    private val copy = File(early.filesDir, "alarm-sound")
    private val lock = Mutex()

    private val _picked = MutableStateFlow(prefs.getString("uri", null)?.let { Tone(it, prefs.getString("name", null).orEmpty()) })
    /** Null stands for the phone's own alarm sound. */
    val picked: StateFlow<Tone?> = _picked

    /** What to play, or null for the phone's own alarm sound. */
    val file: Uri? get() = if (_picked.value != null && copy.exists()) Uri.fromFile(copy) else null

    /** Takes what the phone's sound picker gave back. Returns false, and changes nothing, when that sound can't be read. */
    suspend fun pick(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            if (RingtoneManager.getDefaultType(uri) == RingtoneManager.TYPE_ALARM) {
                _picked.value = null
                prefs.edit().clear().apply()
                copy.delete()
                return@withLock true
            }
            val part = File(copy.path + ".part")
            try {
                val from = context.contentResolver.openInputStream(uri) ?: throw IOException("Nothing there")
                val size = from.use { i -> part.outputStream().use { i.copyTo(it) } }
                if (size == 0L || !part.renameTo(copy)) throw IOException("Could not keep a copy")
            } catch (e: Exception) {
                Log.w("remy", "Can't use $uri", e)
                part.delete()
                return@withLock false
            }
            val name = runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
            val tone = Tone(uri.toString(), name.orEmpty().ifBlank { "Your own sound" })
            prefs.edit().putString("uri", tone.uri).putString("name", tone.name).apply()
            _picked.value = tone
            true
        }
    }
}
