package io.quickpitch.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.quickpitch.core.AiCoach
import io.quickpitch.core.CoachException
import io.quickpitch.core.Library
import io.quickpitch.core.Material
import io.quickpitch.core.MaterialKind
import io.quickpitch.core.Mode
import io.quickpitch.core.Modes
import io.quickpitch.core.OnlineTopics
import io.quickpitch.core.Session
import io.quickpitch.core.Settings
import io.quickpitch.core.TalkPlan
import io.quickpitch.core.TopicBag
import io.quickpitch.core.imports.BadFileException
import io.quickpitch.core.imports.Importer
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab { Pitch, Materials, History }

/** Everything needed to walk on stage. */
data class Plan(
    val modeId: String,
    val topic: String,
    val stance: String?,
    val seconds: Int,
    val quick: Boolean,
    val material: Material? = null,
)

sealed interface Screen {
    data object Splash : Screen
    data object Home : Screen
    data class Quick(val modeId: String?) : Screen
    data class Setup(val modeId: String, val materialId: String? = null) : Screen
    data class Stage(val run: PitchRun) : Screen
    data class TalkSetup(val modeId: String, val topic: String = "") : Screen
    data class Talk(val run: TalkRun) : Screen
    data class Review(val sessionId: String, val fresh: Boolean) : Screen
    data class MaterialView(val id: String) : Screen
    data class Editor(val id: String?) : Screen
    data object Preferences : Screen

    /** The house lights are down, so everything around the app is dark too. */
    val onStage: Boolean get() = this is Stage || this is Talk
}

private const val OPENING_MS = 800L

