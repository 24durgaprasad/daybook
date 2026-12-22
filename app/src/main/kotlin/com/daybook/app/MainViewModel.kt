package com.daybook.app

import android.app.Application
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
    data object Search : Sheet
    data class Edit(val entry: Entry) : Sheet
    data class Review(val note: Note) : Sheet
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val core = app.core
    var data by mutableStateOf<Snapshot>(core.snapshot(clock()))
        private set
    var phoneEvents by mutableStateOf<List<PhoneEvent>>(emptyList())
        private set
    var tab by mutableStateOf(0)
    var locked by mutableStateOf(false)
    var leftAt = -60_000L
    var sheet by mutableStateOf<Sheet?>(null)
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

    fun chooseTheme(value: String) {
        core.setSetting("theme", value)
        theme = value
    }

    fun refresh() {
        data = core.snapshot(clock())
        phoneEvents = PhoneCalendar.upcoming(getApplication())
    }

    /** Called whenever the app comes to the front. */
    fun resume() {
        signedIn = Cloud.token(getApplication()) != null
        refresh()
        if (signedIn && !Cloud.synced(getApplication())) viewModelScope.launch { reconcile() }
        else scheduleUpload()
        Steps.sample(getApplication()) { refresh() }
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

    private fun toast(text: String) = Toast.makeText(getApplication<Application>(), text, Toast.LENGTH_LONG).show()

    private suspend fun <T> io(block: () -> T): Result<T> = withContext(Dispatchers.IO) { runCatching(block) }

    private fun why(e: Throwable) = (e as? Cloud.Refused)?.message ?: "Cannot reach the server. Check your connection."

    fun signIn(email: String, password: String, code: String, create: Boolean) {
        val app = getApplication<Application>()
        busy = true
        authError = ""
        viewModelScope.launch {
            io { Cloud.signIn(app, email, password, code, create) }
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
                    theme = "system"
                    sheet = null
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
