package com.daybook.app.ui

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import com.daybook.app.MainViewModel
import com.daybook.app.clock
import uniffi.daybook_core.Memo
import uniffi.daybook_core.MemoItem

/** Which notes the Notes screen lists. */
sealed interface NoteView {
    data object Notes : NoteView
    data object Reminders : NoteView
    data object Archive : NoteView
    data object Trash : NoteView
    data class Label(val name: String) : NoteView
}

class NoteNews(val text: String, val undo: (() -> Unit)?)

/** What the Notes screen and its editor remember while the app is open, through rotation too. */
class NotesModel : ViewModel() {
    var view by mutableStateOf<NoteView>(NoteView.Notes)
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
    var picked by mutableStateOf(emptySet<Long>())
    var news by mutableStateOf<NoteNews?>(null)
    var draft: NoteDraft? = null

    /** The draft for the note being opened, or the one already open on it. */
    fun draftFor(m: MainViewModel, start: Memo): NoteDraft {
        draft?.takeIf { !it.closed && (it.start === start || (it.id != 0L && it.id == start.id)) }?.let { return it }
        val label = (view as? NoteView.Label)?.name
        val from = when {
            start.id != 0L -> m.freshMemos().firstOrNull { it.id == start.id } ?: start
            label != null && start.labels.isEmpty() -> start.copy(labels = listOf(label))
            else -> start
        }
        return NoteDraft(m, start, from).also { draft = it }
    }

    fun archive(m: MainViewModel, notes: List<Memo>, on: Boolean) {
        m.editMemos(notes) { it.copy(archived = on, pinned = if (on) false else it.pinned) }
        tell(m, notes, if (on) "archived" else "unarchived")
    }

    fun trash(m: MainViewModel, notes: List<Memo>) {
        m.editMemos(notes) { it.copy(trashedAt = clock().now, pinned = false) }
        tell(m, notes, "moved to Trash")
    }

    /** Undo puts back only where the notes were, never their old words. */
    private fun tell(m: MainViewModel, before: List<Memo>, what: String) {
        val was = before.associateBy { it.id }
        news = NoteNews(if (before.size == 1) "Note $what" else "${before.size} notes $what") {
            m.editMemos(before) { n -> was.getValue(n.id).let { n.copy(archived = it.archived, pinned = it.pinned, trashedAt = it.trashedAt) } }
        }
    }

    /** Puts a picture that has just been copied in on its note, even if the editor was closed or reopened meanwhile. */
    fun addImage(m: MainViewModel, to: NoteDraft, doc: Long) {
        val open = if (!to.closed) to else draft?.takeIf { !it.closed && to.id != 0L && it.id == to.id }
        if (open != null) {
            open.images += doc
            open.flush()
            return
        }
        val note = if (to.id == 0L) to.now() else m.freshMemos().firstOrNull { it.id == to.id }
        if (note == null) m.dropDocuments(listOf(doc)) else m.saveMemos(listOf(note.copy(images = note.images + doc)))
    }
}

/** Read from the store, since autosaving does not refresh `life`. */
fun MainViewModel.freshMemos(): List<Memo> = core.life(clock()).memos

/** Changes notes starting from what is stored now, not from what the screen was showing. */
fun MainViewModel.editMemos(notes: List<Memo>, change: (Memo) -> Memo) {
    val ids = notes.map { it.id }.toSet()
    saveMemos(freshMemos().filter { it.id in ids }.map(change))
}

fun MainViewModel.copyMemos(notes: List<Memo>) =
    saveMemos(notes.map { it.copy(id = 0, pinned = false, archived = false, trashedAt = null, remindAt = null) })

/** One row of a checklist. The key follows it through edits and moves. */
data class Line(val key: Long, val value: TextFieldValue, val done: Boolean = false, val indented: Boolean = false) {
    val text get() = value.text
}

private data class Words(val title: TextFieldValue, val body: TextFieldValue, val checklist: Boolean, val lines: List<Line>) {
    fun same(o: Words) = title.text == o.title.text && body.text == o.body.text && checklist == o.checklist &&
        lines.map { Triple(it.text, it.done, it.indented) } == o.lines.map { Triple(it.text, it.done, it.indented) }
}

private fun ending(text: String) = TextFieldValue(text, TextRange(text.length))

/**
 * The note being edited, and the only place its text is changed and saved from. Everything happens on the main
 * thread, so an autosave and a close cannot cross and store a new note twice.
 */
