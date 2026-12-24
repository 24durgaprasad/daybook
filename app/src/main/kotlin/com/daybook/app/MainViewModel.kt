package com.daybook.app

import com.daybook.app.platform.Payments
import com.daybook.app.platform.Widgets
import android.content.ClipData
import uniffi.daybook_core.Card
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.daybook.app.platform.Drive
import com.google.android.gms.auth.api.identity.Identity
import uniffi.daybook_core.Document
import uniffi.daybook_core.Habit
import uniffi.daybook_core.HabitPost
import uniffi.daybook_core.Memo
import uniffi.daybook_core.Life
import uniffi.daybook_core.Subscription
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daybook.app.platform.Alarms
import com.daybook.app.platform.Filer
import com.daybook.app.platform.Cloud
import com.daybook.app.platform.PhoneCalendar
import com.daybook.app.platform.PhoneEvent
import com.daybook.app.platform.Photo
import com.daybook.app.platform.Steps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.daybook_core.Entry
import uniffi.daybook_core.Note
import uniffi.daybook_core.Snapshot

/** What is open on top of the current tab. */
sealed interface Sheet {
    data object Capture : Sheet
    data object Settings : Sheet
    data object Me : Sheet
    data object Expense : Sheet
    data object Income : Sheet
    data object Balance : Sheet
    data class Today(val card: String) : Sheet
    data class Spending(val category: String, val from: Long, val to: Long, val period: String) : Sheet
    data class NewEvent(val at: Long) : Sheet
    data object CardEdit : Sheet
    data class Recurring(val item: Subscription?) : Sheet
    data class HabitEdit(val habit: Habit?) : Sheet
    /** Sharing a day of a habit: today when `day` is 0. */
    data class CheckIn(val habitId: Long, val day: Long = 0) : Sheet
    data class DocumentView(val doc: Document) : Sheet
    data object Widgets : Sheet
    data class CardView(val id: Long) : Sheet
    data class SavedCard(val card: Card?) : Sheet
    data object Search : Sheet
    data class Edit(val entry: Entry) : Sheet
    data class Review(val note: Note) : Sheet
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val core = app.core
    var data by mutableStateOf<Snapshot>(core.snapshot(clock()))
        private set
    var life by mutableStateOf<Life>(core.life(clock()))
        private set
    /** Google's consent screen, when Drive needs your permission. */
    var driveConsent by mutableStateOf<PendingIntent?>(null)
    private var afterConsent: (suspend (String) -> Unit)? = null
    var name by mutableStateOf(core.profile().name)
        private set
    /** A small square JPEG kept with the journal, so it is backed up with it. */
    var photo by mutableStateOf(core.setting("profile_photo"))
        private set

    fun rename(value: String) {
        core.saveProfile(core.profile().copy(name = value.trim()))
        changed()
    }

    fun choosePhoto(uri: Uri?) {
        viewModelScope.launch {
            io { uri?.let { Photo.encode(getApplication<Application>(), it) } ?: "" }
                .onSuccess { core.setSetting("profile_photo", it); changed() }
                .onFailure { toast("Could not use that picture") }
        }
    }

    /** Set by the widget's Speak button: start recording as the note sheet opens. */
    var speakNow = false
    var phoneEvents by mutableStateOf<List<PhoneEvent>>(emptyList())
        private set
    var tab by mutableStateOf(0)
    var locked by mutableStateOf(false)
    var leftAt = -60_000L
    var sheet by mutableStateOf<Sheet?>(null)
    /** Whether the notes are showing in place of the tabs. */
    var notes by mutableStateOf(false)
    /** The note open in the full-screen editor. An id of 0 is a new one. */
    var memo by mutableStateOf<Memo?>(null)
    var signedIn by mutableStateOf(Cloud.token(app) != null)
        private set
    var busy by mutableStateOf(false)
        private set
    var authError by mutableStateOf("")
    /** Set when both this phone and the cloud hold data, and only you can say which wins. */
    var cloudCopy by mutableStateOf<String?>(null)
        private set
    private var upload: Job? = null

    var theme by mutableStateOf(core.setting("theme") ?: "system")
        private set

