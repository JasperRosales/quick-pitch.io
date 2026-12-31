@file:OptIn(ExperimentalTestApi::class)

package io.quickpitch.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.FileStore
import io.quickpitch.core.Heard
import io.quickpitch.core.Http
import io.quickpitch.core.HttpReply
import io.quickpitch.core.MicProblem
import io.quickpitch.core.PitchMic
import io.quickpitch.core.Speaker
import io.quickpitch.core.TalkPlan
import io.quickpitch.core.Word
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private val ANSWERS = listOf(
    "i ran the school canteen for two years and i led a team of six students because the old one had closed",
    "we cut the waiting time from twenty minutes to five because i moved the drinks to a second table",
    "i would ask the cooks sooner because they told me about the broken oven in march and i lost three days",
)

/** Gives one answer each time the microphone opens, then says nothing more. */
private class AnsweringMic(private val scope: CoroutineScope, private val problem: MicProblem? = null) : PitchMic {
    override val heard = MutableStateFlow(Heard())
    var live = false
    private var turn = 0
    private var job: Job? = null

    override suspend fun prepare() = true
    override suspend fun start(audioKey: String?): MicProblem? = problem
    override fun pause() {
        live = false
        job?.cancel()
    }

    override fun resume() {
        live = true
        val words = ANSWERS[turn++ % ANSWERS.size].split(' ')
        job = scope.launch {
            for (word in words) {
                delay(15)
                val now = heard.value
                val at = now.levels.size / 10f
                heard.value = now.copy(words = now.words + Word(word, at, at + .35f), levels = now.levels + listOf(60, 75, 65, 70))
            }
            while (true) {
                delay(100)
                heard.value = heard.value.let { it.copy(levels = it.levels + 10) }
            }
        }
    }

    override suspend fun stop(): Heard { pause(); return heard.value }
}

private object NoPlayer : AudioPlayer {
    override suspend fun load(key: String) = false
    override fun play() = Unit
    override fun pause() = Unit
    override fun seek(seconds: Float) = Unit
    override val position = 0f
    override val playing = false
    override fun release() = Unit
}

class TalkFlowTest {
    private val folder = Files.createTempDirectory("quickpitch").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val said = mutableListOf<String>()
    private val sent = mutableListOf<String>()

    @AfterTest
    fun clean() { folder.deleteRecursively() }

    private fun app(mic: PitchMic = AnsweringMic(scope), speaker: Speaker = Speaker { said += it; true }, status: Int = 200) = AppState(
        Platform(
            FileStore(folder), mic, NoPlayer,
            Http { url, _, body ->
                if (!url.endsWith(":generateContent")) return@Http HttpReply(404, "")
                sent += body.orEmpty()
                HttpReply(status, """{"candidates":[{"content":{"parts":[{"text":"\"Reply number ${sent.size}. What happened then?\""}]}}]}""")
            },
            { null }, speaker = speaker,
        ) { "31 Dec 2026" },
        scope, splash = false,
    )

    private fun ComposeUiTest.waitFor(text: String, millis: Long = 8000) = waitUntil("\"$text\" on screen", millis) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    /** Spout never stands still, so the test clock is stepped by hand. */
    private fun ComposeUiTest.step(what: String, millis: Long = 20_000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + millis
        while (!done()) {
            assertTrue(System.currentTimeMillis() < end, "Waited too long for $what")
            mainClock.advanceTimeBy(16)
            Thread.sleep(8)
        }
    }

    private fun ComposeUiTest.shot(name: String) {
        repeat(40) { mainClock.advanceTimeBy(16) }
        saveShot(name)
    }

    @Test
    fun thePartnerRepliesByItselfUntilTheEnd() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app()
        setContent { App(app) }
        waitFor("Quick pitch")
        saveShot("70-home")
        app.update { it.copy(geminiKey = "k") }
        onNodeWithText("Live Q&A").performClick()
        waitFor("Start talking")
        onNodeWithText("Interview").performScrollTo().performClick()
        waitFor("Interviewer")
        onNodeWithContentDescription("Which job is it for?").performTextInput("Canteen manager")
        // Having a key isn't the same as choosing to go online.
        waitFor("Nothing you say is sent anywhere")
        saveShot("71-talk-setup")
        onNodeWithText("Gemini").performScrollTo().performClick()
        onNodeWithText("3").performScrollTo().performClick()
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithText("Start talking").performClick()
        step("the talk") { app.screen is Screen.Talk }
        val run = assertIs<Screen.Talk>(app.screen).run
        step("the first answer") { run.phase == TalkRun.Phase.Listening && run.heard.value.words.size > 12 }
        shot("72-talk-listening")
        // From here on, nobody touches anything.
        step("the first reply") { said.size == 2 }
        shot("73-talk-reply")
        step("the feedback", 40_000) { app.screen is Screen.Review }
        mainClock.autoAdvance = true
        waitFor("Fix this next")
        saveShot("74-talk-review")
        onNodeWithText("The conversation").performScrollTo()
        saveShot("75-talk-lines")

