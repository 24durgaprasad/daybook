package com.daybook.app.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import com.daybook.app.clock
import com.daybook.app.platform.Cloud
import java.util.Calendar

/** Your picture, or your initial until you choose one. */
@Composable
fun Avatar(m: MainViewModel, size: Dp, onClick: () -> Unit) {
    val p = LocalPalette.current
    val image = remember(m.photo) {
        runCatching {
            val bytes = Base64.decode(m.photo!!, Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)!!.asImageBitmap()
        }.getOrNull()
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(if (p.style == Style.POCKETS) p.selected else p.card)
            .border(2.dp, if (p.style == Style.POCKETS) Color.Transparent else p.accent, CircleShape).clickable(onClick = onClick),
        Alignment.Center,
    ) {
        if (image != null) Image(image, "Profile photo", Modifier.size(size), contentScale = ContentScale.Crop)
        else if (m.name.isNotBlank()) T(m.name.take(1).uppercase(), (size.value / 2.4f).toInt(), 700, p.accent, p.heading)
        else Icon(Icons.User, "Profile", Modifier.size(size / 2), p.accent)
    }
}

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

@Composable
fun Greeting(m: MainViewModel) {
    val p = LocalPalette.current
    val first = m.name.trim().substringBefore(' ')
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(m, 60.dp) { m.sheet = Sheet.Me }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            T(at("EEEE, d MMMM", System.currentTimeMillis() / 1000).uppercase(), 11, 700, if (p.style == Style.POCKETS) p.sub else p.accent)
            T(if (first.isEmpty()) "Hello there" else "Hello, $first", 28, 700, family = p.heading, lines = 1)
            T(greeting(), 13, color = p.sub)
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(p.card).border(1.dp, p.line, CircleShape)
                .clickable { m.sheet = Sheet.Settings },
            Alignment.Center,
        ) { Icon(Icons.Settings, "Settings", Modifier.size(20.dp), p.text) }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier.clip(CircleShape.copy(androidx.compose.foundation.shape.CornerSize(18.dp))).background(p.line.copy(alpha = .35f)).padding(14.dp)) {
        T(value, 22, 700, family = p.heading, lines = 1)
        T(label, 12, color = p.sub)
    }
}

@Composable
fun ProfilePage(m: MainViewModel) {
    val context = LocalContext.current
    val p = LocalPalette.current
    var name by remember { mutableStateOf(m.name) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { m.choosePhoto(it) } }
    fun choose() = pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    val stats = remember(m.data) { m.core.stats(clock()) }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(m, 112.dp, ::choose)
        Row {
            TextButton(onClick = ::choose) { T(if (m.photo.isNullOrEmpty()) "Add photo" else "Change photo", 13, 700, p.accent) }
            if (!m.photo.isNullOrEmpty()) TextButton(onClick = { m.choosePhoto(null) }) { T("Remove", 13, color = p.sub) }
        }
        T("@" + Cloud.email(context), 12, color = p.sub)
    }
    Field(name, "Your name") { name = it }
    if (name.trim() != m.name) Button(onClick = { m.rename(name) }, modifier = Modifier.fillMaxWidth()) { T("Save name", 14, 700, p.onAccent) }

    Section("So far")
    stats.since?.let { T("Journaling since ${at("d MMMM yyyy", it)}", 13, color = p.sub, modifier = Modifier.padding(bottom = 8.dp)) }
    listOf(
        "Days with entries" to "${stats.activeDays}",
        "Entries" to "${stats.entries}",
        "Things done" to "${stats.done}",
        "Best habit streak" to "${stats.bestStreak} days",
        "Total walked" to "${km(stats.walkM)} km",
        "Best step day" to "%,d".format(stats.bestSteps),
        "Spent in all" to rupees(stats.spent),
        "Documents" to "${m.life.documents.size}",
    ).chunked(2).forEach { pair ->
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { (label, value) -> Stat(label, value, Modifier.weight(1f)) }
        }
    }
}
