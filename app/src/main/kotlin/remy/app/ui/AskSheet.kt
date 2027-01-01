package remy.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A question before something new: going online for the first time, or installing an update. */
enum class Ask { ONLINE, ONLINE_AND_CHECK, ONLINE_WEEKLY, INSTALL }

private val ONLINE = listOf(
    "lock" to "Your reminders and history stay on this phone",
    "code" to "It only contacts GitHub, which sees your IP address",
    "offline" to "You can turn this off again in Settings",
)
private val INSTALL = listOf(
    "gear" to "Android’s settings open next",
    "check" to "Turn on “Allow from this source”",
    "refresh" to "Come back, and the download starts",
)

@Composable
fun BoxScope.AskSheet(ui: Ui, backdrop: Backdrop) {
    val context = LocalContext.current
    val page = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) ui.updates.download()
        else ui.say("Android still blocks installs from Remy")
    }
    Sheet(ui.ask, backdrop, "Close", { ui.ask = null }, top = 28.dp, gap = 22.dp) { ask ->
        val l = look
        val install = ask == Ask.INSTALL
        Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp)) {
            Txt(if (install) "Let Remy install updates?" else "Let Remy go online?", 24f, Modifier.semantics { heading() }, weight = 600, line = 1.2f, spacing = -0.015f)
            Txt(if (install) "Android blocks this until you allow it. You only do it once." else "Remy works offline. It only needs the internet to look for updates.", 16f, color = l.soft)
        }
        Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(16.dp)) {
            (if (install) INSTALL else ONLINE).forEach { (icon, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ico(icon, 26.dp, l.accentLine, 1.8f)
                    Txt(text, 16f, Modifier.weight(1f), weight = 500)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Not now", Modifier.weight(1f), 56.dp, edge = l.veil.copy(alpha = 0.2f)) { ui.ask = null }
            Pill(if (install) "Open settings" else if (ask == Ask.ONLINE_AND_CHECK) "Allow and check" else "Allow", Modifier.weight(1.4f), 56.dp, l.accent, l.onAccent) {
                ui.ask = null
                if (!install) ui.allowOnline(ask)
                else if (runCatching { page.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }.isFailure)
                    ui.say("Look for “Install unknown apps” in the phone’s settings")
            }
        }
    }
}
