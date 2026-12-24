package com.daybook.app.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.daybook.app.MainViewModel
import com.daybook.app.Sheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.daybook_core.Document
import uniffi.daybook_core.HabitPost
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

private class Shot(val size: Int, val image: Bitmap)

/** Recently shown pictures, up to an eighth of the app's memory. */
private val shots = object : LruCache<String, Shot>((Runtime.getRuntime().maxMemory() / 8192).toInt()) {
    override fun sizeOf(key: String, value: Shot) = value.image.allocationByteCount / 1024 + 1
}

/** The database can give a deleted file's id to a new one, so the id alone is not enough. */
private fun shotKey(d: Document) = "${d.id}-${d.added}-${d.size}"

/** Shrinks the shorter side to `size`. ImageDecoder also applies the camera's rotation. */
private fun shrunk(source: ImageDecoder.Source, size: Int): Bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    val (w, h) = info.size.width to info.size.height
    val scale = minOf(size.toFloat() / minOf(w, h), size * 3f / maxOf(w, h))
    if (scale < 1) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
}

/** The picture kept as document `id`, or a small icon while it loads or if it is not on this phone. */
@Composable
fun DocPicture(m: MainViewModel, id: Long, modifier: Modifier, size: Int = 480, scale: ContentScale = ContentScale.Crop) {
    val d = m.life.documents.firstOrNull { it.id == id }
    val name = d?.let(::shotKey)
    key(name, size) {
        val image by produceState(name?.let { shots.get(it) }?.image, name) {
            if (d == null || name == null || (shots.get(name)?.size ?: 0) >= size) return@produceState
            val file = m.previewFile(d) ?: return@produceState
            withContext(Dispatchers.IO) { runCatching { shrunk(ImageDecoder.createSource(file), size) }.getOrNull() }?.let {
                shots.put(name, Shot(size, it))
                value = it
            }
        }
        Shown(image, modifier, scale)
    }
}

@Composable
private fun Shown(image: Bitmap?, modifier: Modifier, scale: ContentScale) {
    val p = LocalPalette.current
    if (image != null) Image(image.asImageBitmap(), null, modifier.clipToBounds(), contentScale = scale)
    else Box(modifier.background(p.line), Alignment.Center) { Icon(Icons.Image, null, Modifier.size(20.dp), p.sub) }
}

/** A photo that was just taken or picked and is not saved yet. */
@Composable
private fun NewPicture(uri: Uri, modifier: Modifier) {
    val context = LocalContext.current
    key(uri) {
        val image by produceState<Bitmap?>(null) {
            value = withContext(Dispatchers.IO) { runCatching { shrunk(ImageDecoder.createSource(context.contentResolver, uri), LARGE) }.getOrNull() }
        }
        Shown(image, modifier, ContentScale.Fit)
    }
}

private const val LARGE = 900
private val statuses = listOf("Nailed it", "Good", "Okay", "Tough day")

private fun today() = LocalDate.now().toEpochDay()

private fun dayName(d: Long): String {
    val date = LocalDate.ofEpochDay(d)
    val start = date.atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
    return if (date.year == LocalDate.now().year) day(start) else at("d MMM yyyy", start)
}

private fun words(post: HabitPost) = listOf(post.status, post.caption).filter { it.isNotBlank() }.joinToString(" · ")

@Composable
private fun Modifier.tap(onClick: () -> Unit) = if (LocalPalette.current.style == Style.POCKETS) press(onClick) else clickable(onClick = onClick)

/** The shared photo, or its words when there is none. */
@Composable
private fun PostSquare(m: MainViewModel, post: HabitPost) {
    val p = LocalPalette.current
    val shape = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
    val photo = post.photo
    if (photo != null) DocPicture(m, photo, shape, 360)
    else Column(shape.background(p.selected).padding(10.dp), Arrangement.Center) {
        if (words(post).isEmpty()) Icon(Icons.Check, null, Modifier.size(22.dp).align(Alignment.CenterHorizontally), p.text)
        if (post.status.isNotBlank()) T(post.status, 13, 700, lines = 2)
        if (post.caption.isNotBlank()) T(post.caption, 12, lines = 3)
    }
}