        assertEquals(2, sent.size)
        assertTrue("old one had closed" in sent[0] && "Canteen manager" in sent[0])
        assertTrue("drinks to a second table" in sent[1])
        assertEquals(listOf("Reply number 1. What happened then?", "Reply number 2. What happened then?"), said.subList(1, 3))
        val session = app.library.sessions.value.single()
        assertEquals(ANSWERS, session.talk.filter { !it.partner }.map { it.text })
        assertEquals(7, session.talk.size)
        assertEquals(3, session.take.turns.size)
        assertEquals(0, session.feedback.metrics.deadAir)
        assertNotNull(session.feedback.overall)
        runOnIdle { app.repeat(session) }
        assertEquals(Screen.TalkSetup("interview", "Canteen manager"), app.screen)
    }

    @Test
    fun losingTheConnectionOnlyCostsOneTry() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app(status = 429)
        setContent { App(app) }
        waitFor("Quick pitch")
        app.update { it.copy(geminiKey = "k") }
        waitForIdle()
        mainClock.autoAdvance = false
        val plan = TalkPlan("business", "Refill stations", null, 5, online = true)
        app.talk(plan)
        app.talk(plan)
        assertEquals(2, app.depth)
        step("two more questions") { said.size == 3 }
        assertEquals(1, sent.size)
        assertTrue("runs on your device" in assertNotNull(app.notice))
        assertIs<Screen.Talk>(app.screen).run.finish()
        step("the feedback") { app.screen is Screen.Review }
        assertEquals(2, app.library.sessions.value.single().take.turns.size)
    }

    @Test
    fun nothingIsSentUnlessGeminiWasChosen() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app()
        setContent { App(app) }
        waitFor("Quick pitch")
        app.update { it.copy(geminiKey = "k") }
        waitForIdle()
        mainClock.autoAdvance = false
        app.talk(TalkPlan("interview", "Canteen manager", null, 3))
        step("the feedback", 40_000) { app.screen is Screen.Review }
        assertTrue(sent.isEmpty())
        assertEquals(4, said.size)
    }

    @Test
    fun pausingStopsTheVoiceAndResumingAsksAgain() = runDesktopComposeUiTest(width = 412, height = 892) {
        var talking = false
        val mic = AnsweringMic(scope)
        val app = app(mic, Speaker { said += it; talking = true; try { awaitCancellation() } finally { talking = false } })
        setContent { App(app) }
        waitFor("Quick pitch")
        mainClock.autoAdvance = false
        app.talk(TalkPlan("sales", "Umbrellas", null, 3))
        step("the voice") { talking }
        assertFalse(mic.live, "It must not hear itself")
        val run = assertIs<Screen.Talk>(app.screen).run
        run.pause()
        step("silence") { !talking }
        assertEquals(TalkRun.Phase.Paused, run.phase)
        run.resume()
        step("the voice again") { talking }
        assertEquals(said[0], said[1])
        app.back()
        step("silence again") { !talking }
        assertEquals(Screen.Home, app.screen)
        assertTrue(app.library.sessions.value.isEmpty())
    }

    @Test
    fun withoutAMicrophoneItSaysWhy() = runDesktopComposeUiTest(width = 892, height = 412) {
        val app = app(AnsweringMic(scope, MicProblem.Denied))
        setContent { App(app) }
        waitFor("Quick pitch")
        saveShot("76-home-sideways")
        mainClock.autoAdvance = false
        app.talk(TalkPlan("story", "A goodbye", null, 3))
        step("the reason") { onAllNodesWithText("Microphone access is off", substring = true).fetchSemanticsNodes().isNotEmpty() }
        shot("77-talk-blocked")
        onNodeWithText("Go back").performClick()
        step("home") { app.screen == Screen.Home }
        assertTrue(said.isEmpty())
    }
}