    var style by mutableStateOf(core.setting("style") ?: "pockets")
        private set

    fun chooseStyle(value: String) {
        core.setSetting("style", value)
        style = value
        scheduleUpload()
    }

    fun chooseTheme(value: String) {
        core.setSetting("theme", value)
        theme = value
    }

    fun refresh() {
        data = core.snapshot(clock())
        life = core.life(clock())
        name = core.profile().name
        photo = core.setting("profile_photo")
        phoneEvents = PhoneCalendar.upcoming(getApplication())
        viewModelScope.launch(Dispatchers.IO) { runCatching { Widgets.refresh(getApplication()) } }
    }

    /** Called whenever the app comes to the front. */
    fun resume() {
        Payments.reconnect(getApplication())
        dropDocuments(core.purgeMemos(clock()))
        signedIn = Cloud.token(getApplication()) != null
        refresh()
        if (signedIn && !Cloud.synced(getApplication())) viewModelScope.launch { reconcile() }
        else scheduleUpload()
        // Files added while offline go up quietly, only if Drive is already allowed.
        if (signedIn && life.documents.any { it.driveId == null }) viewModelScope.launch { uploadQuietly() }
        Steps.sample(getApplication()) { refresh() }
        viewModelScope.launch(Dispatchers.IO) { runCatching { Widgets.publishPreviews(getApplication()) } }
        processPending()
    }

    fun processPending() {
        viewModelScope.launch {
            runCatching { Filer.run(getApplication()) }
            refresh()
            scheduleUpload()
        }
    }

    fun changed() {
        refresh()
        Alarms.sync(getApplication())
        scheduleUpload()
    }

    fun toggleHabit(id: Long) {
        core.toggleHabit(id, clock())
        changed()
    }

    /** A tap on a habit's tick. Habits that ask for a photo open the check-in first. */
    fun tick(h: Habit) {
        if (h.photo && !h.doneToday) sheet = Sheet.CheckIn(h.id) else toggleHabit(h.id)
    }

    /** Files that belong to a card, an expense, a check-in or a note, so they are not listed as loose. */
    val attached: Set<Long> get() = attachedIn(life)

    private fun attachedIn(l: Life): Set<Long> = buildSet {
        l.cards.forEach { addAll(listOfNotNull(it.front, it.back)) }
        l.posts.forEach { p -> p.photo?.let { add(it) } }
        l.memos.forEach { addAll(it.images) }
        l.documents.forEach { if (it.entryId != null) add(it.id) }
    }

    /** Deletes files from the phone and Drive, except any that something still uses. */
    fun dropDocuments(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val now = core.life(clock())
        val used = attachedIn(now)
        val gone = now.documents.filter { it.id in ids && it.id !in used }
        gone.forEach { Drive.forgetLocal(getApplication(), it); core.deleteDocument(it.id) }
        removeFromDrive(gone.mapNotNull { it.driveId })
    }

    /** Shares a day. A newly picked photo is copied in and replaces `post.photo`; the old one is deleted. */
    fun savePost(post: HabitPost, newPhoto: Uri?) {
        viewModelScope.launch {
            busy = true
            val day = if (post.day == 0L) java.time.LocalDate.now().toEpochDay() else post.day
            val old = life.posts.firstOrNull { it.habitId == post.habitId && it.day == day }?.photo
            io {
                val photo = newPhoto?.let { Drive.keep(getApplication(), it, null, "Check-in") } ?: post.photo
                core.savePost(post.copy(photo = photo), clock())
            }.onSuccess {
                dropDocuments(listOfNotNull(old))
                sheet = null
                changed()
                if (newPhoto != null) uploadQuietly()
            }.onFailure { toast(it.message ?: "Could not save the check-in") }
            busy = false
        }
    }

    fun deletePost(post: HabitPost) {
        core.deletePost(post.habitId, post.day)
        dropDocuments(listOfNotNull(post.photo))
        changed()
    }

    fun deleteHabit(id: Long) {
        val photos = life.posts.filter { it.habitId == id }.mapNotNull { it.photo }
        core.deleteHabit(id)
        dropDocuments(photos)
        sheet = null
        changed()
    }

