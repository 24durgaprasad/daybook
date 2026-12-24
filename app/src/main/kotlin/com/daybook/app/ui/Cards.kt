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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import com.daybook.app.platform.Drive
import com.daybook.app.platform.Keys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/** Cards overlapping like a wallet. Tapping one opens its preview. */
@Composable
fun CardWallet(m: MainViewModel) {
    val cards = m.life.cards
    if (cards.isEmpty()) Empty("Your Aadhaar, licence, insurance and other cards, ready to show.")
    else Box(Modifier.fillMaxWidth().height(CARD + PEEK * (cards.size - 1))) {
        cards.forEachIndexed { i, card ->
            CardFace(card, Modifier.offset(y = PEEK * i)) { m.sheet = Sheet.CardView(card.id) }
        }
    }
    Button(onClick = { m.sheet = Sheet.SavedCard(null) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        T("Add a card", 14, 700, LocalPalette.current.onAccent)
    }
}

/** The card's files first, then its details. */
@Composable
fun CardPreview(m: MainViewModel, id: Long) {
    val context = LocalContext.current
    val card = m.life.cards.firstOrNull { it.id == id } ?: return
    val number = remember(card.number) { Keys.unseal(card.number).orEmpty() }
    val files = listOfNotNull(card.front, card.back).mapNotNull { file -> m.life.documents.firstOrNull { it.id == file } }
    Title(card.name)
    files.forEach { Preview(m, it, open = true) }
    if (files.isEmpty()) {
        CardFace(card, Modifier) {}
        Empty("Nothing added yet. Tap Edit to add a photo or file of the front and back.")
    }
    if (number.isNotEmpty()) Leader("Number", number)
    if (card.holder.isNotBlank()) Leader("Name on card", card.holder)
    if (card.expiry.isNotBlank()) Leader("Valid until", card.expiry)
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (number.isNotEmpty()) OutlinedButton(onClick = {
            copy(context, number)
            Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
        }) { T("Copy number", 12, 700) }
        if (files.isNotEmpty()) OutlinedButton(onClick = { m.shareCard(card) }) { T("Share", 12, 700) }
        OutlinedButton(onClick = { m.sheet = Sheet.SavedCard(card) }) { T("Edit", 12, 700) }
    }
}

/** One side of the card: what is there now, and a photo or any file to put there. */
@Composable
private fun SidePick(side: String, picked: Uri?, saved: String?, onPick: (Uri) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(onPick) }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(onPick) }
    val name by produceState<String?>(null, picked) {
        value = picked?.let { withContext(Dispatchers.IO) { runCatching { Drive.displayName(context, it) }.getOrNull() } ?: "File chosen" }
    }
    val tight = PaddingValues(horizontal = 14.dp)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(side, 13, 700)
            T(if (picked != null) name.orEmpty() else saved ?: "Optional", 12, color = p.sub, lines = 2)
        }
        OutlinedButton(onClick = { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentPadding = tight) { T("Photo", 12, 700) }
        OutlinedButton(onClick = { file.launch(arrayOf("*/*")) }, contentPadding = tight) { T("File", 12, 700) }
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
    fun saved(id: Long?) = m.life.documents.firstOrNull { it.id == id }?.name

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
    SidePick("Front", front, saved(card?.front)) { front = it }
    SidePick("Back", back, saved(card?.back)) { back = it }
    T("The number is encrypted and only this phone can read it. Photos and files, up to 25 MB each, are saved on this phone.", 12, color = p.sub, modifier = Modifier.padding(top = 6.dp))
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
        T(if (sure) "Tap again to delete the card and its files" else "Delete card", 13, color = p.accent)
    }
}
