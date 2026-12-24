package com.daybook.app.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.shadow
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daybook.app.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uniffi.daybook_core.Memo
import kotlin.math.abs

/** What a search is narrowed to, besides the words typed. */
private sealed interface Only {
    data class Kind(val name: String) : Only
    data class Label(val name: String) : Only
    data class Colour(val color: Long) : Only
}

private fun Memo.fits(words: List<String>, only: Only?): Boolean {
    val all = listOf(title, body) + items.map { it.text } + labels
    return words.all { w -> all.any { it.contains(w, true) } } && when (only) {
        null -> true
        is Only.Kind -> when (only.name) { "Lists" -> checklist; "Images" -> images.isNotEmpty(); else -> remindAt != null }
        is Only.Label -> only.name in labels
        is Only.Colour -> color == only.color
    }
}

/** How many notes are in use, for the rows that open them. */
val MainViewModel.noteCount: String get() = life.memos.count { it.trashedAt == null && !it.archived }.let { if (it == 0) "" else "$it" }

@Composable
fun NotesScreen(m: MainViewModel) {
    val p = LocalPalette.current
    val notes = viewModel<NotesModel>()
    val context = LocalContext.current
    var grid by remember { mutableStateOf(m.core.setting("notes_view") != "list") }
    var drawer by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf("") }
    var only by remember { mutableStateOf<Only?>(null) }
    val all = m.life.memos
    // A label may have been renamed or deleted since.
    val view = notes.view.let { if (it is NoteView.Label && it.name !in m.life.memoLabels) NoteView.Notes else it }
    val trash = view == NoteView.Trash
    val picked = all.filter { it.id in notes.picked }
    val words = notes.query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val hunting = notes.searching && (words.isNotEmpty() || only != null)

    fun clearSearch() { notes.searching = false; notes.query = ""; only = null }
    fun go(to: NoteView) { notes.view = to; notes.picked = emptySet(); clearSearch(); drawer = false }
    fun add(checklist: Boolean = false, images: List<Long> = emptyList()) = m.newMemo(checklist, (view as? NoteView.Label)?.name, images)
    fun done() { notes.picked = emptySet() }
    val ask = rememberNotifyAsk()
    val pictures = rememberPictures(m) { add(images = listOf(it)) }

    BackHandler {
        if (picked.isNotEmpty()) done() else if (notes.searching) clearSearch() else if (view != NoteView.Notes) go(NoteView.Notes) else m.notes = false
    }

    val here = all.filter { (it.trashedAt != null) == trash }
    val groups: List<Pair<String, List<Memo>>> = when {
        hunting || view is NoteView.Label || view == NoteView.Notes -> {
            val some = when {
                hunting -> here.filter { it.fits(words, only) }
                view is NoteView.Label -> here.filter { view.name in it.labels }
                else -> here.filter { !it.archived }
            }
            val (old, live) = some.partition { it.archived && !trash }
            val (pinned, rest) = live.partition { it.pinned }
            listOf("PINNED" to pinned, (if (pinned.isEmpty()) "" else "OTHERS") to rest, "ARCHIVE" to old)
        }
        view == NoteView.Reminders -> {
            val now = System.currentTimeMillis() / 1000
            val (sent, next) = here.filter { it.remindAt != null }.sortedBy { it.remindAt }.partition { it.remindAt!! <= now }
            listOf("UPCOMING" to next, "SENT" to sent.reversed())
        }
        trash -> listOf("" to here.sortedByDescending { it.trashedAt })
        else -> listOf("" to here.filter { it.archived })
    }.filter { it.second.isNotEmpty() }

    // While a note is open over this list, a screen reader should not find it.
    Box(Modifier.fillMaxSize().then(if (m.memo != null) Modifier.clearAndSetSemantics { } else Modifier)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            when {
                picked.isNotEmpty() -> PickedBar(m, notes, picked, view, { sheet = it }, ::done)
                notes.searching -> SearchBar(notes, ::clearSearch)
                else -> TopBar({ m.notes = false }, view, grid, { drawer = true }, { notes.searching = true }, { sheet = "empty" }.takeIf { trash && here.isNotEmpty() }) {
                    grid = !grid
                    m.core.setSetting("notes_view", if (grid) "grid" else "list")
                }
            }
            if (notes.searching) Filters(here, only) { only = it }
            LazyVerticalStaggeredGrid(
                StaggeredGridCells.Fixed(if (grid) 2 else 1), Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 130.dp),
                verticalItemSpacing = 8.dp, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!notes.searching && picked.isEmpty() && (view == NoteView.Notes || view is NoteView.Label))
                    item("new", span = StaggeredGridItemSpan.FullLine) { TakeNote(pictures) { add(it) } }
                if (trash && !hunting) item("trash", span = StaggeredGridItemSpan.FullLine) {
                    T("Notes in Trash are deleted after 7 days.", 13, color = p.sub, modifier = Modifier.padding(8.dp))
                }
                groups.forEach { (name, list) ->
                    if (name.isNotEmpty()) item("head $name", span = StaggeredGridItemSpan.FullLine) {
                        T(name, 11, 700, p.sub, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
                    }
                    items(list, { it.id }) { n ->
                        val on = n.id in notes.picked
                        NoteCard(
                            m, n, on, Modifier.animateItem(),
                            onSwipe = if (view == NoteView.Notes && !hunting && picked.isEmpty()) ({ notes.archive(m, listOf(n), true) }) else null,
                            onLong = { notes.picked = if (on) notes.picked - n.id else notes.picked + n.id },
                        ) { if (picked.isEmpty()) m.memo = n else notes.picked = if (on) notes.picked - n.id else notes.picked + n.id }
                    }
                }
                if (groups.isEmpty()) item("none", span = StaggeredGridItemSpan.FullLine) {
                    when {
                        hunting -> Nothing(Icons.Search, "No matching notes")
                        view == NoteView.Notes -> Nothing(Icons.StickyNote, "Notes you add appear here")
                        view == NoteView.Reminders -> Nothing(Icons.Bell, "Notes with reminders appear here")
                        view == NoteView.Archive -> Nothing(Icons.Archive, "Your archived notes appear here")
                        trash -> Nothing(Icons.Trash2, "Nothing in Trash")
                        else -> Nothing(Icons.Tag, "No notes with this label yet")
                    }
                }
            }
        }
        if (picked.isEmpty() && (view == NoteView.Notes || view is NoteView.Label)) Box(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(18.dp).size(60.dp).shadow(8.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp)).background(p.accent).clickable(role = Role.Button) { add() },
            Alignment.Center,
        ) { Icon(Icons.Plus, "New note", Modifier.size(26.dp), p.onAccent) }
        notes.news?.let { NewsBar(notes, it, Modifier.align(Alignment.BottomCenter)) }
    }

    if (drawer) Drawer(m, view, { drawer = false }, { drawer = false; sheet = "edit labels" }, ::go)
    val shared = { read: (Memo) -> Long? -> picked.map(read).distinct().singleOrNull() }
    when (sheet) {
        "color" -> ColorSheet(shared { it.color }, { sheet = "" }) { c -> m.editMemos(picked) { it.copy(color = c) }; sheet = ""; done() }
        "remind" -> ReminderSheet(shared { it.remindAt }, ask, { sheet = "" }) { t -> m.editMemos(picked) { it.copy(remindAt = t) }; done() }
        "labels" -> LabelSheet(m, { l -> picked.isNotEmpty() && picked.all { l in it.labels } }, { sheet = ""; done() }) { l, on ->
            m.editMemos(picked) { it.copy(labels = if (on) (it.labels + l).distinct() else it.labels - l) }
        }
        "edit labels" -> LabelsEditor(m, notes) { sheet = "" }
        "empty" -> NoteConfirm("Empty Trash?", "All notes in Trash are deleted for good.", "Empty Trash", { sheet = "" }) {
            m.deleteMemos(m.freshMemos().filter { it.trashedAt != null })
            context.say("Trash emptied")
        }
        "forever" -> NoteConfirm(if (picked.size == 1) "Delete note forever?" else "Delete ${picked.size} notes forever?", "This cannot be undone.", "Delete", { sheet = "" }) {
            m.deleteMemos(picked)
            done()
        }
    }
}

