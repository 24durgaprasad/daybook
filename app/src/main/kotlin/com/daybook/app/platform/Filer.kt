package com.daybook.app.platform

import android.content.Context
import com.daybook.app.clock
import com.daybook.app.core
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Sends waiting notes to the server. Anything that fails stays queued. */
object Filer {
    private val lock = Mutex()

    suspend fun run(c: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            val core = c.core
            for (note in core.snapshot(clock()).pending.filter { it.status == "new" }) {
                if (Cloud.token(c) == null) break
                var text = note.text
                val audio = note.audio
                if (audio != null) {
                    text = runCatching { Cloud.transcribe(c, File(audio).readBytes()) }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: continue
                    val done = core.transcribed(note.id, text, clock())
                    File(audio).delete()
                    if (!done.needsAi) continue
                }
                // Words like "tomorrow" are relative to when the note was made.
                val now = SimpleDateFormat("yyyy-MM-dd HH:mm, EEEE", Locale.US).format(Date(note.at * 1000))
                val reply = runCatching { Cloud.file(c, text, now) }.getOrNull() ?: continue
                if (!core.aiResponse(note.id, reply, clock())) core.needsReview(note.id)
            }
        }
        Alarms.sync(c)
    }
}
