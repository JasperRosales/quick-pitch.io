package io.quickpitch.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.quickpitch.core.CoachException
import io.quickpitch.core.Ear
import io.quickpitch.core.FeedbackEngine
import io.quickpitch.core.Heard
import io.quickpitch.core.LEVELS_PER_SEC
import io.quickpitch.core.Library
import io.quickpitch.core.Line
import io.quickpitch.core.MicProblem
import io.quickpitch.core.Modes
import io.quickpitch.core.Partners
import io.quickpitch.core.Session
import io.quickpitch.core.Take
import io.quickpitch.core.TalkPlan
import io.quickpitch.core.TurnTaker
import io.quickpitch.core.count
import io.quickpitch.core.settled
import io.quickpitch.core.textFrom
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One live Q&A. The partner asks out loud, listens, and replies by itself when the answer is over. The microphone is off
 * while the partner talks, so it never hears itself.
 */
class TalkRun(private val app: AppState, val plan: TalkPlan) {
    enum class Phase { Opening, Thinking, Speaking, Listening, Paused, Blocked, Saving }

    val mode = Modes.byId(plan.modeId)
    var phase by mutableStateOf(Phase.Opening)
        private set
    var problem by mutableStateOf<MicProblem?>(null)
        private set
    val lines = mutableStateListOf<Line>()
    val heard: StateFlow<Heard> get() = app.platform.mic.heard

    /** Which question this is, from 1. */
    val number: Int get() = lines.count { it.partner }.coerceIn(1, plan.questions)

    private val id = AppState.newId()
    private val turns = mutableListOf<Float>()

    /** How many words belong to earlier answers. */
    var from = 0
        private set
    private var spoken = false
    private var closing = false
    private var answered = false
    private var lost = false
    private var pauses = 0
    private var job: Job? = null

    fun begin() {
        if (job != null) return
        job = app.scope.launch {
            val keep = app.library.settings.value.keepAudio
            problem = app.platform.mic.start(if (keep) Library.audioKey(id) else null)
            app.platform.mic.pause()
            if (problem != null) phase = Phase.Blocked else converse()
        }
    }

    /** Picks up wherever the conversation was, so a pause can come at any moment. */
    private suspend fun converse() {
        while (true) {
            if (lines.lastOrNull()?.partner != true) {
                phase = Phase.Thinking
                val next = next()
                closing = next == null
                spoken = false
                lines += Line(true, next ?: Partners.CLOSING)
            }
            if (!spoken) {
                phase = Phase.Speaking
                say(lines.last().text)
                spoken = true
            }
            if (closing) return save()
            phase = Phase.Listening
            app.platform.mic.resume()
            answer()
            app.platform.mic.pause()
        }
    }

    /** What the partner says next, or null when there is nothing left to ask. */
    private suspend fun next(): String? {
        if (lines.isEmpty()) return Partners.opening(mode, plan.topic)
        if (lines.count { it.partner } >= plan.questions) return null
        val key = app.library.settings.value.geminiKey
        if (plan.online && !lost && key.isNotBlank()) {
            try {
                withTimeoutOrNull(REPLY_WAIT) { app.coach.converse(plan, lines.toList(), key) }?.let { return it }
                lose("Gemini is taking too long.")
            } catch (e: CoachException) {
                lose(e.message.orEmpty())
            }
        }
        return Partners.reply(mode, lines)
    }

    /** Carries on without a connection. Trying again before every question would keep the speaker waiting each time. */
    private fun lose(why: String) {
        lost = true
        app.notice = "$why The rest of this talk runs on your device."
    }

    private suspend fun say(text: String) {
        val reading = (text.length * READING_MILLIS).milliseconds
        // Some voices never report that they have finished.
        val aloud = withTimeoutOrNull(reading * 2 + 4.seconds) { app.platform.speaker.say(text) } ?: true
        if (!aloud) delay(reading)
        // Lets the end of it fade from the room.
        delay(ECHO_MILLIS)
    }

    private suspend fun answer() {
        answered = false
        val turn = TurnTaker(from)
        val start = app.clock.markNow()
        while (!answered && !turn.over(heard.value, start.elapsedNow().toDouble(DurationUnit.SECONDS).toFloat())) delay(100)
        // The last words are often still being worked out.
        withTimeoutOrNull(SETTLE) { heard.first { it.partial.isEmpty() } }
        take(heard.value)
    }

    /** Writes down the answer that has just been given. */
    private fun take(now: Heard) {
        val said = Ear(plan.topic, lines.joinToString(" ") { it.text }).hear(now).textFrom(from)
        from = now.count
        turns += now.levels.size / LEVELS_PER_SEC.toFloat()
        lines += Line(false, said.ifBlank { "…" })
    }

    /** For a room too noisy to notice the end of an answer, or a speaker in a hurry. */
    fun done() {
        if (phase == Phase.Listening && heard.value.count > from) answered = true
    }

    fun pause() {
        if (phase != Phase.Thinking && phase != Phase.Speaking && phase != Phase.Listening) return
        job?.cancel()
        app.platform.mic.pause()
        pauses++
        phase = Phase.Paused
    }

    fun resume() {
        if (phase == Phase.Paused) job = app.scope.launch { converse() }
    }

    fun toggle() = if (phase == Phase.Paused) resume() else pause()

    /** Ends it early. Whatever was answered still gets feedback. */
    fun finish() {
        if (phase == Phase.Opening || phase == Phase.Blocked || phase == Phase.Saving) return
        job?.cancel()
        app.platform.mic.pause()
        job = app.scope.launch { save() }
    }

    private suspend fun save() {
        phase = Phase.Saving
        val raw = app.platform.mic.stop()
        if (lines.lastOrNull()?.partner == true && !closing && raw.count > from) take(raw)
        val now = Ear(plan.topic, lines.filter { it.partner }.joinToString(" ") { it.text }).hear(raw.settled())
        val recorded = app.library.settings.value.keepAudio
        if (turns.isEmpty()) {
            if (recorded) app.forget(Library.audioKey(id))
            app.drop()
            app.notice = "You left before answering, so nothing was saved."
            return
        }
        val seconds = now.levels.size / LEVELS_PER_SEC.toFloat()
        val take = Take(
            plan.modeId, plan.topic, plan.stance, seconds.roundToInt().coerceAtLeast(1), seconds, now.words, now.levels,
            pausesUsed = pauses, sounds = now.sounds, melody = now.melody, turns = turns.toList(),
        )
        val feedback = withContext(Dispatchers.Default) { FeedbackEngine.review(take) }
        val session = Session(id, AppState.now(), false, take, feedback, hasAudio = recorded && now.levels.isNotEmpty(), talk = lines.toList())
        app.library.settings.value.let { if (it.lastMode != plan.modeId) app.update { s -> s.copy(lastMode = plan.modeId) } }
        app.saving(next = { app.replace(Screen.Review(id, fresh = true)) }) { app.library.save(session) }
    }

    /** Leaves without saving. */
    fun abandon() {
        job?.cancel()
        app.scope.launch {
            app.platform.mic.stop()
            app.forget(Library.audioKey(id))
        }
    }

    private companion object {
        const val READING_MILLIS = 60
        const val ECHO_MILLIS = 250L
        val SETTLE = 1500.milliseconds
        val REPLY_WAIT = 10.seconds
    }
}
