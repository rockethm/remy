package remy.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

const val REPO = "https://github.com/rockethm/remy"
private const val LATEST = "https://api.github.com/repos/rockethm/remy/releases/latest"
private const val WEEK = 7 * 24 * 3_600_000L

/** A version published on GitHub. [sha256] is null when GitHub gives none. */
data class Release(val version: String, val note: String, val url: String, val size: Long, val sha256: String?) {
    companion object {
        /** Null when the release has no APK of this project. */
        fun read(text: String): Release? {
            val o = JSONObject(text)
            val files = o.getJSONArray("assets")
            val apk = (0 until files.length()).map { files.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk") && it.getString("browser_download_url").startsWith("$REPO/releases/download/") } ?: return null
            // The first line of the notes that is a sentence, not a heading.
            val note = o.optString("body").lines().map { it.trim().trimStart('-', '*', ' ') }.firstOrNull { it.isNotEmpty() && it[0] != '#' }.orEmpty()
            return Release(
                o.getString("tag_name").removePrefix("v"), if (note.length > 200) note.take(199) + "…" else note, apk.getString("browser_download_url"),
                apk.getLong("size"), apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
            )
        }

        fun newer(a: String, than: String): Boolean {
            fun parts(v: String) = v.split('.', '-').map { it.toIntOrNull() ?: 0 }
            val x = parts(a)
            val y = parts(than)
            for (i in 0 until maxOf(x.size, y.size)) x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 }).let { if (it != 0) return it > 0 }
            return false
        }
    }
}

sealed interface Update {
    data object Idle : Update
    data object Checking : Update
    data object Latest : Update
    data class Found(val release: Release) : Update
    data class Loading(val release: Release, val percent: Int) : Update
    data class Ready(val release: Release) : Update
    /** [release] is there when the download failed, and null when the check did. */
    data class Failed(val title: String, val why: String, val release: Release? = null) : Update
}

/**
 * Looks for a new version on GitHub, downloads it and hands it to Android.
 * This is the only code that goes online, and it does nothing until the person has allowed it.
 */
class Updates(private val context: Context, private val scope: CoroutineScope, private val prefs: SharedPreferences, private val allowed: () -> Boolean) {
    val installed: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    private val file = File(context.cacheDir, "update.apk")
    private var job: Job? = null
    private val _state = MutableStateFlow<Update>(Update.Idle)
    val state: StateFlow<Update> = _state

    /** Opens an address. Tests put their own here. */
    internal var web: (String) -> InputStream = ::open

    init {
        // A version that was found stays on offer after the app closes.
        val last = prefs.getString("found", null)?.let { runCatching { Release.read(it) }.getOrNull() }
        if (last != null && allowed() && Release.newer(last.version, installed)) _state.value = Update.Found(last)
        else scope.launch(Dispatchers.IO) { if (_state.value == Update.Idle) file.delete() }
    }

    private fun open(address: String): InputStream {
        val c = URL(address).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        // Android would add the phone's model and version here. GitHub only asks for a name.
        c.setRequestProperty("User-Agent", "Remy")
        return c.inputStream
    }

