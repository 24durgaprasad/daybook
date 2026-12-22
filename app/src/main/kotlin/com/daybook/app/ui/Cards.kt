package com.daybook.app.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import com.daybook.app.platform.Keys
import uniffi.daybook_core.Card

private val faces = listOf(
    Color(0xFFFF9F0A) to Color(0xFFFF375F), Color(0xFF32ADE6) to Color(0xFF0A47C2),
    Color(0xFFBF5AF2) to Color(0xFF4B3BD6), Color(0xFF30B158) to Color(0xFF00606E),
    Color(0xFF4A4A52) to Color(0xFF17171B),
)
private val kinds = listOf("Identity", "Vehicle", "Health", "Other")
private val CARD = 184.dp
private val PEEK = 64.dp

/** All but the last four characters hidden. */
private fun mask(number: String): String {
    var keep = 4
    return number.reversed().map { c -> if (!c.isLetterOrDigit()) c else if (keep-- > 0) c else '•' }.reversed().joinToString("")
}

@Composable
private fun CardFace(card: Card, modifier: Modifier, onClick: () -> Unit) {
    val (a, b) = faces[card.color.toInt().mod(faces.size)]
    val shape = RoundedCornerShape(20.dp)
    var shown by remember(card.id) { mutableStateOf(false) }
    val number = remember(card.number) { if (card.number.isEmpty()) "" else Keys.unseal(card.number) }
    Box(
        modifier.fillMaxWidth().height(CARD).shadow(10.dp, shape).clip(shape)
            .background(Brush.linearGradient(listOf(a, b))).clickable(onClick = onClick),
    ) {
        Box(Modifier.align(Alignment.TopEnd).offset(x = 90.dp, y = (-130).dp).size(260.dp).clip(CircleShape).background(Color.White.copy(alpha = .08f)))
        Column(Modifier.padding(18.dp)) {
            T(card.kind.uppercase(), 10, 600, Color.White.copy(alpha = .8f))
            T(card.name, 19, 700, Color.White, lines = 1)
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                when {
                    number == null -> T("Enter the number again", 13, 600, Color.White)
                    number.isNotEmpty() -> T(if (shown) number else mask(number), 17, 600, Color.White, FontFamily.Monospace, lines = 1)
                }
                val line = listOf(card.holder, card.expiry).filter { it.isNotBlank() }.joinToString(" · ")
                T(line.uppercase(), 10, 600, Color.White.copy(alpha = .85f), lines = 1)
            }
            if (!number.isNullOrEmpty()) {
                Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = .2f)).clickable { shown = !shown }.padding(horizontal = 14.dp, vertical = 7.dp)) {
                    T(if (shown) "Hide" else "Show", 12, 700, Color.White)
                }
            }
        }
    }
}

