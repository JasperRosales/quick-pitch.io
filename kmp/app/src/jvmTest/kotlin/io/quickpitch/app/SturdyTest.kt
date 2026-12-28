@file:OptIn(ExperimentalTestApi::class)

package io.quickpitch.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.FeedbackEngine
import io.quickpitch.core.FileStore
import io.quickpitch.core.Heard
import io.quickpitch.core.Http
import io.quickpitch.core.HttpReply
import io.quickpitch.core.OnlineTopics
import io.quickpitch.core.Library
import io.quickpitch.core.MicProblem
import io.quickpitch.core.PitchMic
import io.quickpitch.core.Session
import io.quickpitch.core.Take
import io.quickpitch.core.Theme
import java.io.IOException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private object Deaf : PitchMic {
    override val heard = MutableStateFlow(Heard())
    override suspend fun prepare() = true
    override suspend fun start(audioKey: String?): MicProblem? = null
    override fun pause() = Unit
    override fun resume() = Unit
    override suspend fun stop() = Heard()
}

private object Mute : AudioPlayer {
    override suspend fun load(key: String) = false
    override fun play() = Unit
    override fun pause() = Unit
    override fun seek(seconds: Float) = Unit
    override val position = 0f
    override val playing = false
    override fun release() = Unit
}

/** Impatient taps, bad timing and updates. */
class SturdyTest {
    private val folder = Files.createTempDirectory("quickpitch").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val store = FileStore(folder)

    @AfterTest
    fun clean() { folder.deleteRecursively() }

    private fun app(http: Http = Http { _, _, _ -> throw IOException() }, updater: Updater? = null, patience: Duration = 5.minutes) =
        AppState(Platform(store, Deaf, Mute, http, { null }, updater) { "26 Dec 2026" }, scope, splash = false, patience = patience)

    private fun ComposeUiTest.waitFor(text: String) = waitUntil("\"$text\" on screen", 8000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun session(id: String) = Take("business", "A topic", null, 60, 30f).let { Session(id, 1, false, it, FeedbackEngine.review(it), hasAudio = true) }
    private val plan = Plan("business", "A topic", null, 60, quick = true)

    @Test
    fun aDoubleTapOnlyCountsOnce() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app()
        runOnIdle {
            app.open(Screen.Quick("business"))
            app.open(Screen.Quick("business"))
            assertEquals(2, app.depth)
            app.perform(plan, replacing = true)
            val first = assertIs<Screen.Stage>(app.screen).run
            app.perform(plan, replacing = true)
            app.perform(plan)
            assertEquals(first, assertIs<Screen.Stage>(app.screen).run)
            first.restart()
            val second = assertIs<Screen.Stage>(app.screen).run
            assertTrue(first !== second)
            first.restart()
            assertEquals(second, assertIs<Screen.Stage>(app.screen).run)
            assertEquals(2, app.depth)
        }
    }

