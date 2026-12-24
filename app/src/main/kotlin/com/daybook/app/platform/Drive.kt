package com.daybook.app.platform

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.daybook.app.clock
import com.daybook.app.core
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import org.json.JSONObject
import uniffi.daybook_core.Document
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

/**
 * Your own Google Drive, with the drive.file scope: Daybook sees only the files it created.
 * Files go straight from the phone to Google, never through our server.
 */
object Drive {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val LIMIT = 25L * 1024 * 1024

    /** May come back needing your consent, in which case launch its pending intent. */
    suspend fun authorize(c: Context): AuthorizationResult = suspendCoroutine { next ->
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()
        Identity.getAuthorizationClient(c).authorize(request)
            .addOnSuccessListener { next.resume(it) }
            .addOnFailureListener { next.resumeWithException(it) }
    }

    fun folder(c: Context) = File(c.filesDir, "documents").apply { mkdirs() }

    /** What a picked file is called where it came from. */
    fun displayName(c: Context, uri: Uri): String? =
        c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    /** The ending of a file name, or empty when what follows the last dot is not one. */
    private fun ending(name: String) = name.substringAfterLast('.', "").takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) } ?: ""

    /** The given type, or one worked out from the name when the given one says nothing. */
    private fun mime(name: String, given: String?): String {
        val type = given?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if ('/' in type && '*' !in type && !type.endsWith("/octet-stream")) return type
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ending(name).lowercase()) ?: "application/octet-stream"
    }

    fun mime(d: Document) = mime(d.name, d.mime)

    /**
     * Copies a picked file into the app so it survives until it can be uploaded.
     * Returns the new document's id. A label replaces the file's own name.
     */
    fun keep(c: Context, uri: Uri, entryId: Long?, label: String? = null): Long {
        var name = (displayName(c, uri) ?: "document").replace(Regex("[/\\\\\\x00-\\x1f]"), "_").takeLast(120)
        val mime = mime(name, c.contentResolver.getType(uri))
        val own = ending(name)
        val ext = own.ifEmpty { if (mime.endsWith("/octet-stream")) "" else MimeTypeMap.getSingleton().getExtensionFromMimeType(mime).orEmpty() }
        if (label != null) name = label.replace(Regex("[/\\\\\\x00-\\x1f]"), "_").take(100)
        if (ext.isNotEmpty() && (label != null || own.isEmpty())) name += ".$ext"
        val file = File(folder(c), "${System.currentTimeMillis()}-$name")
        c.contentResolver.openInputStream(uri)!!.use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > LIMIT) {
                        file.delete()
                        throw IOException("Files up to 25 MB can be added")
                    }
                    output.write(buffer, 0, read)
                }
            }
        }
        return c.core.addDocument(name, mime, file.length(), file.path, entryId, clock())
    }

    private fun open(url: String, method: String, token: String) =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Authorization", "Bearer $token")
        }

    private fun HttpURLConnection.check(): HttpURLConnection {
        val status = responseCode
        if (status !in 200..299) {
            val why = runCatching { JSONObject(errorStream.bufferedReader().readText()).getJSONObject("error").getString("message") }
            disconnect()
            throw IOException("Drive said $status: ${why.getOrDefault("")}")
        }
        return this
    }

    private fun upload(token: String, doc: Document, file: File): String {
        val start = open("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id", "POST", token)
        start.doOutput = true
        start.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        start.setRequestProperty("X-Upload-Content-Type", doc.mime)
        start.outputStream.use { it.write(JSONObject().put("name", doc.name).toString().toByteArray()) }
        val session = start.check().getHeaderField("Location")
        start.disconnect()

        val put = open(session, "PUT", token)
        put.doOutput = true
        put.setFixedLengthStreamingMode(file.length())
        put.setRequestProperty("Content-Type", doc.mime)
        put.outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
        return JSONObject(put.check().inputStream.bufferedReader().readText()).getString("id")
    }

    /** Uploads everything still waiting. Returns how many went up. */
    fun uploadPending(c: Context, token: String): Int {
        var sent = 0
        for (doc in c.core.life(clock()).documents) {
            val file = File(doc.path ?: continue)
            if (doc.driveId != null || !file.exists()) continue
            c.core.documentUploaded(doc.id, upload(token, doc, file))
            sent++
        }
        return sent
    }

    private fun fetched(c: Context, doc: Document) = File(folder(c), "drive-${doc.id}-${doc.name}")

    /** The copy on this phone, if there is one. */
    fun local(c: Context, doc: Document): File? =
        doc.path?.let(::File)?.takeIf { it.exists() } ?: fetched(c, doc).takeIf { it.exists() }

    fun forgetLocal(c: Context, doc: Document) {
        doc.path?.let { File(it).delete() }
        fetched(c, doc).delete()
    }

    /** A copy to view, brought back from Drive if this phone has none. */
    fun fetch(c: Context, token: String, doc: Document): File {
        local(c, doc)?.let { return it }
        val part = File(folder(c), "part-${doc.id}")
        val http = open("https://www.googleapis.com/drive/v3/files/${doc.driveId}?alt=media", "GET", token).check()
        http.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
        return fetched(c, doc).also { if (!part.renameTo(it)) throw IOException("Could not save the file") }
    }

    fun delete(token: String, driveId: String) {
        val http = open("https://www.googleapis.com/drive/v3/files/$driveId", "DELETE", token)
        // Already gone from Drive counts as deleted.
        if (http.responseCode != 404) http.check()
        http.disconnect()
    }
}
