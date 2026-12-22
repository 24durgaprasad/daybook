package com.daybook.app.platform

import android.content.Context
import com.daybook.app.clock
import com.daybook.app.core
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uniffi.daybook_core.Provider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Sends waiting notes to Groq, then Gemini. Anything that fails stays queued. */
object Filer {
    private val lock = Mutex()

    suspend fun run(c: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            val core = c.core
            val groq = Keys.get(c, Keys.GROQ)
            val gemini = Keys.get(c, Keys.GEMINI)
            for (note in core.snapshot(clock()).pending.filter { it.status == "new" }) {
                var text = note.text
                val audio = note.audio
                if (audio != null) {
                    if (groq == null) continue
                    text = runCatching { transcribe(groq, File(audio)) }.getOrNull() ?: continue
                    val done = core.transcribed(note.id, text, clock())
                    File(audio).delete()
                    if (!done.needsAi) continue
                }
                var answered = false
                var filed = false
                for ((provider, key) in listOf(Provider.GROQ to groq, Provider.GEMINI to gemini)) {
                    if (filed || key == null || !core.allowed(provider, text)) continue
                    val request = core.aiRequest(provider, note.id, clock())
                    val body = runCatching { post(request.url, provider, key, request.body) }.getOrNull() ?: continue
                    answered = true
                    filed = core.aiResponse(note.id, body, clock())
                }
                if (answered && !filed) core.needsReview(note.id)
            }
        }
        Alarms.sync(c)
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 15_000
        readTimeout = 60_000
        doOutput = true
    }

    private fun HttpURLConnection.body(): String {
        try {
            check(responseCode in 200..299) { "HTTP $responseCode" }
            return inputStream.bufferedReader().readText()
        } finally {
            disconnect()
        }
    }

    private fun post(url: String, provider: Provider, key: String, json: String): String = open(url).run {
        setRequestProperty("Content-Type", "application/json")
        if (provider == Provider.GROQ) setRequestProperty("Authorization", "Bearer $key")
        else setRequestProperty("x-goog-api-key", key)
        outputStream.use { it.write(json.toByteArray()) }
        body()
    }

    private fun transcribe(key: String, file: File): String? {
        val edge = "daybook${System.nanoTime()}"
        val text = open("https://api.groq.com/openai/v1/audio/transcriptions").run {
            setRequestProperty("Authorization", "Bearer $key")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$edge")
            outputStream.use { out ->
                fun part(head: String) = out.write("--$edge\r\nContent-Disposition: form-data; $head\r\n\r\n".toByteArray())
                part("name=\"model\"")
                out.write("whisper-large-v3-turbo\r\n".toByteArray())
                part("name=\"file\"; filename=\"note.m4a\"")
                file.inputStream().use { it.copyTo(out) }
                out.write("\r\n--$edge--\r\n".toByteArray())
            }
            JSONObject(body()).optString("text").trim()
        }
        return text.ifEmpty { null }
    }
}