@Composable
private fun TopBar(onBack: () -> Unit, view: NoteView, grid: Boolean, onMenu: () -> Unit, onSearch: () -> Unit, onEmpty: (() -> Unit)?, onGrid: () -> Unit) {
    val p = LocalPalette.current
    val home = view == NoteView.Notes
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).clip(CircleShape)
            .then(if (home) Modifier.background(p.card).border(1.dp, p.border, CircleShape).clickable(onClickLabel = "Search", onClick = onSearch) else Modifier)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (home) NoteButton(Icons.ArrowLeft, "Close notes", onClick = onBack)
        NoteButton(Icons.Menu, "Menu", onClick = onMenu)
        val title = when (view) {
            NoteView.Notes -> "Search your notes"
            NoteView.Reminders -> "Reminders"
            NoteView.Archive -> "Archive"
            NoteView.Trash -> "Trash"
            is NoteView.Label -> view.name
        }
        T(title, if (home) 15 else 19, if (home) 400 else 600, if (home) p.sub else p.text, modifier = Modifier.weight(1f).padding(horizontal = 6.dp), lines = 1)
        if (onEmpty != null) TextButton(onClick = onEmpty) { T("Empty Trash", 13, 700) }
        if (!home) NoteButton(Icons.Search, "Search", onClick = onSearch)
        NoteButton(if (grid) Icons.Rows2 else Icons.LayoutGrid, if (grid) "Show as a list" else "Show as a grid", onClick = onGrid)
    }
}