    fun newMemo(checklist: Boolean = false, label: String? = null, images: List<Long> = emptyList(), body: String = "") {
        memo = Memo(
            id = 0, title = "", body = body, checklist = checklist, items = emptyList(), color = 0, pinned = false, archived = false,
            trashedAt = null, labels = listOfNotNull(label), images = images, remindAt = null, created = 0, edited = 0,
        )
    }

    /** Stores the note without refreshing the app, for saving while typing. Returns its id, or 0 if it was empty. */
    fun keepMemo(memo: Memo): Long = core.saveMemo(memo, clock())

    /** Stores notes and refreshes everything that shows them, including reminders. */
    fun saveMemos(memos: List<Memo>) {
        memos.forEach { core.saveMemo(it, clock()) }
        changed()
    }

    /** Removes notes and their pictures for good. */
    fun deleteMemos(memos: List<Memo>) {
        memos.forEach { core.deleteMemo(it.id) }
        dropDocuments(memos.flatMap { it.images })
        changed()
    }

    /** Copies a picture in for a note and hands back its document id. */
    fun addPicture(uri: Uri, onAdded: (Long) -> Unit) {
        viewModelScope.launch {
            io { Drive.keep(getApplication(), uri, null, "Note picture") }
                .onSuccess { onAdded(it); refresh(); uploadQuietly() }
                .onFailure { toast(it.message ?: "Could not add that picture") }
        }
    }

    /** A Drive token only if Drive is already connected. Never shows Google's screen. */
    private suspend fun quietToken(): String? =
        runCatching { Drive.authorize(getApplication()) }.getOrNull()?.takeUnless { it.hasResolution() }?.accessToken

    /** The file to preview, or null when it is only in a Drive this phone is not connected to. */
    suspend fun previewFile(d: Document): java.io.File? {
        val app = getApplication<Application>()
        Drive.local(app, d)?.let { return it }
        if (d.driveId == null) return null
        val token = quietToken() ?: return null
        return io { Drive.fetch(app, token, d) }.getOrNull()
    }

