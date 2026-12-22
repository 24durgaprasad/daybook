package com.daybook.app.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.platform.WidgetArt
import com.daybook.app.platform.WidgetDay
import com.daybook.app.platform.WidgetLook
import com.daybook.app.platform.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every widget, drawn with today's real numbers, ready to add. */
@Composable
fun WidgetGallery(m: MainViewModel) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val drawn by produceState(emptyMap<WidgetLook, Bitmap>(), m.data) {
        value = withContext(Dispatchers.IO) {
            val day = WidgetDay.read(context)
            WidgetLook.entries.associateWith { WidgetArt(context, it.width, it.height).draw(it, day) }
        }
    }
    Title("Widgets")
    T("These show your own numbers. Tap Add, then place it on your home screen.", 13, color = p.sub)
    WidgetLook.entries.forEach { look ->
        Column(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            drawn[look]?.let {
                Image(
                    it.asImageBitmap(), look.title,
                    Modifier.widthIn(max = look.width.dp).fillMaxWidth().aspectRatio(look.width.toFloat() / look.height),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(look.title, 15, 700)
                    T(look.about, 12, color = p.sub)
                }
                OutlinedButton(onClick = {
                    if (!Widgets.add(context, look)) {
                        Toast.makeText(context, "Long-press your home screen, choose Widgets, then Daybook", Toast.LENGTH_LONG).show()
                    }
                }) { T("Add", 13, 700) }
            }
        }
    }
}
