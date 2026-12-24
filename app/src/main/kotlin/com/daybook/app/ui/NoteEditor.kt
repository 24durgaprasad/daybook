package com.daybook.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daybook.app.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import uniffi.daybook_core.Memo
import kotlin.math.abs

/** Writes one note, full screen in its own colour. Everything typed is saved without asking. */
@Composable
fun NoteEditor(m: MainViewModel, start: Memo) {
    val notes = viewModel<NotesModel>()
    val draft = notes.draftFor(m, start)
    key(draft) { Editor(m, notes, draft) }
}

@Composable
private fun Editor(m: MainViewModel, notes: NotesModel, d: NoteDraft) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val fill by animateColorAsState(noteColor(d.color, p, p.bg), label = "note")
    val sub = noteSub(d.color, p)
    val locked = d.trashedAt != null
    var sheet by remember { mutableStateOf("") }
    var viewing by remember { mutableStateOf<Long?>(null) }
    val ask = rememberNotifyAsk()
    val pictures = rememberPictures(m) { notes.addImage(m, d, it) }

    LaunchedEffect(Unit) {
        // A picture chosen from the list is on the note before a word is typed.
        if (d.id == 0L && d.images.isNotEmpty()) d.flush()
        snapshotFlow { d.now() }.collectLatest { delay(600); d.flush() }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) d.commit() }
        owner.lifecycle.addObserver(watch)
        onDispose {
            owner.lifecycle.removeObserver(watch)
            // Another note was opened over this one, or the screen is only being rebuilt. Signing out clears both, and must save nothing.
            if (m.signedIn || m.memo != null) { if (notes.draft === d && m.memo != null) d.flush() else d.finish() }
            if (m.memo == null && notes.draft === d) notes.draft = null
        }
    }

    fun close(): Boolean {
        if (!d.finish()) { context.say("Could not save this note. Free up some space and try again."); return false }
        notes.draft = null
        m.memo = null
        return true
    }
    /** Closes, then archives or bins the note that was just saved, with undo. */
    fun closeThen(act: (List<Memo>) -> Unit) {
        if (close() && d.id != 0L) act(m.freshMemos().filter { it.id == d.id })
    }
    fun restore() { d.trashedAt = null; d.commit(); context.say("Note restored") }
    BackHandler { close() }

    // The empty touch handler keeps taps from reaching the list behind.
    Column(Modifier.fillMaxSize().background(fill).pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            NoteButton(Icons.ArrowLeft, "Back") { close() }
            Spacer(Modifier.weight(1f))
            if (!locked) {
                NoteButton(if (d.pinned) Icons.PinOff else Icons.Pin, if (d.pinned) "Unpin" else "Pin") {
                    d.pinned = !d.pinned
                    if (d.pinned) d.archived = false
                    d.commit()
                }
                NoteButton(Icons.Bell, "Remind me") { sheet = "remind" }
                NoteButton(if (d.archived) Icons.ArchiveRestore else Icons.Archive, if (d.archived) "Unarchive" else "Archive") {
                    val on = !d.archived
                    closeThen { notes.archive(m, it, on) }
                }
            }
        }
        var tall by remember { mutableIntStateOf(0) }
        Column(Modifier.weight(1f).fillMaxWidth().onSizeChanged { tall = it.height }.verticalScroll(rememberScrollState())) {
            Pictures(m, d.images) { viewing = it }
            TitleField(d, locked)
            if (d.checklist) Checklist(d, locked) else BodyField(d, locked, tall)
            FlowRow(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                d.remindAt?.let { NoteChip(Icons.Bell, remindText(it), it * 1000 < System.currentTimeMillis()) { if (!locked) sheet = "remind" } }
                d.labels.forEach { NoteChip(null, it) { if (!locked) sheet = "labels" } }
            }
        }
        if (locked) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            T("In Trash", 13, color = sub, modifier = Modifier.weight(1f).padding(start = 8.dp))
            TextButton(onClick = { restore() }) { T("Restore", 14, 700) }
            TextButton(onClick = { sheet = "forever" }) { T("Delete forever", 14, 700) }
        } else Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                NoteButton(Icons.Plus, "Add") { sheet = "add" }
                DropdownMenu(sheet == "add", { sheet = "" }, containerColor = p.sheet) {
                    NoteMenuItem(Icons.Camera, "Take photo") { sheet = ""; pictures.camera() }
                    NoteMenuItem(Icons.Image, "Add image") { sheet = ""; pictures.gallery() }
                    if (!d.checklist) NoteMenuItem(Icons.SquareCheck, "Checkboxes") { sheet = ""; d.toggleChecklist() }
                }
            }
            NoteButton(Icons.Palette, "Colour") { sheet = "color" }
            T(if (d.edited > 0) "Edited " + editedText(d.edited) else "", 12, color = sub, modifier = Modifier.weight(1f), align = TextAlign.Center, lines = 1)
            NoteButton(Icons.Undo2, "Undo", d.canUndo) { d.undo() }
            NoteButton(Icons.Redo2, "Redo", d.canRedo) { d.redo() }
            Box {
                NoteButton(Icons.EllipsisVertical, "More") { sheet = "more" }
                DropdownMenu(sheet == "more", { sheet = "" }, containerColor = p.sheet) {
                    NoteMenuItem(Icons.Trash2, "Delete") { sheet = ""; closeThen { notes.trash(m, it) } }
                    NoteMenuItem(Icons.Copy, "Make a copy") {
                        sheet = ""
                        if (d.empty) context.say("This note is empty")
                        else if (d.flush()) { m.copyMemos(listOf(d.now())); context.say("Copied to a new note") }
                    }
                    NoteMenuItem(Icons.Share2, "Send") { sheet = ""; shareNote(context, m, d.now()) }
                    NoteMenuItem(Icons.Tag, "Labels") { sheet = "labels" }
                    NoteMenuItem(Icons.SquareCheck, if (d.checklist) "Hide checkboxes" else "Show checkboxes") { sheet = ""; d.toggleChecklist() }
                }
            }
        }
    }

    when (sheet) {
        "color" -> ColorSheet(d.color, { sheet = "" }) { d.color = it; d.commit() }
        "remind" -> ReminderSheet(d.remindAt, ask, { sheet = "" }) { d.remindAt = it; d.commit() }
        "labels" -> LabelSheet(m, { it in d.labels }, { sheet = "" }) { name, on ->
            d.labels = if (on) d.labels + name else d.labels - name
            d.commit()
        }
        "forever" -> NoteConfirm("Delete note forever?", "This cannot be undone.", "Delete", { sheet = "" }) {
            val note = d.now()
            if (close()) m.deleteMemos(listOf(note))
        }
    }
    viewing?.let { id ->
        PictureViewer(m, d.images, id, if (locked) null else { gone ->
            d.images -= gone
            // The file goes only once the note without it is safely stored.
            if (d.flush()) { m.dropDocuments(listOf(gone)); m.changed() } else d.images += gone
            if (d.images.isEmpty()) viewing = null
        }) { viewing = null }
    }
}

