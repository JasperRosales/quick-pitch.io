@file:OptIn(ExperimentalTestApi::class)

package io.quickpitch.app

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.FileStore
import io.quickpitch.core.Heard
import io.quickpitch.core.HttpReply
import io.quickpitch.core.MicProblem
import io.quickpitch.core.PitchMic
import io.quickpitch.core.Store
import io.quickpitch.core.Theme
import io.quickpitch.core.Word
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

private const val SPEECH = "imagine you lose your phone tonight um what would you do first the problem is that two million phones go missing every year and only eight percent " +
    "come back because nobody knows who to call so we built a tag that costs less than lunch it helps strangers return what they find you know in five minutes " +
    "we tested it with two hundred students and eighty percent got their phone back our customers are schools and they pay one dollar per student " +
    "we are looking for three schools to join us for a pilot this june"

/** Says [SPEECH] at a set speed, so a two-minute pitch can be tested in seconds. */
private class ScriptedMic(private val scope: CoroutineScope, private val problem: MicProblem? = null) : PitchMic {
    override val heard = MutableStateFlow(Heard())
    private var job: Job? = null
    private var paused = true

    override suspend fun prepare() = true
    override suspend fun start(audioKey: String?): MicProblem? {
        if (problem != null) return problem
        heard.value = Heard()
        val words = SPEECH.split(' ')
        job = scope.launch {
            var tick = 0
            while (true) {
                delay(10)
                if (paused) continue
                tick++
                val now = heard.value
                val said = words.take(tick / 4).mapIndexed { i, w -> Word(w, i * .4f, i * .4f + .34f) }
                heard.value = now.copy(words = said, levels = now.levels + (45 + (tick * 37) % 40))
            }
        }
        return null
    }
    override fun pause() { paused = true }
    override fun resume() { paused = false }
    override suspend fun stop(): Heard { job?.cancel(); return heard.value }
}

private object Silent : AudioPlayer {
    override suspend fun load(key: String) = true
    override fun play() = Unit
    override fun pause() = Unit
    override fun seek(seconds: Float) = Unit
    override val position = 0f
    override val playing = false
    override fun release() = Unit
}

class AppFlowTest {
    private val folder = Files.createTempDirectory("quickpitch").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val gemini = """{"candidates":[{"content":{"parts":[{"text":"{\"scores\":[{\"category\":\"Clarity\",\"score\":8,\"feedback\":\"Plain words.\"}],\"summary\":\"The pilot ask is strong.\"}"}]}}]}"""

    @AfterTest
    fun clean() { folder.deleteRecursively() }

    private fun app(problem: MicProblem? = null, store: Store = FileStore(folder)) = AppState(
        Platform(store, ScriptedMic(scope, problem), Silent, { _, _, _ -> HttpReply(200, gemini) }) { "26 Dec 2026" }, scope,
    )