/** What was shared today, small enough to sit under a habit's name. */
@Composable
fun TodayPost(m: MainViewModel, habitId: Long) {
    val now = today()
    val post = m.life.posts.firstOrNull { it.habitId == habitId && it.day == now } ?: return
    val text = post.status.ifBlank { post.caption }
    if (post.photo == null && text.isBlank()) return
    Row(
        Modifier.semantics { contentDescription = "Today's check-in" }.tap { m.sheet = Sheet.CheckIn(habitId, now) }.padding(vertical = 5.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        post.photo?.let { DocPicture(m, it, Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)), 120) }
        if (text.isNotBlank()) T(text, 12, 600, lines = 1)
    }
}

/** The latest check-ins of every habit, side by side. */
@Composable
fun RecentCheckIns(m: MainViewModel) {
    val p = LocalPalette.current
    val names = m.life.habits.associate { it.id to it.name }
    val posts = m.life.posts.filter { it.habitId in names }.take(12)
    if (posts.isEmpty()) return
    Section("Recent check-ins")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        posts.forEach { post ->
            key(post.habitId, post.day) {
                Column(Modifier.width(132.dp).tap { m.sheet = Sheet.CheckIn(post.habitId, post.day) }) {
                    PostSquare(m, post)
                    T(names.getValue(post.habitId), 14, 600, lines = 1, modifier = Modifier.padding(top = 6.dp))
                    if (post.photo != null && words(post).isNotEmpty()) T(words(post), 12, lines = 1)
                    T(dayName(post.day), 12, color = p.sub, lines = 1)
                }
            }
        }
    }
}

