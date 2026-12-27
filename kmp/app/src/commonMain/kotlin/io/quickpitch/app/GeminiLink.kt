package io.quickpitch.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.quickpitch.core.AiCoach
import io.quickpitch.core.CoachException
import io.quickpitch.core.GeminiKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Connects the speaker's own free Gemini key. Google gives apps no way to fetch one, so this waits while they copy it
 * from Google's page and picks it up when they come back. The clipboard is read only after they ask for a key, and
 * nothing on it is used unless it looks like one.
 */
class GeminiLink(
    private val coach: AiCoach,
    private val readClipboard: suspend () -> String?,
    private val scope: CoroutineScope,
    private val save: (String) -> Unit,
) {
    /** Google's page is open. */
    var waiting by mutableStateOf(false)
        private set
    var checking by mutableStateOf(false)
        private set
    /** The clipboard was no help, so there is a box to type in. */
    var typing by mutableStateOf(false)
        private set
    var note by mutableStateOf<String?>(null)
        private set

    private var away = false
    private var refused: String? = null
    private var job: Job? = null

    fun opened() {
        waiting = true
        away = false
        refused = null
        note = null
    }

    fun failedToOpen() {
        note = "Couldn't open your browser. Go to ${GeminiKey.PAGE.substringAfter("//")} and copy your key."
        typing = true
    }

    /** Called as the app loses and regains focus. */
    fun focus(on: Boolean) {
        if (!waiting) return
        if (!on) away = true
        else if (away) {
            away = false
            pickUp(asked = false)
        }
    }

    /** Looks on the clipboard, because they said the key is there or because they just came back. */
    fun pickUp(asked: Boolean) = work {
        // Android hides the clipboard until the app has settled in front.
        if (!asked) delay(300)
        val key = GeminiKey.find(readClipboard())
        when {
            key != null -> if (asked || key != refused) check(key)
            asked -> {
                typing = true
                note = "There's no key on your clipboard. Copy it first, or type it here."
            }
            else -> note = "I couldn't see a key yet. Copy it on Google's page and come back, or tap Paste my key."
        }
    }

    fun connect(key: String) = work { if (key.isNotBlank()) check(key.trim()) }

    fun disconnect() {
        job?.cancel()
        reset()
        save("")
    }

    private suspend fun check(key: String) {
        checking = true
        note = null
        try {
            // A key made seconds ago can take a moment to start working.
            for (attempt in 1..TRIES) try {
                coach.check(key)
                break
            } catch (e: CoachException) {
                if (!e.badKey || attempt == TRIES) throw e
                delay(2000)
            }
            reset()
            save(key)
        } catch (e: CoachException) {
            refused = key.takeIf { e.badKey }
            note = if (e.badKey) "Google didn't accept that key. Copy the whole key and try again." else e.message
        } finally {
            checking = false
        }
    }

    private fun reset() {
        waiting = false
        typing = false
        note = null
    }

    private fun work(block: suspend () -> Unit) {
        if (job?.isActive == true) return
        job = scope.launch { block() }
    }

    private companion object {
        const val TRIES = 3
    }
}