class NoteDraft(private val m: MainViewModel, val start: Memo, from: Memo) {
    /** 0 until the first save. */
    var id = from.id
        private set
    var title by mutableStateOf(ending(from.title))
        private set
    var body by mutableStateOf(TextFieldValue(from.body))
        private set
    var checklist by mutableStateOf(from.checklist)
        private set
    private var keys = 0L
    var lines by mutableStateOf(from.items.map { Line(keys++, ending(it.text), it.done, it.indented) })
        private set
    var color by mutableStateOf(from.color)
    var pinned by mutableStateOf(from.pinned)
    var archived by mutableStateOf(from.archived)
    var trashedAt by mutableStateOf(from.trashedAt)
    var labels by mutableStateOf(from.labels)
    var images by mutableStateOf(from.images)
    var remindAt by mutableStateOf(from.remindAt)
    var edited by mutableStateOf(from.edited)
        private set
    var showDone by mutableStateOf(true)
    /** The field to focus next: "title", "body" or a line's key. */
    var want by mutableStateOf<Any?>(null)
    var closed = false
        private set
    private val created = from.created
    private val fresh = from.id == 0L
    private var saved: Memo? = null
    /** Stored, but the rest of the app has not been told yet. */
    private var untold = false

    init {
        if (checklist && lines.isEmpty()) lines = listOf(blank())
        if (fresh && images.isEmpty()) want = if (checklist) lines.first().key else "body"
        if (!fresh) saved = now()
    }

    private fun blank() = Line(keys++, TextFieldValue())

    fun now() = Memo(
        id = id, title = title.text, body = body.text, checklist = checklist,
        items = lines.filter { it.text.isNotBlank() }.map { MemoItem(it.text, it.done, it.indented) },
        color = color, pinned = pinned, archived = archived, trashedAt = trashedAt, labels = labels, images = images,
        remindAt = remindAt, created = created, edited = 0,
    )

    val empty get() = now().let { it.title.isBlank() && it.body.isBlank() && it.items.isEmpty() && it.images.isEmpty() }

    /** Stores the note if anything changed. False if it could not be stored, so it stays unsaved and is tried again. */
    fun flush(): Boolean {
        if (closed) return true
        val note = now()
        val before = saved
        if (note == before) return true
        val got = runCatching { m.keepMemo(note) }.getOrElse { return false }
        if (id == 0L) id = got
        if (got != 0L) {
            untold = true
            val same = before != null && before.copy(color = 0, pinned = false, archived = false, trashedAt = null, labels = emptyList(), remindAt = null) ==
                note.copy(color = 0, pinned = false, archived = false, trashedAt = null, labels = emptyList(), remindAt = null)
            if (!same) edited = clock().now
        }
        saved = now()
        return true
    }

    /** Refreshes the lists, reminders and backup, if anything was stored since the last time. */
    fun tell() {
        if (untold) { untold = false; m.changed() }
    }

    /** Saves at once and lets the app know, for buttons rather than typing. */
    fun commit() = flush().also { tell() }

    /** Saves for the last time. A new note left with nothing in it is not kept. */
    fun finish(): Boolean {
        if (closed) return true
        if (!flush()) return false
        closed = true
        if (fresh && id != 0L && empty) {
            val note = now()
            id = 0
            m.deleteMemos(listOf(note))
        } else tell()
        return true
    }

    // Undo

    private val past = mutableStateListOf<Words>()
    private val future = mutableStateListOf<Words>()
    private var lastField: Any? = null
    private var lastAt = 0L
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    private fun words() = Words(title, body, checklist, lines)

    /** Call before a change. Quick typing in one field is undone together. */
    private fun mark(field: Any?) {
        val at = SystemClock.uptimeMillis()
        if (field == null || field != lastField || at - lastAt > 700) {
            past.add(words())
            if (past.size > 200) past.removeAt(0)
        }
        lastField = field
        lastAt = at
        future.clear()
    }

    private fun step(from: MutableList<Words>, to: MutableList<Words>) {
        val here = words()
        while (from.isNotEmpty()) {
            val w = from.removeAt(from.lastIndex)
            if (w.same(here)) continue
            to.add(here)
            // A half-finished word from the keyboard must not come back as one.
            title = w.title.copy(composition = null)
            body = w.body.copy(composition = null)
            checklist = w.checklist
            lines = w.lines.map { it.copy(value = it.value.copy(composition = null)) }
            break
        }
        lastField = null
    }

    fun undo() = step(past, future)
    fun redo() = step(future, past)

    // Text

    fun typeTitle(v: TextFieldValue) {
        val one = if ('\n' in v.text) v.copy(text = v.text.replace('\n', ' ')) else v
        if (one.text != title.text) mark("title")
        title = one
    }

    fun typeBody(v: TextFieldValue) {
        if (v.text != body.text) mark("body")
        body = v
    }

    /** One line of text for each item, both ways. */
    fun toggleChecklist() {
        mark(null)
        if (checklist) {
            val text = (listOf(body.text) + lines.map { it.text }).filter { it.isNotBlank() }.joinToString("\n")
            body = ending(text)
            lines = emptyList()
            want = "body"
        } else {
            lines = body.text.lines().filter { it.isNotBlank() }.map { Line(keys++, ending(it)) } + lines
            if (lines.isEmpty()) lines = listOf(blank())
            body = TextFieldValue()
            want = lines.last().key
        }
        checklist = !checklist
    }

    // Checklist

    private fun put(i: Int, line: Line) { lines = lines.toMutableList().also { it[i] = line } }