private fun editedText(at: Long) = if (at("yyyyMMdd", at) == at("yyyyMMdd", System.currentTimeMillis() / 1000)) time(at) else at("d MMM", at)

/** Pictures across the top: one large, or rows of up to three. */
@Composable
fun Pictures(m: MainViewModel, ids: List<Long>, onOpen: ((Long) -> Unit)?) {
    ids.chunked(if (ids.size == 4) 2 else 3).forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
            row.forEach { id ->
                DocPicture(
                    m, id,
                    Modifier.weight(1f).padding(bottom = 2.dp).aspectRatio(if (row.size == 1) 1.4f else 1f)
                        .then(if (onOpen != null) Modifier.semantics { contentDescription = "Picture" }.clickable { onOpen(id) } else Modifier),
                    if (row.size == 1) 900 else 480,
                )
            }
        }
    }
}

@Composable
private fun PictureViewer(m: MainViewModel, ids: List<Long>, first: Long, onRemove: ((Long) -> Unit)?, onClose: () -> Unit) {
    val pager = rememberPagerState(ids.indexOf(first).coerceAtLeast(0)) { ids.size }
    var sure by remember { mutableStateOf(false) }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                NoteButton(Icons.ArrowLeft, "Close picture", tint = Color.White) { onClose() }
                T(if (ids.size > 1) "${pager.currentPage + 1} of ${ids.size}" else "", 14, color = Color.White, modifier = Modifier.weight(1f).padding(start = 8.dp))
                if (onRemove != null) NoteButton(Icons.Trash2, "Remove picture", tint = Color.White) { sure = true }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { n ->
                ids.getOrNull(n)?.let { DocPicture(m, it, Modifier.fillMaxSize(), 1600, ContentScale.Fit) }
            }
        }
        if (sure && onRemove != null) NoteConfirm("Remove this picture?", "It is deleted from the note.", "Remove", { sure = false }) {
            ids.getOrNull(pager.currentPage)?.let(onRemove)
        }
    }
}

