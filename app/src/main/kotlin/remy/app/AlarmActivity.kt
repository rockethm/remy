package remy.app

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import remy.app.ui.AlarmLine
import remy.app.ui.AlarmScreen
import remy.core.Alert
import remy.core.Book
import remy.core.Engine

/** The alarm over the lock screen. It closes by itself when there is nothing left to answer. */
class AlarmActivity : ComponentActivity() {
    companion object {
        /** Whether the alarm is on the screen right now. */
        var visible = false
            private set
    }

    override fun onStart() {
        super.onStart()
        visible = true
    }

    override fun onStop() {
        visible = false
        super.onStop()
    }

    private var answered by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        dress(store.settings.value)
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        lifecycleScope.launch { Ring.ids.collect { if (it.isEmpty()) finish() } }
        setContent {
            BackHandler {}
            val ids by Ring.ids.collectAsState()
            val book by store.book.collectAsState()
            val rows = remember(ids, book) { Ring.rows(book) }
            // Keeps the last picture while the activity closes.
            val shown = remember { arrayOf(rows) }
            if (rows.isNotEmpty() && !answered) shown[0] = rows
            if (shown[0].isEmpty()) return@setContent
            val zone = TimeZoneContext.System.currentTimeZone()
            val lines = shown[0].map { (r, d) -> AlarmLine(d.id, r.name, r.detail, r.isMed, d.dueMinute(zone)) }
            Themed {
                key(lines.map { it.key }) {
                    AlarmScreen(
                        lines, (shown[0].firstOrNull { it.first.alert == Alert.FULL_SCREEN } ?: shown[0].first()).first.snooze,
                        onHush = { Ring.hushed.value = true },
                        onTake = { k -> answer(lines, k) { done(it, k) } },
                        onSkip = { k -> answer(lines, k) { skip(it, k) } },
                        onSnooze = { k, minutes -> answer(lines, k) { snooze(it, k, minutes) } },
                    )
                }
            }
        }
    }

    /** Answers the ticked ones. The others stay open on Today, and don't alert again. */
    private fun answer(lines: List<AlarmLine>, ticked: List<Long>, f: Engine.(Book) -> Book) {
        if (answered) return
        answered = true
        val rest = lines.map { it.key } - ticked.toSet()
        store.scope.launch {
            store.change { leave(f(it), rest) }
            Ring.drop(rest)
        }
    }
}