@Composable
private fun SearchBar(notes: NotesModel, onClose: () -> Unit) {
    val p = LocalPalette.current
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (notes.query.isEmpty()) focus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).clip(CircleShape).background(p.card).border(1.dp, p.border, CircleShape)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NoteButton(Icons.ArrowLeft, "Close search", onClick = onClose)
        BasicTextField(
            notes.query, { notes.query = it }, Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 12.dp).focusRequester(focus), singleLine = true,
            textStyle = TextStyle(fontFamily = Inter, fontSize = 15.sp, color = p.text), cursorBrush = SolidColor(p.text),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { manager.clearFocus() }),
            decorationBox = { inner -> Box { if (notes.query.isEmpty()) T("Search your notes", 15, color = p.sub); inner() } },
        )
        if (notes.query.isNotEmpty()) NoteButton(Icons.X, "Clear search") { notes.query = "" }
    }
}

/** Kinds, labels and colours that some note has. Tap one again to take it off. */
@Composable
private fun Filters(among: List<Memo>, only: Only?, onPick: (Only?) -> Unit) {
    val p = LocalPalette.current
    val kinds = listOf(Icons.SquareCheck to "Lists", Icons.Image to "Images", Icons.Bell to "Reminders")
    val chosen = Modifier.clip(CircleShape).background(p.selected)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        kinds.forEach { (icon, name) ->
            val it = Only.Kind(name)
            Box((if (only == it) chosen else Modifier).semantics { selected = only == it }) { NoteChip(icon, name) { onPick(it.takeIf { only != it }) } }
        }
        among.flatMap { it.labels }.distinct().sorted().forEach { name ->
            val it = Only.Label(name)
            Box((if (only == it) chosen else Modifier).semantics { selected = only == it }) { NoteChip(Icons.Tag, name) { onPick(it.takeIf { only != it }) } }
        }
        among.map { it.color }.filter { it > 0 }.distinct().sorted().forEach { color ->
            val it = Only.Colour(color)
            Box(
                Modifier.size(44.dp).clip(CircleShape).semantics { selected = only == it }
                    .clickable(onClickLabel = "Only this colour") { onPick(it.takeIf { only != it }) }.padding(6.dp)
                    .clip(CircleShape).background(noteColor(color, p, p.card)).border(1.dp, if (only == it) p.text else p.line, CircleShape),
                Alignment.Center,
            ) { if (only == it) Icon(Icons.Check, "Chosen colour", Modifier.size(16.dp), p.text) }
        }
    }
}

@Composable
private fun PickedBar(m: MainViewModel, notes: NotesModel, picked: List<Memo>, view: NoteView, onSheet: (String) -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    var more by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        NoteButton(Icons.X, "Clear selection", onClick = onDone)
        T("${picked.size}", 18, 600, modifier = Modifier.weight(1f).padding(start = 6.dp))
        if (view == NoteView.Trash) {
            NoteButton(Icons.RotateCcw, "Restore") { m.editMemos(picked) { it.copy(trashedAt = null) }; context.say("Restored"); onDone() }
            NoteButton(Icons.Trash2, "Delete forever") { onSheet("forever") }
            return@Row
        }
        val pinned = picked.all { it.pinned }
        NoteButton(if (pinned) Icons.PinOff else Icons.Pin, if (pinned) "Unpin" else "Pin") {
            m.editMemos(picked) { it.copy(pinned = !pinned, archived = if (pinned) it.archived else false) }
            onDone()
        }
        NoteButton(Icons.Bell, "Remind me") { onSheet("remind") }
        NoteButton(Icons.Palette, "Colour") { onSheet("color") }
        NoteButton(Icons.Tag, "Labels") { onSheet("labels") }
        Box {
            NoteButton(Icons.EllipsisVertical, "More") { more = true }
            DropdownMenu(more, { more = false }, containerColor = p.sheet) {
                val old = picked.all { it.archived }
                NoteMenuItem(if (old) Icons.ArchiveRestore else Icons.Archive, if (old) "Unarchive" else "Archive") { more = false; notes.archive(m, picked, !old); onDone() }
                NoteMenuItem(Icons.Trash2, "Delete") { more = false; notes.trash(m, picked); onDone() }
                NoteMenuItem(Icons.Copy, "Make a copy") { more = false; m.copyMemos(picked); onDone() }
                if (picked.size == 1) NoteMenuItem(Icons.Share2, "Send") { more = false; shareNote(context, m, picked.first()); onDone() }
            }
        }
    }
}

