package com.daybook.app.platform

import java.util.zip.GZIPOutputStream
import java.io.ByteArrayOutputStream
import android.content.Context
import com.daybook.app.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The Daybook server. Every call blocks, so use it from a background dispatcher. */
object Cloud {
    private const val TOKEN = "token"

    class Refused(val status: Int, message: String) : IOException(message)

    fun token(c: Context) = Keys.get(c, TOKEN)
    private fun prefs(c: Context) = c.getSharedPreferences("account", Context.MODE_PRIVATE)
    fun email(c: Context): String = prefs(c).getString("email", "") ?: ""

    /** True once this phone and the cloud agree, so uploading cannot destroy anything. */
    fun synced(c: Context) = prefs(c).getBoolean("synced", false)
    fun setSynced(c: Context, value: Boolean) = prefs(c).edit().putBoolean("synced", value).apply()

    private fun call(c: Context, method: String, path: String, body: ByteArray? = null, type: String = "application/json", zipped: Boolean = false): String? {
        val http = URL(BuildConfig.API + path).openConnection() as HttpURLConnection
        try {
            http.requestMethod = method
            http.connectTimeout = 15_000
            http.readTimeout = 70_000
            token(c)?.let { http.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                http.doOutput = true
                http.setRequestProperty("Content-Type", type)
                if (zipped) http.setRequestProperty("Content-Encoding", "gzip")
                http.outputStream.use { it.write(body) }
            }
            val status = http.responseCode
            if (status == 204) return null
            if (status in 200..299) return http.inputStream.bufferedReader().readText()
            val message = runCatching { JSONObject(http.errorStream.bufferedReader().readText()).getString("error") }
                .getOrDefault("The server said $status")
            // An expired session sends you back to sign in. Data on the phone stays.
            if (status == 401 && token(c) != null) forget(c)
            throw Refused(status, message)
        } finally {
            http.disconnect()
        }
    }

    private fun json(c: Context, path: String, value: JSONObject) = call(c, "POST", path, value.toString().toByteArray())

    fun signIn(c: Context, email: String, password: String, code: String, create: Boolean) {
        val owner = email(c)
        val wanted = email.trim().lowercase()
        if (owner.isNotEmpty() && owner != wanted) {
            throw Refused(409, "This phone holds data for $owner. Sign in with that account.")
        }
        val reply = json(
            c, if (create) "/v1/signup" else "/v1/login",
            JSONObject().put("email", wanted).put("password", password).put("code", code.trim()),
        )
        Keys.set(c, TOKEN, JSONObject(reply!!).getString("token"))
        prefs(c).edit().putString("email", wanted).putBoolean("synced", false).apply()
    }

    private fun forget(c: Context) {
        Keys.set(c, TOKEN, "")
        setSynced(c, false)
    }

    /** Signs out and releases this phone for another account. */
    fun signOut(c: Context) {
        call(c, "POST", "/v1/logout")
        forget(c)
        prefs(c).edit().clear().apply()
    }

    fun deleteAccount(c: Context) {
        call(c, "DELETE", "/v1/account")
        forget(c)
        prefs(c).edit().clear().apply()
    }

    fun download(c: Context): String? = call(c, "GET", "/v1/backup")
    fun upload(c: Context, backup: String) {
        val packed = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(backup.toByteArray()) } }
        call(c, "PUT", "/v1/backup", packed.toByteArray(), zipped = true)
    }

    fun file(c: Context, note: String, now: String): String =
        json(c, "/v1/ai/file", JSONObject().put("note", note).put("now", now))!!

    fun transcribe(c: Context, audio: ByteArray): String =
        JSONObject(call(c, "POST", "/v1/ai/transcribe", audio, "audio/mp4")!!).getString("text")
}