    private fun ComposeUiTest.shot(name: String) {
        waitForIdle()
        val bitmap = onRoot().captureToImage().asSkiaBitmap()
        File("build/screens").apply { mkdirs() }.resolve("$name.png").writeBytes(assertNotNull(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)).bytes)
    }

    private fun ComposeUiTest.waitFor(text: String, millis: Long = 8000) = waitUntil("\"$text\" on screen", millis) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun ComposeUiTest.tap(text: String) = onNodeWithText(text).performClick()

    /** The stage draws continuously, so the test clock is stepped by hand there. */
    private fun ComposeUiTest.run(millis: Long) {
        val end = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < end) { mainClock.advanceTimeBy(16); Thread.sleep(8) }
    }

    @Test
    fun quickPitchFromTopicToSavedFeedback() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app()
        setContent { App(app) }
        waitFor("Quick Pitch.io")
        shot("01-home")
        onNodeWithContentDescription("Debate").performClick()
        shot("02-home-debate")
        onNodeWithContentDescription("Business").performClick()
        waitForIdle()
        mainClock.autoAdvance = false
        tap("Quick pitch")
        run(500)
        shotNow("03-reel")
        run(2500)
        onNodeWithText("to think").assertIsDisplayed()
        shotNow("04-dealt")
        onNodeWithText("Start").performClick()
        run(1500)
        shotNow("05-countdown")
        run(5500)
        onNodeWithText("Pause").performClick()
        run(500)
        shotNow("07-paused")
        val before = (app.screen as Screen.Stage).run.elapsed()
        run(600)
        assertEquals(before, (app.screen as Screen.Stage).run.elapsed())
        onNodeWithText("Resume").performClick()
        run(1500)
        shotNow("06-live")
        onNodeWithText("Finish").performClick()
        run(3500)
        mainClock.autoAdvance = true
        waitFor("Fix this next")
        shot("08-review")
        val session = app.library.sessions.value.single()
        assertNotNull(session.feedback.overall)
        assertEquals(1, session.take.pausesUsed)
        assertTrue(session.quick)

        onNodeWithText("What was heard").performScrollTo()
        shot("09-review-lower")
        app.update { it.copy(geminiKey = "k") }
        waitFor("Ask Gemini")
        onNodeWithText("Ask Gemini", substring = true).performScrollTo().performClick()
        waitFor("The pilot ask is strong.")
        onNodeWithText("The pilot ask is strong.").performScrollTo()
        shot("10-gemini")

        onNodeWithContentDescription("Close").performClick()
        tap("History")
        waitFor(session.take.topic)
        shot("11-history")
        // Everything is on disk, not just in memory.
        assertTrue(File(folder, "sessions/${session.id}.json").readText().contains("pilot ask"))
        tap(session.take.topic)
        waitFor("Fix this next")
        onNodeWithContentDescription("Delete this pitch").performClick()
        tap("Delete?")
        waitFor("No pitches yet")
        waitUntil { File(folder, "sessions").list()!!.isEmpty() }
    }

    @Test
    fun feedbackStillComesWhenNothingCanBeSaved() = runDesktopComposeUiTest(width = 412, height = 892) {
        val full = object : Store {
            override suspend fun list(folder: String): List<String> = throw IOException()
            override suspend fun read(key: String): ByteArray? = throw IOException()
            override suspend fun write(key: String, bytes: ByteArray) = throw IOException()
            override suspend fun delete(key: String) = throw IOException()
        }
        val app = app(store = full)
        setContent { App(app) }
        waitFor("won't be saved")
        mainClock.autoAdvance = false
        tap("Quick pitch")
        run(3000)
        onNodeWithText("Start").performClick()
        run(9000)
        onNodeWithText("Finish").performClick()
        run(2500)
        mainClock.autoAdvance = true
        waitFor("Fix this next")
        waitFor("Couldn't save")
        shot("12-review-unsaved")
    }

    @Test
    fun deckIsImportedFollowedAndTimedWithoutAMicrophone() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app(MicProblem.Denied)
        setContent { App(app) }
        waitFor("Quick Pitch.io")
        app.update { it.copy(theme = Theme.Dark) }
        tap("Materials")
        waitFor("Nothing here yet")
        shot("20-materials-empty")
        app.addFile(Result.success(PickedFile("photo.png", ByteArray(8)))) {}
        waitFor("isn't supported")
        shot("21-import-error")
        val deck = File("../core/src/jvmTest/resources/deck.pptx").readBytes()
        app.addFile(Result.success(PickedFile("Lost and Found.pptx", deck))) { app.open(Screen.MaterialView(it.id)) }
        waitFor("Pitch this")
        shot("22-deck")
        tap("Pitch this")
        waitFor("Follow a script or slides")
        shot("23-setup")
        mainClock.autoAdvance = false
        tap("Start")
        run(4500)
        onNodeWithContentDescription("Next slide").performClick()
        run(1200)
        onNodeWithText("2 of 3").assertIsDisplayed()
        shotNow("24-slides")
        run(4500)
        onNodeWithText("Finish").performClick()
        run(2500)
        mainClock.autoAdvance = true
        waitFor("Turn on the mic")
        shot("25-timed-only")
        val session = app.library.sessions.value.single()
        assertEquals(null, session.feedback.overall)
        assertEquals(listOf(0, 1), session.take.marks.map { it.index })
        assertTrue(session.feedback.metrics.segmentSeconds[1] > 3f)
    }

    @Test
    fun writtenScriptScrollsWithTheVoice() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app()
        setContent { App(app) }
        waitFor("Quick Pitch.io")
        tap("Materials")
        tap("Write one")
        waitFor("New script")
        onNodeWithContentDescription("Title").performTextInput("Phone tag")
        onNodeWithContentDescription("Write it the way", substring = true).performTextInput("# Hook\nImagine you lose your phone tonight. What would you do first?\n\n# Problem\nThe problem is that two million phones go missing every year, and only eight percent come back.\nBecause nobody knows who to call.\n\n# Ask\nWe are looking for three schools to join us for a pilot this June.")
        shot("30-editor")
        tap("Save")
        waitFor("Pitch this")
        tap("Pitch this")
        waitFor("Follow a script or slides")
        mainClock.autoAdvance = false
        tap("Start")
        run(4800)
        shotNow("31-prompter")
        onNodeWithContentDescription("Leave without saving").performClick()
        run(800)
        mainClock.autoAdvance = true
        waitForIdle()
        assertTrue(app.library.sessions.value.isEmpty())
        app.back(); app.back()
        waitForIdle()
        app.open(Screen.Preferences)
        waitFor("Appearance")
        shot("32-settings")
    }

    @Test
    fun wideWindowAndSmallPhone() {
        for ((name, width, height) in listOf(Triple("40-wide", 1280, 800), Triple("41-small", 340, 600))) runDesktopComposeUiTest(width, height) {
            val app = app()
            setContent { App(app) }
            waitFor("Quick Pitch.io")
            shot(name)
            onNodeWithText("Quick pitch").assertIsDisplayed()
        }
    }

    private fun ComposeUiTest.shotNow(name: String) {
        val bitmap = onRoot().captureToImage().asSkiaBitmap()
        File("build/screens").apply { mkdirs() }.resolve("$name.png").writeBytes(assertNotNull(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)).bytes)
    }
}
