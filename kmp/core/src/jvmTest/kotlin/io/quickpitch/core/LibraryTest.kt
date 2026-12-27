package io.quickpitch.core

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

class LibraryTest {
    private val folder = Files.createTempDirectory("quickpitch").toFile()
    private val store = FileStore(folder)

    @AfterTest
    fun clean() { folder.deleteRecursively() }

    private fun session(id: String, at: Long, topic: String = "Topic"): Session {
        val (words, levels) = speak("we built a thing because people struggle and two hundred students asked us for help with it today so join us please")
        val take = Take("business", topic, null, 60, 20f, words, levels)
        return Session(id, at, true, take, FeedbackEngine.review(take))
    }

    @Test
    fun everythingSurvivesARestartAndABrokenFile() = runBlocking {
        val library = Library(store)
        val material = Material("m1", "Deck", MaterialKind.Slides, 5, listOf(Segment("A", "b", "c")))
        library.save(material)
        library.save(session("a", 1))
        library.save(session("b", 2))
        library.save(session("c", 3, "Other"))
        library.save(Settings(theme = Theme.Dark, geminiKey = "k"))
        File(folder, "sessions/zzz.json").writeText("{ not json")

        val again = Library(store).also { it.load() }
        assertEquals(listOf(material), again.materials.value)
        assertEquals(listOf("c", "b", "a"), again.sessions.value.map { it.id })
        assertEquals(session("a", 1), again.sessions.value.last())
        assertEquals(Theme.Dark, again.settings.value.theme)
        assertEquals("a", again.previous(again.sessions.value[1])?.id)
        assertEquals(null, again.previous(again.sessions.value[0]))
    }

    @Test
    fun aFullDiskDoesNotLoseThePitch() = runBlocking {
        File(folder, "sessions").writeText("a file where the folder should be")
        val library = Library(store)
        assertFailsWith<java.io.IOException> { library.save(session("a", 1)) }
        assertEquals("a", library.sessions.value.single().id)
    }

    @Test
    fun deletingAPitchDeletesItsRecording() = runBlocking {
        val library = Library(store)
        val session = session("a", 1)
        library.save(session)
        store.write(Library.audioKey("a"), ByteArray(4))
        library.delete(session)
        assertTrue(library.sessions.value.isEmpty())
        assertFalse(store.file(Library.audioKey("a")).exists())
    }

    @Test
    fun coachSendsTheTranscriptAndReadsTheAnswer() = runBlocking {
        val session = session("a", 1)
        var sent = ""
        var headers = emptyMap<String, String>()
        val answer = """{"scores":[{"category":"Clarity","score":7,"feedback":"Clear."},{"category":"Delivery","score":14,"feedback":"Fast."}],"summary":"Good."}"""
        val coach = AiCoach { _, h, body -> sent = body.orEmpty(); headers = h; HttpReply(200, """{"candidates":[{"content":{"parts":[{"text":${Json.encodeToString(answer)}}]}}]}""") }
        val feedback = coach.review(session, " key ")
        assertEquals("key", headers["x-goog-api-key"])
        assertTrue("we built a thing" in sent)
        assertEquals(listOf(7, 10), feedback.scores.map { it.value })
        assertEquals("Good.", feedback.summary)

        assertEquals("AQ.Ab8RN6K_x-4aaaaaaaaaaaaaaaaaaaa", GeminiKey.find("GEMINI_API_KEY=AQ.Ab8RN6K_x-4aaaaaaaaaaaaaaaaaaaa\n"))
        assertEquals("AIza" + "b".repeat(35), GeminiKey.find(" AIza" + "b".repeat(35)))
        assertEquals(null, GeminiKey.find("see you at 5, room AQ.12"))
        assertTrue(assertFailsWith<CoachException> { AiCoach { _, _, _ -> HttpReply(401, "") }.check("k") }.badKey)
        assertTrue("country" in assertFailsWith<CoachException> { AiCoach { _, _, _ -> HttpReply(400, "User location is not supported for the API use.") }.check("k") }.message!!)

        assertTrue("key" in assertFailsWith<CoachException> { AiCoach { _, _, _ -> HttpReply(400, "") }.review(session, "k") }.message!!)
        assertTrue("connection" in assertFailsWith<CoachException> { AiCoach { _, _, _ -> throw java.io.IOException() }.review(session, "k") }.message!!)
        assertTrue("read" in assertFailsWith<CoachException> { AiCoach { _, _, _ -> HttpReply(200, "{}") }.review(session, "k") }.message!!)
    }
}