    private fun run(failed: (Exception) -> Update, work: suspend CoroutineScope.() -> Unit) {
        if (!allowed()) return
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                _state.value = failed(e)
            }
        }
    }

    fun check() {
        val before = _state.value
        if (before is Update.Checking || before is Update.Loading || before is Update.Ready || !allowed()) return
        _state.value = Update.Checking
        run({ Update.Failed("Couldn’t check", "Look at your connection and try again") }) {
            _state.value = latest()?.let { Update.Found(it) } ?: Update.Latest
        }
    }

    /** The newest version, or null when this one is. */
    private fun CoroutineScope.latest(): Release? {
        val text = try {
            web(LATEST).use { it.readBytes().decodeToString() }
        } catch (_: FileNotFoundException) {
            null // Nothing is published yet.
        }
        val r = text?.let(Release::read)?.takeIf { Release.newer(it.version, installed) }
        ensureActive()
        prefs.edit().putString("found", text.takeIf { r != null }).putLong("checked", System.currentTimeMillis()).apply()
        return r
    }

    /** The weekly check, made when the app is opened. It stays quiet when there is no connection. */
    fun checkWeekly() {
        val since = System.currentTimeMillis() - prefs.getLong("checked", 0)
        if (since in 0 until WEEK || (_state.value != Update.Idle && _state.value != Update.Latest) || !allowed()) return
        run({ Update.Idle }) {
            latest()?.let { _state.value = Update.Found(it) }
        }
    }

    fun download() {
        val r = when (val s = _state.value) {
            is Update.Found -> s.release
            is Update.Failed -> s.release
            else -> null
        } ?: return
        if (!allowed()) return
        _state.value = Update.Loading(r, 0)
        run({ e -> Update.Failed(if (e is BadFile) "That file can’t be used" else "The download stopped", if (e is BadFile) e.why else "Look at your connection and try again", r) }) {
            file.delete()
            val sum = MessageDigest.getInstance("SHA-256")
            var got = 0L
            web(r.url).use { from ->
                file.outputStream().use { to ->
                    val part = ByteArray(64 * 1024)
                    while (true) {
                        val n = from.read(part)
                        if (n < 0) break
                        ensureActive()
                        to.write(part, 0, n)
                        sum.update(part, 0, n)
                        got += n
                        if (got > r.size) break
                        _state.value = Update.Loading(r, (got * 100 / r.size.coerceAtLeast(1)).toInt())
                    }
                }
            }
            if (got < r.size) throw IOException("Only $got of ${r.size} bytes")
            val hex = sum.digest().joinToString("") { "%02x".format(it) }
            if (got > r.size || (r.sha256 != null && !hex.equals(r.sha256, true))) throw BadFile("It isn’t the file that was published")
            verify()
            ensureActive()
            _state.value = Update.Ready(r)
        }
    }

    private class BadFile(val why: String) : Exception(why)

    /** Android checks this too, but its message doesn't say what is wrong. */
    internal var verify: () -> Unit = {
        val pm = context.packageManager
        @Suppress("DEPRECATION") val flag = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val new = pm.getPackageArchiveInfo(file.path, flag)
        val old = pm.getPackageInfo(context.packageName, flag)
        if (new == null || new.packageName != context.packageName) throw BadFile("It isn’t Remy")
        if (PackageInfoCompat.getLongVersionCode(new) <= PackageInfoCompat.getLongVersionCode(old)) throw BadFile("It isn’t newer than what you have")
        val key = new.keys()
        if (key != null && key != old.keys()) throw BadFile("It was signed by someone else")
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.keys() = (if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures)?.toSet()

    /** Android asks the person to confirm, then closes the app to replace it. */
    fun install() {
        val r = (_state.value as? Update.Ready)?.release ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(context.packageName)
                    setSize(file.length())
                }
                val id = installer.createSession(params)
                installer.openSession(id).use { s ->
                    s.openWrite("remy", 0, file.length()).use { to ->
                        file.inputStream().use { it.copyTo(to) }
                        s.fsync(to)
                    }
                    // Android fills in the answer, so this one has to be mutable.
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    s.commit(PendingIntent.getBroadcast(context, id, Intent(context, InstallReceiver::class.java), flags).intentSender)
                }
            } catch (e: Exception) {
                context.store.log("Could not install", e)
                failed(r)
            }
        }
    }

    internal fun failed(r: Release? = (_state.value as? Update.Ready)?.release) {
        if (r != null) _state.value = Update.Failed("The update didn’t install", "Download it again to retry", r)
    }

    /** Stops whatever is going on, and forgets what was found. */
    fun stop() {
        job?.cancel()
        prefs.edit().remove("found").apply()
        _state.value = Update.Idle
        file.delete()
    }
}

/** Android's answers while it installs an update. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            // Saying no keeps the file, so that Install can be tapped again.
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> {}
            else -> context.store.updates.failed()
        }
    }
}