/** App-wide state. It outlives any one screen or window, so rotating a phone never loses a pitch. */
class AppState(
    val platform: Platform,
    val scope: CoroutineScope,
    splash: Boolean = true,
    val clock: TimeSource = TimeSource.Monotonic,
    /** How long nobody has to touch the app before it counts as [idle]. */
    val patience: Duration = 5.minutes,
) {
    val library = Library(platform.store)
    val topics = TopicBag()
    private val onlineTopics = OnlineTopics(platform.http, platform.store, topics)
    internal val coach = AiCoach(platform.http)
    val gemini = GeminiLink(coach, platform.readClipboard, scope) { key -> update { it.copy(geminiKey = key) } }

    /** The installer covers the app, so it only opens by itself when nobody is in the middle of something. */
    val updates = Updates(platform.http, platform.updater, scope) { screen == Screen.Home || screen == Screen.Preferences }

    private val stack = mutableStateListOf(if (splash) Screen.Splash else Screen.Home)
    val screen: Screen get() = stack.last()
    val depth: Int get() = stack.size
    internal fun holds(depth: Int, screen: Screen) = stack.getOrNull(depth - 1) == screen
    var tab by mutableStateOf(Tab.Pitch)

    var ready by mutableStateOf(false)
        private set

    /** A one-line message shown over the current screen until dismissed. */
    var notice by mutableStateOf<String?>(null)

    /** The session waiting on Gemini, if any. */
    var coaching by mutableStateOf<String?>(null)
        private set

    /** Gemini is writing topics. */
    var inventing by mutableStateOf(false)
        private set

    /** A recording is playing. */
    var listening by mutableStateOf(false)

    /** Nobody has touched the app for a while. */
    var idle by mutableStateOf(false)

    /**
     * Whether the screen has to stay on. A pitch keeps it on however long it takes, because a phone that goes to
     * sleep cuts off the microphone. Around a pitch, while you think or read, it may sleep once you've walked away.
     */
    val awake: Boolean get() = when (screen) {
        is Screen.Stage, is Screen.Talk -> true
        is Screen.Quick, is Screen.Setup, is Screen.TalkSetup, is Screen.Review -> listening || !idle
        else -> false
    }

    init {
        scope.launch {
            val loaded = attempt { library.load() }
            ready = true
            // Private browsing can block storage. The app still works, so say what won't.
            if (!loaded) notice = "Storage is blocked here, so pitches won't be saved."
        }
    }

    /** From the splash to home. Any notice stays, since it may say that storage is blocked. */
    fun enter() {
        if (screen == Screen.Splash) stack[0] = Screen.Home
    }

    fun open(next: Screen) {
        // The second half of a double tap.
        if (next == screen) return
        notice = null
        stack += next
    }

    fun replace(next: Screen) {
        notice = null
        stack[stack.lastIndex] = next
    }

    fun back() {
        if (stack.size < 2) {
            if (tab != Tab.Pitch) tab = Tab.Pitch
            return
        }
        val run = (screen as? Screen.Stage)?.run
        // The result is a moment away, and leaving now would keep half of it.
        if (run?.phase == PitchRun.Phase.Saving) return
        run?.abandon()
        val talk = (screen as? Screen.Talk)?.run
        if (talk?.phase == TalkRun.Phase.Saving) return
        talk?.abandon()
        drop()
    }

    /** Takes the top screen away without asking it anything. */
    internal fun drop() {
        notice = null
        stack.removeAt(stack.lastIndex)
    }

    val canGoBack: Boolean get() = stack.size > 1 || tab != Tab.Pitch

    fun home(at: Tab = tab) {
        tab = at
        notice = null
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /** Runs whenever the app comes to the front. */
    fun shown() {
        updates.check(asked = false)
        scope.launch { onlineTopics.refresh() }
    }

    /** Loads the speech model while the speaker is still choosing, once the screen has finished opening. */
    fun warmUp() {
        scope.launch {
            delay(OPENING_MS)
            platform.mic.prepare()
        }
    }

    /** [from] is the pitch being started over, if any. Without it, a double tap could put two on stage at once. */
    fun perform(plan: Plan, replacing: Boolean = false, from: PitchRun? = null) {
        if ((screen as? Screen.Stage)?.run !== from) return
        from?.abandon()
        val next = Screen.Stage(PitchRun(this, plan))
        if (replacing) replace(next) else open(next)
    }

    /** Sits the speaker down for a live Q&A. The second half of a double tap finds one already going. */
    fun talk(plan: TalkPlan) {
        if (screen !is Screen.Talk) open(Screen.Talk(TalkRun(this, plan)))
    }

    fun repeat(session: Session) {
        if (session.talk.isNotEmpty()) return replace(Screen.TalkSetup(session.take.modeId, session.take.topic))
        val material = library.materials.value.firstOrNull { it.id == session.materialId }
        perform(Plan(session.take.modeId, session.take.topic, session.take.stance, session.take.targetSec, session.quick, material), replacing = true)
    }

    fun update(change: (Settings) -> Settings) {
        scope.launch { saving { library.save(change(library.settings.value)) } }
    }

    fun addFile(result: Result<PickedFile>, onAdded: (Material) -> Unit) {
        scope.launch {
            val file = result.getOrElse { notice = "That file couldn't be opened."; return@launch }
            val material = try {
                withContext(Dispatchers.Default) { Importer.import(file.name, file.bytes, newId(), now()) }
            } catch (e: BadFileException) {
                notice = e.message
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) { // A huge file can run the phone out of memory.
                notice = "That file is too big or too complicated to read."
                return@launch
            }
            saving(next = { onAdded(material) }) { library.save(material) }
        }
    }

    fun saveScript(id: String?, title: String, text: String, onSaved: (Material) -> Unit) {
        val existing = library.materials.value.firstOrNull { it.id == id }
        val segments = Importer.script(text)
        val material = Material(
            id = existing?.id ?: newId(),
            title = title.trim().ifEmpty { "Untitled script" },
            kind = MaterialKind.Script,
            createdAt = existing?.createdAt ?: now(),
            segments = segments,
            source = existing?.source.orEmpty(),
        )
        scope.launch { saving(next = { onSaved(material) }) { library.save(material) } }
    }

    fun delete(material: Material) {
        back()
        scope.launch { saving(NOT_DELETED) { library.delete(material) } }
    }

    fun delete(session: Session) {
        home(Tab.History)
        scope.launch { saving(NOT_DELETED) { library.delete(session) } }
    }

    fun askCoach(session: Session) {
        if (coaching != null) return
        coaching = session.id
        scope.launch {
            try {
                val answer = coach.review(session, library.settings.value.geminiKey)
                // Unless it was deleted while Gemini was thinking.
                if (library.sessions.value.any { it.id == session.id }) saving { library.save(session.copy(ai = answer)) }
            } catch (e: CoachException) {
                notice = e.message
            } finally {
                coaching = null
            }
        }
    }

    /** Has Gemini write topics for [mode], which are then the next ones dealt. */
    fun inventTopics(mode: Mode, subject: String, onReady: () -> Unit) {
        if (inventing) return
        inventing = true
        notice = null
        scope.launch {
            try {
                topics.add(mode, coach.topics(mode, subject, library.settings.value.geminiKey))
                onReady()
            } catch (e: CoachException) {
                notice = e.message
            } finally {
                inventing = false
            }
        }
    }

    /**
     * A full disk or blocked browser storage must be reported, not crash the app or hold up what comes [next].
     * The notice goes last, because moving to another screen clears it.
     */
    internal suspend fun saving(
        failed: String = "Couldn't save to this device. This will be gone when you close the app.",
        next: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        val saved = attempt(block)
        next()
        if (!saved) notice = failed
    }

    /** Drops a recording nobody will hear. If that fails there is nothing to tell anyone. */
    internal suspend fun forget(audioKey: String) {
        attempt { platform.store.delete(audioKey) }
    }

    private suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) { // Browser storage errors aren't Exceptions.
        false
    }

    companion object {
        private const val NOT_DELETED = "Couldn't delete that from this device, so it may come back."
        fun now(): Long = Clock.System.now().toEpochMilliseconds()
        fun newId(): String = now().toString(36) + Random.nextInt(36 * 36 * 36).toString(36).padStart(3, '0')
        fun modeOrDefault(id: String?) = Modes.byId(id.orEmpty())
    }
}