@Composable
private fun TakeNote(pictures: PictureSource, add: (Boolean) -> Unit) {
    val p = LocalPalette.current
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(p.card).border(1.dp, p.line, shape).clickable { add(false) }.padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T("Take a note…", 15, 500, p.sub, modifier = Modifier.weight(1f))
        NoteButton(Icons.SquareCheck, "New list") { add(true) }
        Box {
            NoteButton(Icons.Image, "New note with picture") { menu = true }
            DropdownMenu(menu, { menu = false }, containerColor = p.sheet) {
                NoteMenuItem(Icons.Camera, "Take photo") { menu = false; pictures.camera() }
                NoteMenuItem(Icons.Image, "Choose image") { menu = false; pictures.gallery() }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(m: MainViewModel, n: Memo, on: Boolean, modifier: Modifier, onSwipe: (() -> Unit)?, onLong: () -> Unit, onTap: () -> Unit) {
    val p = LocalPalette.current
    val sub = noteSub(n.color, p)
    val shape = RoundedCornerShape(14.dp)
    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(0f) }
    val swipe by rememberUpdatedState(onSwipe)
    Column(
        modifier.graphicsLayer { translationX = shift.value; alpha = 1f - (abs(shift.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, .8f) }
            .then(
                if (onSwipe == null) Modifier else Modifier.pointerInput(n.id) {
                    fun back() { scope.launch { shift.animateTo(0f) } }
                    detectHorizontalDragGestures(
                        onDragEnd = { if (abs(shift.value) > size.width * .45f) swipe?.invoke() ?: back() else back() },
                        onDragCancel = ::back,
                    ) { _, by -> scope.launch { shift.snapTo(shift.value + by) } }
                },
            )
            .fillMaxWidth().clip(shape).background(noteColor(n.color, p, p.card))
            .border(if (on) 2.5.dp else 1.dp, if (on) p.text else if (n.color > 0) noteColor(n.color, p, p.line) else p.line, shape)
            .semantics { selected = on }.combinedClickable(onLongClickLabel = "Select", onLongClick = onLong, onClick = onTap),
    ) {
        Pictures(m, n.images.take(6), null)
        Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) {
            if (n.title.isNotBlank()) T(n.title, 16, 700, lines = 4)
            if (!n.checklist && n.body.isNotBlank()) T(n.body.trimEnd(), 14, lines = 10)
            if (n.checklist) {
                val todo = n.items.filter { !it.done }
                val done = n.items.size - todo.size
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    todo.take(10).forEach { item ->
                        Row(Modifier.padding(start = if (item.indented) 16.dp else 0.dp)) {
                            Icon(Icons.Square, null, Modifier.padding(top = 2.dp).size(15.dp), sub)
                            T(item.text, 14, modifier = Modifier.padding(start = 8.dp), lines = 3)
                        }
                    }
                    if (todo.size > 10) T("…", 14, color = sub)
                    if (done > 0) T(if (done == 1) "+ 1 checked item" else "+ $done checked items", 13, color = sub)
                }
            }
            if (n.title.isBlank() && n.body.isBlank() && n.items.isEmpty() && n.images.isEmpty()) T("Empty note", 14, color = sub)
            if (n.remindAt != null || n.labels.isNotEmpty()) FlowRow(Modifier, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
                n.remindAt?.let { NoteChip(Icons.Bell, remindText(it), it * 1000 < System.currentTimeMillis()) }
                n.labels.take(3).forEach { NoteChip(null, it) }
                if (n.labels.size > 3) NoteChip(null, "+${n.labels.size - 3}")
            }
        }
    }
}

@Composable
private fun Nothing(icon: ImageVector, text: String) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(72.dp), p.sub.copy(alpha = .45f))
        T(text, 15, color = p.sub, align = TextAlign.Center, modifier = Modifier.padding(18.dp))
    }
}