    /** Copies a file into the phone's Downloads folder, where other apps can open it. */
    fun download(d: Document) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val file = previewFile(d) ?: return@launch toast("This file is not on this phone")
            val saved = io {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, d.name)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, Drive.mime(d))
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = app.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw java.io.IOException("Downloads is not available")
                try {
                    val out = app.contentResolver.openOutputStream(uri) ?: throw java.io.IOException("Could not write the file")
                    out.use { to -> file.inputStream().use { it.copyTo(to) } }
                    values.clear()
                    values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                    app.contentResolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    app.contentResolver.delete(uri, null, null)
                    throw e
                }
            }
            toast(if (saved.isSuccess) "Saved to Downloads" else "Could not save the file")
        }
    }

    /** Asks for Drive, because the person tapped a button to get this file back. */
    fun getFromDrive(d: Document) = withDrive { token -> io { Drive.fetch(getApplication(), token, d) }.getOrThrow() }

    private suspend fun uploadQuietly() {
        val app = getApplication<Application>()
        val token = quietToken() ?: return
        if ((io { Drive.uploadPending(app, token) }.getOrNull() ?: 0) > 0) changed()
    }

    /** Runs the action with a Drive token, asking for permission first if needed. */
    private fun withDrive(action: suspend (String) -> Unit) {
        viewModelScope.launch {
            busy = true
            runCatching { Drive.authorize(getApplication()) }
                .onSuccess { result ->
                    if (result.hasResolution()) {
                        afterConsent = action
                        driveConsent = result.pendingIntent
                    } else result.accessToken?.let { run(action, it) }
                }
                .onFailure { toast("Google Drive: ${it.message}") }
            busy = false
        }
    }

    private suspend fun run(action: suspend (String) -> Unit, token: String) {
        runCatching { action(token) }.onFailure { toast(it.message ?: "Google Drive did not respond") }
        changed()
    }

    fun consentResult(intent: Intent?) {
        val action = afterConsent ?: return
        afterConsent = null
        val token = runCatching {
            Identity.getAuthorizationClient(getApplication<Application>()).getAuthorizationResultFromIntent(intent).accessToken
        }
        val value = token.getOrNull()
        if (value == null) toast("Google Drive was not connected" + (token.exceptionOrNull()?.message?.let { ": $it" } ?: ""))
        else viewModelScope.launch { run(action, value) }
    }

    fun connectDrive() = withDrive { token ->
        val sent = io { Drive.uploadPending(getApplication(), token) }.getOrThrow()
        toast(if (sent == 1) "1 file saved to Drive" else "$sent files saved to Drive")
    }

    fun addDocument(uri: Uri, entryId: Long?) {
        viewModelScope.launch {
            io { Drive.keep(getApplication(), uri, entryId) }
                .onSuccess { changed(); uploadQuietly() }
                .onFailure { toast(it.message ?: "Could not read that file") }
        }
    }

    /** Stores the card, copying in any newly picked files, which then go to Drive. */
    fun saveCard(card: Card, front: Uri?, back: Uri?) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            busy = true
            io {
                val added = mutableListOf<Long>()
                fun keep(uri: Uri, side: String) = Drive.keep(app, uri, null, "${card.name} $side").also { added += it }
                try {
                    var saved = card
                    front?.let { saved = saved.copy(front = keep(it, "front")) }
                    back?.let { saved = saved.copy(back = keep(it, "back")) }
                    core.saveCard(saved)
                } catch (e: Exception) {
                    // One side failed, so the other is not left behind as a loose file.
                    core.life(clock()).documents.filter { it.id in added }.forEach { Drive.forgetLocal(app, it); core.deleteDocument(it.id) }
                    throw e
                }
            }.onSuccess {
                sheet = null
                changed()
                if (front != null || back != null) uploadQuietly()
            }.onFailure { toast(it.message ?: "Could not save the card") }
            busy = false
        }
    }

    fun deleteCard(card: Card) {
        val photos = life.documents.filter { it.id == card.front || it.id == card.back }
        fun forget() {
            photos.forEach { d ->
                Drive.forgetLocal(getApplication(), d)
                core.deleteDocument(d.id)
            }
            core.deleteCard(card.id)
            sheet = null
            changed()
        }
        val uploaded = photos.mapNotNull { it.driveId }
        forget()
        removeFromDrive(uploaded)
    }

    /** Clears Drive copies if connected; otherwise says they are still there. */
    private fun removeFromDrive(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val token = quietToken()
            val gone = token != null && io { ids.forEach { Drive.delete(token, it) } }.isSuccess
            if (!gone) toast("Deleted here. A copy is still in your Google Drive.")
        }
    }

    /** Sends a card's files to another app. */
    fun shareCard(card: Card) {
        val app = getApplication<Application>()
        val docs = listOfNotNull(card.front, card.back).mapNotNull { id -> life.documents.firstOrNull { it.id == id } }
        if (docs.isEmpty()) return toast("This card has no files yet")
        val types = docs.map { Drive.mime(it) }.distinct()
        val type = types.singleOrNull() ?: if (types.all { it.startsWith("image/") }) "image/*" else "*/*"
        fun send(files: List<java.io.File>) {
            val uris = ArrayList(files.map { FileProvider.getUriForFile(app, "${app.packageName}.files", it) })
            // Many apps take a single file only through the plain send.
            val share = (if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
            else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris))
                .setType(type).putExtra(Intent.EXTRA_MIME_TYPES, types.toTypedArray())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            share.clipData = ClipData.newRawUri("", uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            app.startActivity(Intent.createChooser(share, "Share ${card.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        val local = docs.mapNotNull { Drive.local(app, it) }
        if (local.size == docs.size) send(local)
        else withDrive { token -> send(io { docs.map { Drive.fetch(app, token, it) } }.getOrThrow()) }
    }

    fun openDocument(d: Document) {
        val app = getApplication<Application>()
        fun view(file: java.io.File) {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, Drive.mime(d))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            runCatching { app.startActivity(intent) }.onFailure { toast("No app on this phone opens that file") }
        }
        val local = Drive.local(app, d)
        if (local != null) view(local)
        else withDrive { token -> view(io { Drive.fetch(app, token, d) }.getOrThrow()) }
    }

    fun deleteDocument(d: Document) {
        fun forget() {
            Drive.forgetLocal(getApplication(), d)
            core.deleteDocument(d.id)
            sheet = null
            changed()
        }
        forget()
        removeFromDrive(listOfNotNull(d.driveId))
    }

    private fun toast(text: String) = Toast.makeText(getApplication<Application>(), text, Toast.LENGTH_LONG).show()

    private suspend fun <T> io(block: () -> T): Result<T> = withContext(Dispatchers.IO) { runCatching(block) }

    private fun why(e: Throwable) = (e as? Cloud.Refused)?.message ?: "Cannot reach the server. Check your connection."

    fun signIn(email: String, password: String, create: Boolean) {
        val app = getApplication<Application>()
        busy = true
        authError = ""
        viewModelScope.launch {
            io { Cloud.signIn(app, email, password, create) }
                .onSuccess { reconcile(); signedIn = true; processPending() }
                .onFailure { authError = why(it) }
            busy = false
        }
    }

    /** First contact after signing in: never overwrite data without asking. */
    private suspend fun reconcile() {
        val app = getApplication<Application>()
        io { Cloud.download(app) }
            .onSuccess { cloud ->
                when {
                    cloud == null -> { Cloud.setSynced(app, true); scheduleUpload() }
                    core.isEmpty() -> restore(cloud)
                    cloud == core.exportJson() -> Cloud.setSynced(app, true)
                    else -> cloudCopy = cloud
                }
            }
            .onFailure { toast(why(it)) }
    }

    private fun restore(backup: String) {
        runCatching { core.importJson(backup) }
            .onSuccess {
                Cloud.setSynced(getApplication(), true)
                theme = core.setting("theme") ?: "system"
                style = core.setting("style") ?: "pockets"
                refresh()
                Alarms.sync(getApplication())
            }
            .onFailure { toast("The cloud copy could not be read") }
    }

    fun resolveConflict(useCloud: Boolean) {
        val cloud = cloudCopy ?: return
        cloudCopy = null
        if (useCloud) restore(cloud) else { Cloud.setSynced(getApplication(), true); scheduleUpload() }
    }

    /** Uploads a few seconds after the last change. */
    private fun scheduleUpload() {
        val app = getApplication<Application>()
        if (!Cloud.synced(app)) return
        upload?.cancel()
        upload = viewModelScope.launch {
            delay(4_000)
            io { Cloud.upload(app, core.exportJson()) }
            signedIn = Cloud.token(app) != null
        }
    }

    /** Signs out only once the cloud has everything, then clears this phone. */
    fun signOut() {
        val app = getApplication<Application>()
        upload?.cancel()
        viewModelScope.launch {
            io { if (Cloud.synced(app)) Cloud.upload(app, core.exportJson()) else error("not synced"); Cloud.signOut(app) }
                .onSuccess {
                    core.importJson("""{"version":1,"notes":[],"entries":[],"walks":[],"settings":[]}""")
                    Steps.forget(app)
                    Drive.folder(app).deleteRecursively()
                    java.io.File(app.cacheDir, "open").deleteRecursively()
                    theme = "system"
                    style = "pockets"
                    sheet = null
                    memo = null
                    notes = false
                    signedIn = false
                    changed()
                }
                .onFailure { toast("Could not back up, so you are still signed in") }
        }
    }

    fun deleteAccount() {
        val app = getApplication<Application>()
        upload?.cancel()
        viewModelScope.launch {
            io { Cloud.deleteAccount(app) }
                .onSuccess { sheet = null; signedIn = false; toast("Account deleted. This phone keeps its data.") }
                .onFailure { toast(why(it)) }
        }
    }

    fun capture(text: String, source: String = "typed") {
        if (text.isBlank()) return
        val result = core.capture(text.trim(), source, clock())
        changed()
        val app = getApplication<Application>()
        val message = when {
            !result.needsAi -> "Filed"
            else -> "Saved. Sorting it now…"
        }
        Toast.makeText(app, message, Toast.LENGTH_LONG).show()
        if (result.needsAi) processPending()
    }

    fun captureAudio(path: String) {
        core.captureAudio(path, clock())
        refresh()
        processPending()
    }
}