/** Every day shared for one habit, newest first, three to a row. */
@Composable
fun CheckInHistory(m: MainViewModel, habitId: Long) {
    val p = LocalPalette.current
    val posts = m.life.posts.filter { it.habitId == habitId }
    if (posts.isEmpty()) return
    var shown by rememberSaveable(habitId) { mutableStateOf(9) }
    Section("Check-ins")
    posts.take(shown).chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
            row.forEach { post ->
                key(post.day) {
                    Column(Modifier.weight(1f).tap { m.sheet = Sheet.CheckIn(habitId, post.day) }) {
                        PostSquare(m, post)
                        T(dayName(post.day), 11, color = p.sub, lines = 1, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (posts.size > shown) TextButton(onClick = { shown += 18 }) { T("Show more", 13, 700, p.accent) }
}

/** The switch that makes a habit ask for a photo. */
@Composable
fun PhotoSwitch(on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        T("Daily photo check-in", 15, 600)
        T("Add a photo, a caption or how it went when you tick it. Only you see them.", 12, color = LocalPalette.current.sub)
    }
    OnOff(on, null)
}

@Composable
private fun PhotoButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)) {
        val p = LocalPalette.current
        Icon(icon, null, Modifier.size(17.dp), p.text)
        T(label, 12, 700, p.text, lines = 1, modifier = Modifier.padding(start = 7.dp))
    }

/** Sharing a day of a habit, or changing what was shared. A `day` of 0 is today. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CheckInForm(m: MainViewModel, habitId: Long, day: Long) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val h = m.life.habits.firstOrNull { it.id == habitId } ?: return Empty("This habit is no longer here.")
    val shownDay = rememberSaveable(habitId, day) { if (day == 0L) today() else day }
    val post = m.life.posts.firstOrNull { it.habitId == habitId && it.day == shownDay }
    // Saveable, because the camera can make Android restart the screen.
    var kept by rememberSaveable(habitId, day) { mutableStateOf(post?.photo) }
    var fresh by rememberSaveable(habitId, day) { mutableStateOf<Uri?>(null) }
    var shooting by rememberSaveable(habitId, day) { mutableStateOf<Uri?>(null) }
    var caption by rememberSaveable(habitId, day) { mutableStateOf(post?.caption ?: "") }
    var chip by rememberSaveable(habitId, day) { mutableStateOf(post?.status?.takeIf { it in statuses } ?: "") }
    var custom by rememberSaveable(habitId, day) { mutableStateOf(post?.status?.takeIf { it !in statuses } ?: "") }
    var sure by remember(habitId, day) { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (it) fresh = shooting }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> fresh = uri } }
    val folder = File(context.cacheDir, "open")
    LaunchedEffect(Unit) {
        // Camera shots are copied when saved, so old ones here are leftovers.
        val using = listOfNotNull(fresh, shooting).map { it.lastPathSegment }
        withContext(Dispatchers.IO) {
            folder.listFiles { f -> f.name.startsWith("checkin-") && f.name !in using && f.lastModified() < System.currentTimeMillis() - 3_600_000 }
                ?.forEach { it.delete() }
        }
    }

    fun shoot() {
        runCatching {
            folder.mkdirs()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, "checkin-${System.currentTimeMillis()}.jpg"))
            shooting = uri
            camera.launch(uri)
        }.onFailure { Toast.makeText(context, "Could not open a camera app", Toast.LENGTH_SHORT).show() }
    }

    fun tickOnly() {
        if (!h.doneToday) m.toggleHabit(habitId)
        m.sheet = null
    }

    fun save() {
        val status = custom.trim().ifEmpty { chip }
        val target = post?.day ?: day
        if (fresh != null || kept != null || caption.isNotBlank() || status.isNotEmpty()) {
            m.savePost(HabitPost(habitId, target, kept, caption, status, post?.at ?: 0), fresh)
            return
        }
        // Nothing to keep: only the tick matters.
        post?.let { m.deletePost(it) }
        if (target == 0L || target == today()) tickOnly() else m.sheet = null
    }

    Title(h.name)
    T("${dayName(shownDay)} · everything here is optional", 13, color = p.sub, modifier = Modifier.padding(bottom = 12.dp))
    val picture = fresh
    val old = kept
    val has = picture != null || old != null
    if (has) Box(Modifier.fillMaxWidth().padding(bottom = 8.dp).semantics { contentDescription = "Your photo" }) {
        val frame = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(20.dp)).background(p.line)
        if (picture != null) NewPicture(picture, frame) else if (old != null) DocPicture(m, old, frame, LARGE, ContentScale.Fit)
        Box(
            Modifier.align(Alignment.TopEnd).padding(8.dp).size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = .55f))
                .clickable { fresh = null; kept = null },
            Alignment.Center,
        ) { Icon(Icons.X, "Remove photo", Modifier.size(19.dp), Color.White) }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
        PhotoButton(Icons.Camera, if (has) "Take again" else "Take photo", Modifier.weight(1f)) { shoot() }
        PhotoButton(Icons.Image, if (has) "Choose other" else "Choose photo", Modifier.weight(1f)) {
            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
    Field(caption, "Caption", lines = 2) { caption = it }
    T("How did it go?", 13, 600, modifier = Modifier.padding(top = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        statuses.forEach { s -> FilterChip(chip == s, { chip = if (chip == s) "" else s; custom = "" }, { T(s, 12) }) }
    }
    Field(custom, "Or in your own words") { custom = it; if (it.isNotBlank()) chip = "" }
    Button(onClick = { save() }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), enabled = !m.busy) { T("Save", 14, 700, p.onAccent) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        if (post != null) TextButton(enabled = !m.busy, onClick = { if (sure) { m.sheet = null; m.deletePost(post) } else sure = true }) {
            T(if (sure) "Tap again to delete" else "Delete check-in", 13, 700, p.accent)
        }
        if (shownDay == today() && !h.doneToday) TextButton(enabled = !m.busy, onClick = { tickOnly() }) { T("Just tick it", 13, 700, p.text) }
    }
}
