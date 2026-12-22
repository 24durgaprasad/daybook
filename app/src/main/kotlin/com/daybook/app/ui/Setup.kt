package com.daybook.app.ui

import com.daybook.app.platform.Payments
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import com.daybook.app.flag

/** Lists the features that are still off, so nothing looks broken without explanation. */
@Composable
fun Setup(m: MainViewModel) {
    val context = LocalContext.current
    m.sheet // Re-check after the settings sheet closes.
    val missing = listOfNotNull(
        ("Walk tracking" to "Turn on Count steps").takeIf { !context.flag("steps_on") },
        ("Automatic spending" to "Turn on Read payment notifications").takeIf { !context.flag("payments_on") },
        ("Automatic spending" to "Allow notification access").takeIf { context.flag("payments_on") && !Payments.allowed(context) },
    )
    if (missing.isEmpty()) return
    Section("Finish setting up")
    Panel(onClick = { m.sheet = Sheet.Settings }) {
        missing.forEach { (name, step) ->
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                T(name, 15, 600)
                T(step, 12, color = LocalPalette.current.accent)
            }
        }
    }
}
