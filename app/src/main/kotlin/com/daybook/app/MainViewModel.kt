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
import com.daybook.app.platform.Keys
import com.daybook.app.platform.PhoneCalendar
import com.daybook.app.platform.PhoneEvent
import com.daybook.app.platform.Steps
import kotlinx.coroutines.launch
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
    var sheet by mutableStateOf<Sheet?>(null)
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
        refresh()
        Steps.sample(getApplication()) { refresh() }
        processPending()
    }

    fun processPending() {
        viewModelScope.launch {
            runCatching { Filer.run(getApplication()) }
            refresh()
        }
    }

    fun changed() {
        refresh()
        Alarms.sync(getApplication())
    }

    fun capture(text: String, source: String = "typed") {
        if (text.isBlank()) return
        val result = core.capture(text.trim(), source, clock())
        changed()
        val app = getApplication<Application>()
        val hasKey = Keys.get(app, Keys.GROQ) != null || Keys.get(app, Keys.GEMINI) != null
        val message = when {
            !result.needsAi -> "Filed"
            hasKey -> "Saved. Sorting it now…"
            else -> "Saved under Needs review. Add a key in Settings to sort it automatically."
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
