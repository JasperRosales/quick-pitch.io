package io.quickpitch.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.quickpitch.core.Ear
import io.quickpitch.core.FeedbackEngine
import io.quickpitch.core.Heard
import io.quickpitch.core.Library
import io.quickpitch.core.Mark
import io.quickpitch.core.MicProblem
import io.quickpitch.core.Modes
import io.quickpitch.core.Session
import io.quickpitch.core.Take
import io.quickpitch.core.settled
import kotlin.time.DurationUnit
import kotlin.time.TimeMark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One pitch, from the countdown to the saved result. */
class PitchRun(private val app: AppState, val plan: Plan) {
    enum class Phase { Opening, Countdown, Live, Paused, Saving }

    val mode = Modes.byId(plan.modeId)
    var phase by mutableStateOf(Phase.Opening)
        private set
    var count by mutableIntStateOf(COUNT_FROM)
        private set
    var problem by mutableStateOf<MicProblem?>(null)
        private set
    var slide by mutableIntStateOf(0)
        private set
    /** Straight from the microphone. Put it through [ear] before anyone sees it. */
    val heard: StateFlow<Heard> get() = app.platform.mic.heard
    val ear = Ear("${plan.topic} ${plan.stance.orEmpty()}", plan.material?.segments.orEmpty().joinToString(" ") { it.spoken })

    private val id = AppState.newId()
    private val marks = mutableListOf(Mark(0, 0f))
    private var pauses = 0
    private var banked = 0f
    private var since: TimeMark? = null
    private var job: Job? = null

    /** The app isn't on screen, so there is nobody to start the clock for. */
    private var away = false

    /** Seconds on the clock, not counting pauses. Read it inside a frame loop. */
    fun elapsed(): Float = banked + (since?.elapsedNow()?.toDouble(DurationUnit.SECONDS)?.toFloat() ?: 0f)

    fun begin() {
        if (job != null) return
        job = app.scope.launch {
            val keep = app.library.settings.value.keepAudio
            // The mic opens before the countdown so the first word isn't lost, but nothing is kept until "go".
            problem = app.platform.mic.start(if (keep) Library.audioKey(id) else null)
            app.platform.mic.pause()
            phase = Phase.Countdown
            for (n in COUNT_FROM downTo 1) {
                count = n
                delay(COUNT_MILLIS)
            }
            if (away) phase = Phase.Paused else go()
        }
    }

    private fun go() {
        app.platform.mic.resume()
        since = app.clock.markNow()
        phase = Phase.Live
    }

    fun pause() {
        if (phase != Phase.Live) return
        banked = elapsed()
        since = null
        pauses++
        app.platform.mic.pause()
        phase = Phase.Paused
    }

    /** A phone cuts the microphone off in the background, so the clock stops too. */
    fun leave() {
        away = true
        pause()
    }

    fun comeBack() { away = false }

    fun resume() {
        if (phase == Phase.Paused) go()
    }

    fun toggle() = if (phase == Phase.Paused) resume() else pause()

    fun showSlide(index: Int) {
        if (index == slide || index !in plan.material?.segments.orEmpty().indices) return
        slide = index
        if (phase == Phase.Live || phase == Phase.Paused) marks += Mark(index, elapsed()) else marks[0] = Mark(index, 0f)
    }

    fun finish() {
        if (phase != Phase.Live && phase != Phase.Paused) return
        val seconds = elapsed()
        since = null
        banked = seconds
        phase = Phase.Saving
        job = app.scope.launch {
            val heard = ear.hear(app.platform.mic.stop().settled())
            val recorded = problem == null && app.library.settings.value.keepAudio
            if (seconds < MIN_SECONDS) {
                if (recorded) app.forget(Library.audioKey(id))
                app.drop()
                app.notice = "That was under $MIN_SECONDS seconds, so it wasn't saved."
                return@launch
            }
            val take = Take(plan.modeId, plan.topic, plan.stance, plan.seconds, seconds, heard.words, heard.levels, marks.toList(), pauses, heard.sounds, heard.melody)
            val feedback = withContext(Dispatchers.Default) { FeedbackEngine.review(take, plan.material) }
            val session = Session(id, AppState.now(), plan.quick, take, feedback, plan.material?.id, plan.material?.title, recorded && heard.levels.isNotEmpty())
            app.library.settings.value.let { if (it.lastMode != plan.modeId) app.update { s -> s.copy(lastMode = plan.modeId) } }
            app.saving(next = { app.replace(Screen.Review(id, fresh = true)) }) { app.library.save(session) }
        }
    }

    /** Leaves without saving. */
    fun abandon() {
        job?.cancel()
        since = null
        app.scope.launch {
            app.platform.mic.stop()
            app.forget(Library.audioKey(id))
        }
    }

    fun restart() {
        if (phase == Phase.Saving) return
        app.perform(plan, replacing = true, from = this)
    }

    private companion object {
        const val COUNT_FROM = 3
        const val COUNT_MILLIS = 850L
        const val MIN_SECONDS = 5
    }
}