/** Kept off the clipboard preview, since it is an ID number. */
private fun copy(context: Context, value: String) {
    val clip = ClipData.newPlainText("Card number", value)
    clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

/** Cards overlapping like a wallet. Tapping one brings it to the top with its details. */
@Composable
fun CardWallet(m: MainViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val cards = m.life.cards
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = cards.firstOrNull { it.id == open }

    if (cards.isEmpty()) Empty("Your Aadhaar, licence, insurance and other cards, ready to show.")
    else {
        val height by animateDpAsState(if (selected != null) CARD else CARD + PEEK * (cards.size - 1), label = "wallet")
        Box(Modifier.fillMaxWidth().height(height)) {
            cards.forEachIndexed { i, card ->
                val chosen = card.id == open
                val top by animateDpAsState(if (selected == null) PEEK * i else 0.dp, label = "card")
                val seen by animateFloatAsState(if (selected == null || chosen) 1f else 0f, label = "fade")
                // A hidden card must not take taps meant for the open one.
                if (seen > 0f) {
                    CardFace(card, Modifier.zIndex(if (chosen) 100f else i.toFloat()).offset(y = top).alpha(seen)) {
                        open = if (chosen) null else card.id
                    }
                }
            }
        }
    }
    if (selected != null) {
        val number = remember(selected.number) { Keys.unseal(selected.number).orEmpty() }
        Panel(Modifier.padding(top = 12.dp)) {
            Leader("Name on card", selected.holder.ifBlank { "Not set" })
            Leader("Valid until", selected.expiry.ifBlank { "Not set" })
            listOf("Front photo" to selected.front, "Back photo" to selected.back).forEach { (label, id) ->
                val photo = m.life.documents.firstOrNull { it.id == id }
                if (photo == null) Leader(label, "Not added")
                else Leader(label, if (photo.driveId != null) "Open" else "Open · not in Drive yet") { m.openDocument(photo) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = number.isNotEmpty(), onClick = {
                    copy(context, number)
                    Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
                }) { T("Copy number", 12, 700) }
                OutlinedButton(onClick = { m.shareCard(selected) }) { T("Share", 12, 700) }
                OutlinedButton(onClick = { m.sheet = Sheet.SavedCard(selected) }) { T("Edit", 12, 700) }
            }
        }
    }
    Button(onClick = { m.sheet = Sheet.SavedCard(null) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        T("Add a card", 14, 700, p.onAccent)
    }
}

@Composable
fun CardForm(m: MainViewModel, card: Card?) {
    val p = LocalPalette.current
    val old = remember(card?.id) { card?.number?.let { if (it.isEmpty()) "" else Keys.unseal(it) } ?: "" }
    var name by remember(card?.id) { mutableStateOf(card?.name ?: "") }
    var kind by remember(card?.id) { mutableStateOf(card?.kind ?: kinds.first()) }
    var number by remember(card?.id) { mutableStateOf(old) }
    var holder by remember(card?.id) { mutableStateOf(card?.holder ?: m.name) }
    var expiry by remember(card?.id) { mutableStateOf(card?.expiry ?: "") }
    var color by remember(card?.id) { mutableStateOf(card?.color?.toInt() ?: m.life.cards.size.mod(faces.size)) }
    var front by remember(card?.id) { mutableStateOf<Uri?>(null) }
    var back by remember(card?.id) { mutableStateOf<Uri?>(null) }
    var sure by remember(card?.id) { mutableStateOf(false) }
    val pickFront = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> front = uri } }
    val pickBack = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> back = uri } }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    Title(if (card == null) "Add a card" else "Edit card")
    Field(name, "Name, e.g. Aadhaar card") { name = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        kinds.forEach { FilterChip(kind == it, { kind = it }, { T(it, 12) }) }
    }
    Field(number, "Card number (optional)") { number = it }
    Field(holder, "Name on card") { holder = it }
    Field(expiry, "Valid until (optional)") { expiry = it }
    Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        faces.forEachIndexed { i, (a, b) ->
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(a, b)))
                    .border(2.dp, if (color == i) p.text else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable { color = i },
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { pickFront.launch(images) }, modifier = Modifier.weight(1f)) {
            T(if (front != null) "Front chosen" else if (card?.front != null) "Change front" else "+ Front photo", 12, 700)
        }
        OutlinedButton(onClick = { pickBack.launch(images) }, modifier = Modifier.weight(1f)) {
            T(if (back != null) "Back chosen" else if (card?.back != null) "Change back" else "+ Back photo", 12, 700)
        }
    }
    T("The number is encrypted and only this phone can read it. Photos go to your Google Drive.", 12, color = p.sub)
    Button(enabled = name.isNotBlank() && !m.busy, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), onClick = {
        // A number sealed on another phone is kept unless a new one is typed.
        val sealed = when {
            number.isNotBlank() -> Keys.seal(number)
            old == null -> card?.number ?: ""
            else -> ""
        }
        m.saveCard(Card(card?.id ?: 0, name, kind, holder, sealed, expiry, color.toLong(), card?.front, card?.back), front, back)
    }) { T("Save card", 14, 700, p.onAccent) }
    if (card != null) TextButton(onClick = { if (sure) m.deleteCard(card) else sure = true }) {
        T(if (sure) "Tap again to delete the card and its photos" else "Delete card", 13, color = p.accent)
    }
}