@Composable
private fun NewsBar(notes: NotesModel, news: NoteNews, modifier: Modifier) {
    val p = LocalPalette.current
    LaunchedEffect(news) { delay(6_000); if (notes.news === news) notes.news = null }
    Row(
        modifier.navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 96.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.text)
            .padding(start = 16.dp, end = 6.dp).heightIn(min = 50.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(news.text, 14, 500, p.bg, modifier = Modifier.weight(1f))
        news.undo?.let { TextButton(onClick = { notes.news = null; it() }) { T("Undo", 14, 700, p.bg) } }
    }
}

/** A window of its own, so it also covers the bar at the bottom. */
@Composable
private fun Drawer(m: MainViewModel, view: NoteView, onClose: () -> Unit, onLabels: () -> Unit, go: (NoteView) -> Unit) {
    val p = LocalPalette.current
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    // Slides out first, then closes.
    LaunchedEffect(shown.isIdle, shown.currentState) { if (shown.isIdle && !shown.currentState && !shown.targetState) onClose() }
    Dialog({ shown.targetState = false }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close menu") { shown.targetState = false }) {
            AnimatedVisibility(shown, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it }) {
                Column(
                    Modifier.fillMaxHeight().widthIn(max = 310.dp).fillMaxWidth(.84f).clip(RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp)).background(p.sheet)
                        .clickable(remember { MutableInteractionSource() }, null) { }
                        .statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(12.dp),
                ) {
                    T("Notes", 22, 700, family = p.heading, modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 12.dp))
                    DrawerRow(Icons.StickyNote, "Notes", view == NoteView.Notes) { go(NoteView.Notes) }
                    DrawerRow(Icons.Bell, "Reminders", view == NoteView.Reminders) { go(NoteView.Reminders) }
                    val labels = m.life.memoLabels
                    if (labels.isNotEmpty()) T("LABELS", 11, 700, p.sub, modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 6.dp))
                    labels.forEach { DrawerRow(Icons.Tag, it, view == NoteView.Label(it)) { go(NoteView.Label(it)) } }
                    DrawerRow(if (labels.isEmpty()) Icons.Plus else Icons.Pencil, if (labels.isEmpty()) "Create new label" else "Create or edit labels", false, onLabels)
                    Spacer(Modifier.size(14.dp))
                    DrawerRow(Icons.Archive, "Archive", view == NoteView.Archive) { go(NoteView.Archive) }
                    DrawerRow(Icons.Trash2, "Trash", view == NoteView.Trash) { go(NoteView.Trash) }
                }
            }
        }
    }
}

@Composable
private fun DrawerRow(icon: ImageVector, text: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(if (on) p.selected else p.sheet).semantics { selected = on }.clickable(onClick = onClick)
            .heightIn(min = 50.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(21.dp), p.text)
        Spacer(Modifier.width(16.dp))
        T(text, 15, if (on) 700 else 500, lines = 1)
    }
}

/** Makes, renames and deletes labels. */
@Composable
private fun LabelsEditor(m: MainViewModel, notes: NotesModel, onClose: () -> Unit) = NoteSheet(onClose) {
    val p = LocalPalette.current
    var new by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<String?>(null) }
    Title("Edit labels")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Field(new, "Create new label") { new = it } }
        NoteButton(Icons.Check, "Create label", new.isNotBlank()) { m.core.addMemoLabel(new); new = ""; m.changed() }
    }
    m.life.memoLabels.forEach { label ->
        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
            if (editing == label) {
                Box(Modifier.weight(1f)) { Field(text, "Rename label") { text = it } }
                NoteButton(Icons.Check, "Save name", text.isNotBlank()) {
                    m.core.renameMemoLabel(label, text)
                    if (notes.view == NoteView.Label(label)) notes.view = NoteView.Label(text.trim())
                    editing = null
                    m.changed()
                }
            } else {
                Icon(Icons.Tag, null, Modifier.size(20.dp), p.sub)
                T(label, 15, modifier = Modifier.weight(1f).padding(start = 14.dp))
                NoteButton(Icons.Pencil, "Rename $label") { editing = label; text = label }
                NoteButton(Icons.Trash2, "Delete $label") { deleting = label }
            }
        }
    }
    deleting?.let { label ->
        NoteConfirm("Delete \"$label\"?", "It comes off every note. The notes stay.", "Delete", { deleting = null }) { m.core.deleteMemoLabel(label); m.changed() }
    }
}
