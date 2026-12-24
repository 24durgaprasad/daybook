package com.daybook.app.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.daybook.app.MainViewModel
import com.daybook.app.platform.Drive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.daybook_core.Document
import java.io.File

private const val WIDTH = 1400
private const val PAGES = 5
private const val LETTERS = 5000

private fun picture(file: File): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    val scale = WIDTH.toFloat() / maxOf(info.size.width, info.size.height)
    if (scale < 1) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
}

/** The first pages, and how many there are in all. */
private fun pages(file: File): Look.Ready =
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { pdf ->
            val images = (0 until minOf(pdf.pageCount, PAGES)).map { i ->
                pdf.openPage(i).use { page ->
                    val width = 1000
                    Bitmap.createBitmap(width, (width * page.height / page.width).coerceIn(1, 4000), Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(android.graphics.Color.WHITE)
                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
            Look.Ready(images, pdf.pageCount)
        }
    }

/** The start of a text file, or nothing to show if it is blank. */
private fun words(file: File): Look {
    val start = CharArray(LETTERS + 1)
    var size = 0
    file.bufferedReader().use {
        while (size < start.size) {
            val read = it.read(start, size, start.size - size)
            if (read < 0) break
            size += read
        }
    }
    val text = String(start, 0, minOf(size, LETTERS)).trim()
    return if (text.isEmpty()) Look.None else Look.Words(text, size > LETTERS)
}

private sealed interface Look {
    data object Loading : Look
    /** In Drive, but this phone has no copy. */
    data object Away : Look
    /** Neither on this phone nor in Drive. */
    data object Gone : Look
    /** Not a kind that can be shown here, or locked or damaged. */
    data object None : Look
    data class Ready(val images: List<Bitmap>, val total: Int) : Look
    data class Words(val text: String, val more: Boolean) : Look
}

/** Stands in for a file that cannot be shown here. */
@Composable
private fun FileTile(d: Document) {
    val p = LocalPalette.current
    val type = d.name.substringAfterLast('.', "").takeIf { it.length in 1..8 }?.uppercase() ?: "File"
    val size = Formatter.formatShortFileSize(LocalContext.current, d.size)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(p.line.copy(alpha = .5f)).padding(14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(Icons.FileText, null, Modifier.size(28.dp), p.accent)
        Column(Modifier.weight(1f)) {
            T(d.name, 14, 600, lines = 2)
            T("$type · $size", 12, color = p.sub)
        }
    }
}

/**
 * The picture, the first pages of a PDF, or the start of a text file. Tap a picture for full screen.
 * Set [open] where the screen has no "Open in another app" button of its own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Preview(m: MainViewModel, d: Document, open: Boolean = false) {
    val p = LocalPalette.current
    // Reloads once a file asked for from Drive has arrived.
    val look by produceState<Look>(Look.Loading, d.id, m.busy, m.data) {
        if (value is Look.Ready || value is Look.Words) return@produceState
        val file = m.previewFile(d)
        value = if (file == null) { if (d.driveId != null) Look.Away else Look.Gone } else withContext(Dispatchers.IO) {
            runCatching {
                val mime = Drive.mime(d)
                when {
                    mime.startsWith("image/") -> Look.Ready(listOf(picture(file)), 1)
                    mime == "application/pdf" -> pages(file)
                    mime.startsWith("text/") && mime != "text/html" && mime != "text/rtf" -> words(file)
                    else -> Look.None
                }
            }.getOrDefault(Look.None)
        }
    }
    // On a card, one page is enough at first, so its details and buttons stay close.
    var all by remember(d.id) { mutableStateOf(false) }
    var full by remember(d.id) { mutableStateOf<Bitmap?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        when (val now = look) {
            Look.Loading -> Empty("Loading…")
            Look.Gone -> Empty("This file is no longer on this phone.")
            Look.None -> FileTile(d)
            Look.Away -> {
                Empty("This file is in your Google Drive, not on this phone.")
                OutlinedButton(onClick = { m.getFromDrive(d) }) { T("Get it from Drive", 13, 700, p.accent) }
            }
            is Look.Words -> {
                T(now.text, 13, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(p.line.copy(alpha = .5f)).padding(14.dp))
                if (now.more) Empty("Showing the start of this file. Open it in another app to read the rest.")
            }
            is Look.Ready -> {
                val some = if (open && !all) now.images.take(1) else now.images
                some.forEach { image ->
                    Image(
                        image.asImageBitmap(), d.name,
                        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, p.line, RoundedCornerShape(16.dp)).clickable { full = image },
                        contentScale = ContentScale.FillWidth,
                    )
                }
                if (some.size < now.images.size) TextButton(onClick = { all = true }) { T("Show more pages (${now.total} in all)", 13, 700, p.accent) }
                else if (now.total > now.images.size) Empty("Showing the first ${now.images.size} of ${now.total} pages. Open it in another app to see the rest.")
            }
        }
        if (look is Look.Ready || look is Look.Words || look is Look.None) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (open) OutlinedButton(onClick = { m.openDocument(d) }, enabled = !m.busy) { T("Open in another app", 13, 700, p.accent) }
            OutlinedButton(onClick = { m.download(d) }) { T("Download", 13, 700, p.accent) }
        }
    }
    full?.let { image -> FullScreen(image, d.name) { full = null } }
}

@Composable
private fun FullScreen(image: Bitmap, name: String, close: () -> Unit) {
    var zoom by remember { mutableStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, scale, _ ->
                        zoom = (zoom * scale).coerceIn(1f, 6f)
                        shift = if (zoom == 1f) Offset.Zero else shift + pan
                    }
                }
                .pointerInput(Unit) { detectTapGestures(onTap = { close() }) },
            Alignment.Center,
        ) {
            Image(
                image.asImageBitmap(), name,
                Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = shift.x, translationY = shift.y),
                contentScale = ContentScale.Fit,
            )
            T("Pinch to zoom · tap to close", 12, color = Color.White.copy(alpha = .7f), modifier = Modifier.align(Alignment.BottomCenter).padding(28.dp))
        }
    }
}