    @Test
    fun aScreenOnItsWayOutIgnoresTouch() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app()
        setContent { App(app) }
        waitFor("Quick pitch")
        onNodeWithContentDescription("Settings").performClick()
        waitFor("Thinking time")
        runOnIdle { app.open(Screen.Setup("business")) }
        waitFor("Your pitch")
        mainClock.autoAdvance = false
        val spot = onNodeWithContentDescription("Back").fetchSemanticsNode().boundsInRoot.center
        fun tapThere() = onRoot().performTouchInput { click(spot) }
        tapThere()
        mainClock.advanceTimeBy(80)
        // Again before the first screen has gone. Only one step back was meant.
        tapThere()
        mainClock.advanceTimeBy(80)
        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(Screen.Preferences, app.screen)
    }

    @Test
    fun leavingDuringTheCountdownWaitsForYou() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app()
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        setContent { CompositionLocalProvider(LocalLifecycleOwner provides owner) { App(app) } }
        waitFor("Quick pitch")
        runOnIdle { app.perform(plan) }
        val run = assertIs<Screen.Stage>(app.screen).run
        waitUntil("the countdown") { run.phase == PitchRun.Phase.Countdown }
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.CREATED }
        waitUntil("the countdown to end", 8000) { run.phase != PitchRun.Phase.Countdown }
        assertEquals(PitchRun.Phase.Paused, run.phase)
        assertEquals(0f, run.elapsed())
        runOnIdle {
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
            run.resume()
            assertEquals(PitchRun.Phase.Live, run.phase)
            app.back()
        }
    }

    @Test
    fun theScreenStaysOnForAPitch() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app(patience = 5.seconds)
        setContent { App(app) }
        waitFor("Quick pitch")
        assertFalse(app.awake)
        mainClock.autoAdvance = false
        fun wait(seconds: Int) = mainClock.advanceTimeBy(seconds * 1000L)

        // While you get ready, for as long as you're still there.
        app.open(Screen.Setup("business"))
        wait(4)
        assertTrue(app.awake)
        onRoot().performTouchInput { click(Offset(206f, 60f)) }
        wait(4)
        assertTrue(app.awake)
        wait(2)
        assertFalse(app.awake)

        // On stage, however long it takes, and also after starting over.
        app.perform(plan, replacing = true)
        wait(1)
        assertTrue(app.awake)
        assertIs<Screen.Stage>(app.screen).run.restart()
        wait(12)
        assertTrue(app.awake)

        // The feedback stays readable without a touch, and a long recording plays to its end.
        runBlocking { app.library.save(session("done")) }
        assertIs<Screen.Stage>(app.screen).run.abandon()
        app.replace(Screen.Review("done", fresh = true))
        wait(4)
        assertTrue(app.awake)
        app.listening = true
        wait(6)
        assertTrue(app.awake)
        app.listening = false
        assertFalse(app.awake)
        app.home()
        wait(1)
        assertFalse(app.awake)
    }

    @Test
    fun quickChangesAreAllKept() = runBlocking {
        val library = Library(store)
        library.load()
        repeat(40) { i -> launch(Dispatchers.Default) { library.save(library.settings.value.copy(prepSeconds = i, theme = Theme.Dark)) } }
        coroutineContext.job.children.forEach { it.join() }
        val again = Library(store).also { it.load() }
        assertEquals(Theme.Dark, again.settings.value.theme)
    }

    @Test
    fun recordingsWithoutAPitchAreClearedAway() = runBlocking {
        Library(store).save(session("kept"))
        store.write(Library.audioKey("kept"), ByteArray(8))
        store.write(Library.audioKey("lost"), ByteArray(8))
        Library(store).load()
        assertEquals(listOf("kept.wav"), store.list("audio"))
    }

    @Test
    fun aDeletedPitchStaysDeleted() = runDesktopComposeUiTest {
        val answer = CompletableDeferred<HttpReply>()
        val app = app(Http { _, _, _ -> answer.await() })
        val session = session("gone")
        waitUntil("the library", 5000) { app.ready }
        runBlocking { app.library.save(session) }
        runOnIdle {
            app.askCoach(session)
            app.delete(session)
        }
        answer.complete(HttpReply(200, """{"candidates":[{"content":{"parts":[{"text":"{\"scores\":[],\"summary\":\"Good.\"}"}]}}]}"""))
        waitUntil("the answer", 5000) { app.coaching == null }
        waitUntil("the file to go", 5000) { !store.file("sessions/gone.json").exists() }
        Thread.sleep(200)
        waitForIdle()
        assertTrue(app.library.sessions.value.isEmpty())
        assertFalse(store.file("sessions/gone.json").exists())
    }

    @Test
    fun unsavedScriptsAreNotLostByAccident() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app()
        setContent { App(app) }
        waitFor("Quick pitch")
        runOnIdle { app.open(Screen.Editor(null)) }
        waitFor("New script")
        onAllNodesWithText("Write it the way", substring = true).fetchSemanticsNodes()
        onAllNodes(hasSetTextAction())[1].performTextInput("Imagine you lose your phone tonight.")
        onNodeWithContentDescription("Back").performClick()
        waitFor("This isn't saved yet")
        assertIs<Screen.Editor>(app.screen)
        saveShot("53-unsaved")
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()
        assertEquals(Screen.Home, app.screen)
        // Nothing written, nothing to warn about.
        runOnIdle { app.open(Screen.Editor(null)) }
        waitFor("New script")
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()
        assertEquals(Screen.Home, app.screen)
    }

    private class FakeUpdater(override val installs: Boolean = true, val gate: CompletableDeferred<String?> = CompletableDeferred()) : Updater {
        override val version = "1.0.9"
        override val file = "quick-pitch.apk"
        var opened = 0
        override suspend fun download(release: Release, onProgress: (Float) -> Unit): String? {
            onProgress(.4f)
            return gate.await()
        }
        override fun install() { opened++ }
    }

    private fun release(version: String, file: String = "quick-pitch.apk") = Http { url, _, body ->
        assertNull(body)
        if (url == OnlineTopics.URL) return@Http HttpReply(404, "")
        assertTrue(url.endsWith("/releases/latest"))
        HttpReply(200, """{"tag_name":"v$version","assets":[{"name":"$file","size":73400000,"digest":"sha256:ab","browser_download_url":"https://example.com/$file"}]}""")
    }

    @Test
    fun quickPitchDealsFromTheOnlineList() = runDesktopComposeUiTest(width = 360, height = 740) {
        val longest = "The longest topic allowed still has to fit on narrow phones!"
        assertEquals(OnlineTopics.LONGEST, longest.length)
        val app = app(Http { _, _, _ -> HttpReply(200, "## Business\n" + (1..5).joinToString("\n") { "- ${longest.dropLast(1)}$it" }) })
        setContent { App(app) }
        waitFor("Quick pitch")
        waitUntil("the list", 5000) { store.file("topics.md").exists() }
        // Past the spin, but not through the thinking time, which would start the pitch.
        mainClock.autoAdvance = false
        runOnUiThread { app.open(Screen.Quick("business")) }
        mainClock.advanceTimeBy(3000)
        assertEquals(1, onAllNodes(hasContentDescription(longest.dropLast(1), substring = true)).fetchSemanticsNodes().size)
        shot("53-online-topic")
    }

    @Test
    fun geminiWritesTopicsToOrder() = runDesktopComposeUiTest(width = 360, height = 740) {
        var asked = ""
        var broken = true
        val app = app(Http { url, _, body ->
            when {
                "generateContent" !in url -> HttpReply(404, "")
                broken -> HttpReply(429, "")
                else -> HttpReply(200, """{"candidates":[{"content":{"parts":[{"text":"[\"A taho cart app\",\"Rent a wok\"]"}]}}]}""").also { asked = body.orEmpty() }
            }
        })
        setContent { App(app) }
        waitFor("Quick pitch")
        mainClock.autoAdvance = false
        fun later(millis: Long) { mainClock.advanceTimeBy(millis); Thread.sleep(150); mainClock.advanceTimeBy(500) }
        runOnUiThread { app.open(Screen.Quick("business")) }
        later(3000)
        onNodeWithText("Topics from Gemini").performClick()
        later(600)
        onNodeWithText("Connect Gemini").assertIsDisplayed()
        shot("54-topics-connect")
        runOnUiThread { app.update { it.copy(geminiKey = "k") } }
        later(600)
        // The thinking time is 30 seconds, but the clock is on hold while this is open.
        later(60_000)
        assertEquals(Screen.Quick("business"), app.screen)
        onNodeWithContentDescription("Food business", substring = true).performTextInput("street food")
        shot("55-topics")
        onNodeWithText("Write topics").performClick()
        later(600)
        assertEquals("Gemini's limit is used up for now. Try again in a minute.", app.notice)
        broken = false
        onNodeWithText("Write topics").performClick()
        later(3000)
        assertTrue("street food" in asked)
        onNodeWithContentDescription("A taho cart app").assertExists()
        shot("56-topic-from-gemini")
        onNodeWithText("Another").performClick()
        later(3000)
        onNodeWithContentDescription("Rent a wok").assertExists()
        // With the panel closed again, the thinking time runs out and the pitch starts.
        later(31_000)
        assertTrue(app.screen is Screen.Stage)
    }

    @Test
    fun theBetaOnlyMovesToNewerBetas() = runDesktopComposeUiTest(width = 412, height = 892) {
        val updater = object : Updater by FakeUpdater() {
            override val version = "1.1-beta.3"
            override val beta = true
            override val file = "quick-pitch-beta.apk"
        }
        fun entry(tag: String, file: String) = """{"tag_name":"$tag","assets":[{"name":"$file","size":86000000,"browser_download_url":"https://example.com/$file"}]}"""
        val app = app(Http { url, _, _ ->
            if (url == OnlineTopics.URL) return@Http HttpReply(404, "")
            assertTrue("/releases?" in url)
            HttpReply(200, "[${entry("v1.0.9", "quick-pitch.apk")},${entry("v1.1-beta.10", "quick-pitch-beta.apk")},${entry("v1.1-beta.9", "quick-pitch-beta.apk")}]")
        }, updater)
        setContent { App(app) }
        waitFor("Update to version 1.1-beta.10")
        assertTrue(!Updates.isNewer("1.1-beta.3", "1.1-beta.3") && !Updates.isNewer("1.1-beta.2", "1.1-beta.10"))
    }

    @Test
    fun oneTapUpdates() = runDesktopComposeUiTest(width = 412, height = 892) {
        val updater = FakeUpdater()
        val app = app(release("1.0.10"), updater)
        setContent { App(app) }
        waitFor("Update to version 1.0.10")
        shot("50-update")
        onNodeWithText("Update to version 1.0.10").performClick()
        waitFor("40% of 73 MB")
        shot("51-updating")
        updater.gate.complete(null)
        waitFor("is ready")
        assertEquals(1, updater.opened)
        // Backing out of the installer leaves it one tap away.
        onNodeWithText("Version 1.0.10 is ready").performClick()
        waitForIdle()
        assertEquals(2, updater.opened)
    }

    @Test
    fun aFailedUpdateSaysWhyAndCanBeRetried() = runDesktopComposeUiTest(width = 412, height = 892) {
        val updater = FakeUpdater(gate = CompletableDeferred("The download stopped. Check your connection."))
        val app = app(release("1.1.0"), updater)
        setContent { App(app) }
        waitFor("Update to version 1.1.0")
        onNodeWithText("Update to version 1.1.0").performClick()
        waitFor("The download stopped")
        onNodeWithText("Tap to try again").assertIsDisplayed()
        assertEquals(0, updater.opened)
        onNodeWithContentDescription("Later").performClick()
        waitUntil("the bar to go", 5000) { onAllNodesWithText("Tap to try again").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theNewestVersionIsLeftAlone() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app(release("1.0.9"), FakeUpdater())
        setContent { App(app) }
        waitFor("Quick pitch")
        onNodeWithContentDescription("Settings").performClick()
        waitFor("Version 1.0.9")
        onNodeWithText("Check for updates").performScrollTo().performClick()
        waitFor("You have the newest version")
        shot("52-newest")
        assertNull(app.updates.release)
    }

    @Test
    fun anIphoneIsSentToThePage() = runDesktopComposeUiTest(width = 412, height = 892) {
        var opened: String? = null
        val app = app(release("1.0.10"), FakeUpdater(installs = false))
        setContent { CompositionLocalProvider(LocalUriHandler provides object : UriHandler { override fun openUri(uri: String) { opened = uri } }) { App(app) } }
        waitFor("Version 1.0.10 is out")
        onNodeWithText("Version 1.0.10 is out").performClick()
        assertEquals(Updates.PAGE, opened)
    }

    @Test
    fun aReleaseWithoutThisDevicesFileIsIgnored() = runDesktopComposeUiTest(width = 412, height = 892) {
        val app = app(release("2.0.0", "quick-pitch.ipa"), FakeUpdater())
        setContent { App(app) }
        waitFor("Quick pitch")
        waitForIdle()
        assertNull(app.updates.release)
        assertTrue(Updates.isNewer("1.0.10", "1.0.9") && Updates.isNewer("1.1", "1.0.9") && !Updates.isNewer("1.0.9", "1.0.9") && !Updates.isNewer("1.0.2", "1.0.10"))
    }

    private fun ComposeUiTest.shot(name: String) = saveShot(name)
}