@Composable
private fun writing(size: Int, weight: Int = 400, color: Color = LocalPalette.current.text) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, fontWeight = FontWeight(weight), lineHeight = (size * 1.4f).sp, color = color)

@Composable
private fun TitleField(d: NoteDraft, locked: Boolean) {
    val p = LocalPalette.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(d.want) { if (d.want == "title") { focus.requestFocus(); d.want = null } }
    BasicTextField(
        d.title, d::typeTitle, Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 8.dp).focusRequester(focus),
        readOnly = locked, textStyle = writing(22, 500), cursorBrush = SolidColor(p.text),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = {
            if (!d.checklist) d.want = "body" else d.lines.firstOrNull { !it.done }?.let { d.want = it.key } ?: d.addLine()
        }),
        decorationBox = { inner -> Box { if (d.title.text.isEmpty()) T("Title", 22, 500, noteSub(d.color, p)); inner() } },
    )
}

/** `tall` is the room left above the keyboard; when it shrinks, the line being typed is brought back into view. */
@Composable
private fun BodyField(d: NoteDraft, locked: Boolean, tall: Int) {
    val p = LocalPalette.current
    val focus = remember { FocusRequester() }
    val bring = remember { BringIntoViewRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(d.want) { if (d.want == "body") { focus.requestFocus(); d.want = null } }
    LaunchedEffect(tall, focused) {
        val l = layout
        if (focused && l != null) bring.bringIntoView(l.getCursorRect(d.body.selection.end.coerceIn(0, l.layoutInput.text.length)).inflate(24f))
    }
    BasicTextField(
        d.body, d::typeBody,
        Modifier.fillMaxWidth().padding(horizontal = 18.dp).bringIntoViewRequester(bring).heightIn(min = 280.dp).focusRequester(focus).onFocusChanged { focused = it.isFocused },
        readOnly = locked, textStyle = writing(16), cursorBrush = SolidColor(p.text), onTextLayout = { layout = it },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
        decorationBox = { inner -> Box { if (d.body.text.isEmpty()) T("Note", 16, color = noteSub(d.color, p)); inner() } },
    )
}

@Composable
private fun Checklist(d: NoteDraft, locked: Boolean) {
    val p = LocalPalette.current
    val sub = noteSub(d.color, p)
    val todo = d.lines.filter { !it.done }
    val done = d.lines.filter { it.done }
    val heights = remember { HashMap<Long, Int>() }
    var held by remember { mutableStateOf(emptySet<Long>()) }
    var offset by remember { mutableFloatStateOf(0f) }
    fun drag(line: Long, dy: Float) {
        offset += dy
        while (true) {
            val down = offset > 0
            val over = d.next(line, down)
            // At either end it gives a little and goes no further.
            if (over == null) { offset = offset.coerceIn(-24f, 24f); return }
            val height = over.sumOf { heights[it] ?: 0 }
            if (height == 0 || abs(offset) <= height / 2f) return
            d.move(line, down)
            offset += if (down) -height else height
        }
    }
    todo.forEach { line ->
        key(line.key) {
            val lifted = line.key in held
            Item(
                d, line, locked,
                Modifier.onSizeChanged { heights[line.key] = it.height }.zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer { translationY = if (lifted) offset else 0f; alpha = if (lifted) .75f else 1f },
                Modifier.pointerInput(line.key) {
                    var across = 0f
                    val step = 36.dp.toPx()
                    fun drop() { held = emptySet(); offset = 0f; d.drop() }
                    detectDragGestures(
                        onDragStart = { across = 0f; offset = 0f; d.grab(); held = d.carried(line.key) },
                        onDragEnd = ::drop, onDragCancel = ::drop,
                    ) { change, by ->
                        change.consume()
                        across += by.x
                        if (abs(across) > step) { d.indent(line.key, across > 0); across = 0f; held = d.carried(line.key) }
                        drag(line.key, by.y)
                    }
                },
            )
        }
    }
    if (!locked) Row(
        Modifier.fillMaxWidth().clickable { d.addLine() }.heightIn(min = 48.dp).padding(start = 48.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Plus, null, Modifier.size(20.dp), sub)
        T("List item", 16, color = sub, modifier = Modifier.padding(start = 12.dp))
    }
    if (done.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().clickable { d.showDone = !d.showDone }.heightIn(min = 48.dp).padding(start = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (d.showDone) Icons.ChevronDown else Icons.ChevronRight, if (d.showDone) "Hide checked items" else "Show checked items", Modifier.size(20.dp), sub)
        T(if (done.size == 1) "1 checked item" else "${done.size} checked items", 14, 500, sub, modifier = Modifier.padding(start = 10.dp))
    }
    if (d.showDone) done.forEach { line -> key(line.key) { Item(d, line, locked, Modifier, null) } }
}

/** One item. `grip` handles dragging, and is null for ticked items, which stay where they are. */
@Composable
private fun Item(d: NoteDraft, line: Line, locked: Boolean, modifier: Modifier, grip: Modifier?) {
    val p = LocalPalette.current
    val sub = noteSub(d.color, p)
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(d.want) { if (d.want == line.key) { focus.requestFocus(); d.want = null } }
    Row(modifier.fillMaxWidth().padding(start = if (line.indented) 28.dp else 0.dp), verticalAlignment = Alignment.Top) {
        if (grip != null && !locked) Box(
            grip.size(36.dp, 46.dp).semantics {
                contentDescription = "Move item"
                fun act(name: String, run: () -> Unit) = CustomAccessibilityAction(name) { d.grab(); run(); d.drop(); true }
                customActions = listOf(
                    act("Move up") { d.move(line.key, false) }, act("Move down") { d.move(line.key, true) },
                    act(if (line.indented) "Move out" else "Move under the item above") { d.indent(line.key, !line.indented) },
                )
            },
            Alignment.CenterEnd,
        ) { Icon(Icons.GripVertical, null, Modifier.size(18.dp), sub) }
        else Spacer(Modifier.width(36.dp))
        NoteButton(if (line.done) Icons.SquareCheck else Icons.Square, (if (line.done) "Untick " else "Tick ") + line.text, !locked, if (line.done) sub else p.text) {
            if (focused) manager.clearFocus()
            d.tick(line.key)
        }
        BasicTextField(
            line.value, { d.typeLine(line.key, it) },
            Modifier.weight(1f).padding(vertical = 12.dp).focusRequester(focus).onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { it.type == KeyEventType.KeyDown && it.key == Key.Backspace && !locked && d.backspace(line.key) },
            readOnly = locked, cursorBrush = SolidColor(p.text), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
            textStyle = writing(16, color = if (line.done) sub else p.text).let { if (line.done) it.copy(textDecoration = TextDecoration.LineThrough) else it },
        )
        if (focused && !locked) NoteButton(Icons.X, "Delete item", tint = sub) { d.removeLine(line.key) } else Spacer(Modifier.size(46.dp, 1.dp))
    }
}