    /** Nothing can sit under an item that is not there. */
    private fun tidy() {
        val firsts = setOf(0, lines.indexOfFirst { !it.done })
        lines = lines.mapIndexed { i, l -> if (i in firsts && l.indented) l.copy(indented = false) else l }
    }

    /** Enter, or pasting several lines, splits the item. */
    fun typeLine(key: Long, v: TextFieldValue) {
        val i = lines.indexOfFirst { it.key == key }
        val old = lines.getOrNull(i) ?: return
        if ('\n' !in v.text) {
            if (v.text != old.text) mark(key)
            return put(i, old.copy(value = v))
        }
        mark(null)
        val parts = v.text.split('\n')
        var cursor = v.selection.end
        var at = 0
        while (at < parts.lastIndex && cursor > parts[at].length) cursor -= parts[at++].length + 1
        val split = parts.mapIndexed { n, s ->
            old.copy(key = if (n == 0) key else keys++, value = if (n == at) TextFieldValue(s, TextRange(cursor.coerceIn(0, s.length))) else ending(s))
        }
        lines = lines.take(i) + split + lines.drop(i + 1)
        want = split[at].key
    }

    fun addLine() {
        mark(null)
        val line = blank()
        lines = lines + line
        want = line.key
    }

    /** The nearest item shown above this one, or below it if it is the first. */
    private fun near(i: Int): Line? =
        lines.take(i).lastOrNull { it.done == lines[i].done } ?: lines.drop(i + 1).firstOrNull { it.done == lines[i].done }

    fun removeLine(key: Long) {
        val i = lines.indexOfFirst { it.key == key }
        if (i < 0) return
        mark(null)
        want = near(i)?.key
        lines = lines.filter { it.key != key }
        tidy()
    }

    /** Backspace with the cursor at the start: joins the item to the one above. False if there is nothing to do. */
    fun backspace(key: Long): Boolean {
        val i = lines.indexOfFirst { it.key == key }
        val line = lines.getOrNull(i) ?: return false
        if (line.value.selection != TextRange.Zero) return false
        val up = lines.take(i).indexOfLast { it.done == line.done }
        if (up < 0) {
            if (line.text.isNotEmpty() || near(i) == null) return false
            removeLine(key)
            return true
        }
        mark(null)
        val above = lines[up]
        put(up, above.copy(value = TextFieldValue(above.text + line.text, TextRange(above.text.length))))
        lines = lines.filter { it.key != key }
        want = above.key
        tidy()
        return true
    }

    /** Ticking an item ticks those under it. Unticking one under a ticked item unticks that too. */
    fun tick(key: Long) {
        val i = lines.indexOfFirst { it.key == key }
        val line = lines.getOrNull(i) ?: return
        mark(null)
        val along = buildSet {
            add(key)
            if (!line.indented) lines.drop(i + 1).takeWhile { it.indented }.forEach { add(it.key) }
            else if (line.done) lines.take(i).lastOrNull { !it.indented }?.let { add(it.key) }
        }
        lines = lines.map { if (it.key in along) it.copy(done = !line.done) else it }
        tidy()
    }

    fun indent(key: Long, on: Boolean) {
        val i = lines.indexOfFirst { it.key == key }
        if (i < 0 || lines[i].indented == on || (on && i <= lines.indexOfFirst { !it.done })) return
        mark(null)
        put(i, lines[i].copy(indented = on))
    }

    // Moving. An item carries those under it, and steps over other items together with theirs.

    private fun units(key: Long): List<List<Line>> {
        if (lines.firstOrNull { it.key == key }?.indented == true) return lines.map { listOf(it) }
        val out = mutableListOf<MutableList<Line>>()
        lines.forEach { if (it.indented && out.isNotEmpty()) out.last().add(it) else out.add(mutableListOf(it)) }
        return out
    }

    /** The keys that move when this one is dragged. */
    fun carried(key: Long): Set<Long> = units(key).firstOrNull { it.first().key == key }.orEmpty().map { it.key }.toSet()

    /** The unticked items it would step over, or null at either end. */
    fun next(key: Long, down: Boolean): List<Long>? = beyond(units(key), key, down)?.second?.filter { !it.done }?.map { it.key }

    private fun beyond(all: List<List<Line>>, key: Long, down: Boolean): Pair<Int, List<Line>>? {
        val at = all.indexOfFirst { it.first().key == key }
        if (at < 0) return null
        val range = if (down) at + 1..all.lastIndex else at - 1 downTo 0
        return range.firstOrNull { n -> all[n].any { !it.done } }?.let { it to all[it] }
    }

    /** Remembers the order before a drag, for undo. */
    fun grab() = mark(null)

    fun move(key: Long, down: Boolean) {
        val all = units(key)
        val (n, unit) = beyond(all, key, down) ?: return
        val rest = all.filterIndexed { i, _ -> i != n }
        val at = rest.indexOfFirst { it.first().key == key }
        lines = (rest.take(if (down) at else at + 1) + listOf(unit) + rest.drop(if (down) at else at + 1)).flatten()
    }

    fun drop() = tidy()
}
