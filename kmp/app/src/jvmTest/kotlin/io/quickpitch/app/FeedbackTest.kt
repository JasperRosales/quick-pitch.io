@file:OptIn(ExperimentalTestApi::class)

package io.quickpitch.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import io.quickpitch.core.AiFeedback
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.FeedbackEngine
import io.quickpitch.core.FileStore
import io.quickpitch.core.Heard
import io.quickpitch.core.Http
import io.quickpitch.core.HttpReply
import io.quickpitch.core.LEVELS_PER_SEC
import io.quickpitch.core.Library
import io.quickpitch.core.PitchMic
import io.quickpitch.core.Score
import io.quickpitch.core.Session
import io.quickpitch.core.Sound
import io.quickpitch.core.Take
import io.quickpitch.core.Theme
import io.quickpitch.core.Word
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking

/** "~" is an "uhh", "|" a pause, "||" a long one, and a "?" marks a word the engine was only guessing at. */
private const val HESITANT = """
Imagine you miss the last bus tonight. | ~ The problem is that that two thousand students ~ walk home in the | the dark, because, you know, the fare is too high. |
~ So we built a free bus that basically runs until midnight. | It will it will help you get ?homes in ten minutes. ||
We tested it for a month, and basically ~ eighty percent of ?riddles felt safer. | We are looking for three schools to um join us this June.
"""

private fun hesitant(): Take {
    var at = .5f
    val words = mutableListOf<Word>()
    val sounds = mutableListOf<Sound>()
    val quiet = mutableListOf<ClosedFloatingPointRange<Float>>()
    for (token in HESITANT.split(' ', '\n').filter { it.isNotBlank() }) when (token) {
        "|" -> { quiet += at..at + 1f; at += 1f }
        "||" -> { quiet += at..at + 4f; at += 4f }
        "~" -> { sounds += Sound(at, at + .5f); at += .55f }
        else -> { words += Word(token.removePrefix("?"), at, at + .35f, unsure = token[0] == '?'); at += .41f }
    }
    val levels = List((at * LEVELS_PER_SEC).toInt() + 5) { i -> if (quiet.any { (i + .5f) / LEVELS_PER_SEC in it }) 12 else 50 + (i * 37) % 30 }
    return Take("business", "Free night buses for students", null, 60, at, words, levels, sounds = sounds, melody = 7f)
}

class FeedbackTest {
    private val folder = Files.createTempDirectory("quickpitch").toFile()

    @AfterTest
    fun clean() { folder.deleteRecursively() }

    private object NoMic : PitchMic {
        override val heard = MutableStateFlow(Heard())
        override suspend fun prepare() = true
        override suspend fun start(audioKey: String?) = null
        override fun pause() = Unit
        override fun resume() = Unit
        override suspend fun stop() = Heard()
    }

    private class Tape : AudioPlayer {
        val seeks = mutableListOf<Float>()
        override suspend fun load(key: String) = true
        override fun play() { playing = true }
        override fun pause() { playing = false }
        override fun seek(seconds: Float) { seeks += seconds; position = seconds }
        @Volatile override var position = 0f
        @Volatile override var playing = false
        override fun release() = Unit
    }

    private fun ComposeUiTest.open(tape: Tape, theme: Theme, text: Float): Session {
        val app = AppState(Platform(FileStore(folder), NoMic, tape, Http { _, _, _ -> HttpReply(200, "") }, { null }) { "26 Dec 2026" }, CoroutineScope(SupervisorJob() + Dispatchers.Main))
        val take = hesitant()
        val ai = AiFeedback(listOf(Score("Clarity", 6, "The idea is plain, but the numbers come late.", "Open with \"two thousand students walk home in the dark\".", "two thousand students walk home")), "Strong problem, buried ask.")
        val session = Session("a", 1, false, take, FeedbackEngine.review(take), hasAudio = true, ai = ai)
        waitUntil("the library", 5000) { app.ready }
        // The same topic, scored by the rules before this version.
        val old = session.copy(id = "old", createdAt = 0, feedback = session.feedback.copy(overall = 95, rules = 1))
        runBlocking { app.library.save(old); app.library.save(session) }
        app.update { it.copy(theme = theme) }
        setContent { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, text)) { App(app) } }
        waitUntil("the home screen", 8000) { app.screen == Screen.Home }
        runOnIdle { app.open(Screen.Review("a", fresh = false)) }
        waitUntil("the feedback", 8000) { onAllNodesWithText("Fix this next").fetchSemanticsNodes().isNotEmpty() }
        return session
    }

    @Test
    fun everySlipCanBeHeardAgain() = runDesktopComposeUiTest(width = 412, height = 892) {
        val tape = Tape()
        val session = open(tape, Theme.Light, 1f)
        saveShot("60-feedback")
        assertTrue(onAllNodesWithText("from last time", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(session.feedback.overall!! < 70, "${session.feedback.overall}")
        onNodeWithText("Long silence").performScrollTo()
        saveShot("61-slips")
        val restart = session.feedback.metrics.slips.first { it.text == "it will it will" }
        onNodeWithText("it will it will", substring = true).performScrollTo().performClick()
        assertEquals(restart.start - 1.5f, tape.seeks.last(), .01f)
        assertTrue(tape.playing)
        // It stops by itself just after the slip.
        tape.position = restart.end + 1.6f
        waitUntil("the end of the slip", 5000) { !tape.playing }
        onNodeWithText("Faded: words that were hard to make out.", substring = true).performScrollTo().assertIsDisplayed()
        saveShot("62-transcript")
        onNodeWithText("“two thousand students walk home”").performScrollTo().assertIsDisplayed()
        onNodeWithText("Try this:", substring = true).performScrollTo()
        saveShot("63-gemini")
    }

    @Test
    fun itFitsSmallScreensAndLargeText() {
        for ((name, theme, text) in listOf(Triple("64-small-large-text", Theme.Light, 1.6f), Triple("65-small-dark", Theme.Dark, 1f))) runDesktopComposeUiTest(width = 340, height = 700) {
            open(Tape(), theme, text)
            saveShot("$name-a")
            onNodeWithText("Tap a time to hear it.").performScrollTo()
            saveShot("$name-b")
            onNodeWithText("What was heard").performScrollTo()
            saveShot("$name-c")
        }
    }
}
