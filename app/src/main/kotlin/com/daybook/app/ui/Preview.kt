package com.daybook.app.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.daybook.app.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.daybook_core.Document
import java.io.File

private const val WIDTH = 1400
private const val PAGES = 5

private fun picture(file: File): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    val scale = WIDTH.toFloat() / maxOf(info.size.width, info.size.height)
    if (scale < 1) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
}

private fun pages(file: File): List<Bitmap> =
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { pdf ->
            (0 until minOf(pdf.pageCount, PAGES)).map { i ->
                pdf.openPage(i).use { page ->
                    val width = 1000
                    Bitmap.createBitmap(width, (width * page.height / page.width).coerceIn(1, 4000), Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(android.graphics.Color.WHITE)
                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }
    }

private sealed interface Look {
    data object Loading : Look
    /** In Drive, but this phone has no copy. */
    data object Away : Look
    data object None : Look
    data class Ready(val images: List<Bitmap>) : Look
}

/** The picture, or the first pages of a PDF. Tap for full screen. */
@Composable
fun Preview(m: MainViewModel, d: Document) {
    val p = LocalPalette.current
    // Reloads once a file asked for from Drive has arrived.
    val look by produceState<Look>(Look.Loading, d.id, m.busy, m.data) {
        if (value is Look.Ready) return@produceState
        val file = m.previewFile(d)
        value = if (file == null) { if (d.driveId != null) Look.Away else Look.None } else withContext(Dispatchers.IO) {
            runCatching {
                when {
                    d.mime.startsWith("image/") -> Look.Ready(listOf(picture(file)))
                    d.mime == "application/pdf" -> Look.Ready(pages(file))
                    else -> Look.None
                }
            }.getOrDefault(Look.None)
        }
    }
    var full by remember(d.id) { mutableStateOf<Bitmap?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        when (val now = look) {
            Look.Loading -> Empty("Loading…")
            Look.None -> Empty("No preview for this file.")
            Look.Away -> {
                Empty("This file is in your Google Drive, not on this phone.")
                OutlinedButton(onClick = { m.getFromDrive(d) }) { T("Get it from Drive", 13, 700, p.accent) }
            }
            is Look.Ready -> now.images.forEach { image ->
                Image(
                    image.asImageBitmap(), d.name,
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).clickable { full = image },
                    contentScale = ContentScale.FillWidth,
                )
            }
        }
        if (look is Look.Ready || look is Look.None) OutlinedButton(onClick = { m.download(d) }) { T("Download", 13, 700, p.accent) }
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
