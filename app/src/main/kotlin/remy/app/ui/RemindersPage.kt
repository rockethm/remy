package remy.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import remy.core.Alert
import remy.core.describe

@Composable
fun RemindersPage(ui: Ui, view: View, scroll: ScrollState) = Page(scroll) {
    Title("Reminders", Modifier.padding(horizontal = 4.dp))
    if (view.reminders.isEmpty()) {
        Txt("Your reminders will be listed here. Tap + to add one.", 16f, Modifier.padding(horizontal = 4.dp), color = look.muted)
        return@Page
    }
    Rows(view.reminders, { it.id }) { r ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).tap(wide = true) { ui.edit(r) }.padding(start = 16.dp, end = 12.dp, top = 15.dp, bottom = 15.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Ico(r.icon, 26.dp, if (r.on) look.accentLine else look.faint)
                Column(Modifier.weight(1f)) {
                    Txt(r.name, 17f, weight = 500)
                    Txt(r.describe(view.today), 15f, color = look.muted)
                    Txt(if (r.alert == Alert.FULL_SCREEN) "Full-screen alarm" else "Notification", 15f, color = look.muted)
                }
            }
            Spacer(Modifier.size(1.dp, 36.dp).background(look.rail))
            Box(
                Modifier.tap("${r.name} on", role = Role.Switch) { ui.turn(r) }.semantics { toggleableState = ToggleableState(r.on) }
                    .padding(start = 14.dp, end = 16.dp, top = 24.dp, bottom = 24.dp),
            ) { Switch(r.on) }
        }
    }
}
