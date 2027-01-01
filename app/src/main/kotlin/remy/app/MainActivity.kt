package remy.app

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import remy.app.ui.Home
import remy.app.ui.LocalLook
import remy.app.ui.Look
import remy.app.ui.Ui
import remy.app.ui.View
import remy.app.ui.checkPhone
import remy.app.ui.needsNotificationRequest
import kotlin.time.Clock

fun ComponentActivity.darkBars() {
    val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    enableEdgeToEdge(clear, clear)
}

@Composable
fun Themed(content: @Composable () -> Unit) {
    val s by LocalContext.current.store.settings.collectAsState()
    val look = remember(s.accent, s.black) { Look(Color(s.accent), if (s.black) Color.Black else Color(0xFF0B0B0A)) }
    CompositionLocalProvider(LocalLook provides look, content = content)
}

class MainActivity : ComponentActivity() {
    private val ui by lazy { Ui(store) }
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ui.visits++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        darkBars()
        super.onCreate(savedInstanceState)
        setContent {
            val book by store.book.collectAsState()
            val settings by store.settings.collectAsState()
            val ringing by Ring.ids.collectAsState()
            // Opening the app during an alarm, or having it open when one starts, goes straight to the alarm.
            LaunchedEffect(ringing.isNotEmpty(), ui.visits) {
                if (ringing.isNotEmpty() && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                    startActivity(Intent(this@MainActivity, AlarmActivity::class.java))
                }
            }
            val now by produceState(Clock.System.now(), ui.visits, book) {
                while (true) {
                    value = Clock.System.now()
                    delay(60_000 - value.toEpochMilliseconds() % 60_000 + 20)
                }
            }
            val zone = TimeZoneContext.System.currentTimeZone()
            val today = now.toLocalDateTime(zone).date
            LaunchedEffect(today, ui.visits) { store.wake() }
            // The window stays plain until the data is there, which takes a few milliseconds.
            book?.let { b ->
                val phone = remember(ui.visits, b) { checkPhone(this, b.reminders) }
                val wants = b.reminders.any { it.active }
                LaunchedEffect(wants) { if (wants && !ui.setup && needsNotificationRequest(this@MainActivity)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
                Themed { Home(ui, remember(b, settings, now) { View(b, settings, now, zone, today) }, phone) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ui.visits++
    }
}
