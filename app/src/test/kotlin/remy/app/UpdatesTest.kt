package remy.app

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest

private val APK = ByteArray(200_000) { it.toByte() }
private val SUM = MessageDigest.getInstance("SHA-256").digest(APK).joinToString("") { "%02x".format(it) }

internal val RELEASE = """{"tag_name":"v9.0.0","body":"## Remy 9\r\n\r\n- New: a test.\r\n- More","assets":[
    {"name":"notes.txt","size":3,"browser_download_url":"$REPO/releases/download/v9.0.0/notes.txt"},
    {"name":"remy-9.0.0.apk","size":${APK.size},"digest":"sha256:$SUM","browser_download_url":"$REPO/releases/download/v9.0.0/remy-9.0.0.apk"}]}"""

@RunWith(RobolectricTestRunner::class)
class UpdatesTest {
    private val app = RuntimeEnvironment.getApplication() as App
    private val prefs = app.getSharedPreferences("test", Context.MODE_PRIVATE)
    private var online = true
    private val asked = mutableListOf<String>()
    private fun updates(web: (String) -> ByteArray) = Updates(app, CoroutineScope(Dispatchers.IO), prefs) { online }.also { u ->
        u.web = { synchronized(asked) { asked += it }; web(it).inputStream() }
        u.verify = {}
    }
    private fun both(apk: ByteArray = APK) = updates { if (it.endsWith(".apk")) apk else RELEASE.toByteArray() }
    private inline fun <reified T : Update> Updates.reach(): T = runBlocking { withTimeout(5000) { state.first { it is T } as T } }

    @Test fun `versions compare by number`() {
        assertTrue(Release.newer("0.1.10", "0.1.9"))
        assertTrue(Release.newer("1.0", "0.9.9"))
        assertFalse(Release.newer("0.1.5", "0.1.5"))
        assertFalse(Release.newer("0.1", "0.1.0"))
        assertFalse(Release.newer("0.1.4", "0.1.5"))
    }

    @Test fun `only an APK of this project counts`() {
        val r = Release.read(RELEASE)!!
        assertEquals("9.0.0", r.version)
        assertEquals("New: a test.", r.note)
        assertEquals(SUM, r.sha256)
        assertNull(Release.read(RELEASE.replace("github.com/rockethm/remy", "example.com/x")))
    }

    @Test fun `nothing goes online before it is allowed`() {
        online = false
        both().run { check(); checkWeekly(); download() }
        Thread.sleep(100)
        assertEquals(emptyList<String>(), asked)
    }

    @Test fun `it finds, downloads and checks a new version`() {
        val u = both()
        u.check()
        u.reach<Update.Found>()
        u.download()
        u.reach<Update.Ready>()
        assertEquals(2, asked.size)
        assertEquals(APK.toList(), File(app.cacheDir, "update.apk").readBytes().toList())
        // Going offline throws it all away.
        u.stop()
        assertEquals(Update.Idle, u.state.value)
        assertFalse(File(app.cacheDir, "update.apk").exists())
    }

    @Test fun `a changed or cut off file is refused, and can be tried again`() {
        for (bad in listOf(APK.copyOf().also { it[5] = 99 }, APK.copyOf(1000), APK + 1)) {
            val u = both(bad)
            u.check()
            u.reach<Update.Found>()
            u.download()
            assertEquals("9.0.0", u.reach<Update.Failed>().release!!.version)
        }
    }

    @Test fun `no release, no connection and no news`() {
        updates { throw FileNotFoundException() }.run { check(); reach<Update.Latest>() }
        updates { throw IOException() }.run { check(); assertNull(reach<Update.Failed>().release) }
        updates { RELEASE.replace("v9.0.0", "v0.0.1").toByteArray() }.run { check(); reach<Update.Latest>() }
    }

    @Test fun `the weekly check runs once a week, and its find is remembered`() {
        both().run { checkWeekly(); reach<Update.Found>() }
        both().run { assertTrue(state.value is Update.Found); checkWeekly() }
        prefs.edit().remove("found").apply()
        both().checkWeekly()
        Thread.sleep(100)
        assertEquals(1, asked.size)
    }
}
