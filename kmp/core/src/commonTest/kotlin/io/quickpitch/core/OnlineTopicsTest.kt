package io.quickpitch.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class OnlineTopicsTest {
    private val files = mutableMapOf<String, ByteArray>()
    private val store = object : Store {
        override suspend fun list(folder: String) = emptyList<String>()
        override suspend fun read(key: String) = files[key]
        override suspend fun write(key: String, bytes: ByteArray) { files[key] = bytes }
        override suspend fun delete(key: String) { files.remove(key) }
    }

    private fun list(mode: String, vararg topics: String) = "# Topics\n- Not a topic, just advice\n\n## $mode\n\n" + topics.joinToString("\n") { "- $it" }
    private val five = arrayOf("One thing", "Two things", "Three things", "Four things", "Five things")
    private fun TopicBag.all(mode: Mode, count: Int) = List(count) { draw(mode).topic }.toSet()

    @Test
    fun readsWhatPeopleActuallyType() {
        val text = "\uFEFF# Topics\r\n- advice\r\n## debate \r\n-No space\r\n* Star\r\n  • Indented dot\r\n– A phone's long dash\r\n- Star\r\n-----\r\n- star\r\n**Bold**\r\nplain words\r\n- " +
            "x".repeat(OnlineTopics.LONGEST + 1) + "\r\n- \r\n- Last one\r\n## Cooking\r\n- Not a mode\r\n## Story ##\r\n- Too few"
        assertEquals(mapOf("debate" to listOf("No space", "Star", "Indented dot", "A phone's long dash", "Last one")), OnlineTopics.parse(text))
        assertTrue(OnlineTopics.parse("<html><h1>Sign in to the Wi-Fi</h1></html>").isEmpty())
        assertTrue(OnlineTopics.parse("").isEmpty())
    }

    @Test
    fun newTopicsReplaceTheOldOnesAndOtherModesKeepTheirs() = runTest {
        val bag = TopicBag()
        bag.draw(Modes.sales)
        OnlineTopics({ _, _, _ -> HttpReply(200, list("Sales", *five)) }, store, bag).refresh()
        assertEquals(five.toSet(), bag.all(Modes.sales, 5))
        assertTrue(bag.decoys(Modes.sales, 20).all { it in five })
        assertEquals(Modes.story.topics.toSet(), bag.all(Modes.story, Modes.story.topics.size))
    }

    @Test
    fun theLastListWorksOffline() = runTest {
        OnlineTopics({ _, _, _ -> HttpReply(200, list("Sales", *five)) }, store, TopicBag()).refresh()
        val bag = TopicBag()
        OnlineTopics({ _, _, _ -> error("No internet") }, store, bag).refresh()
        assertEquals(five.toSet(), bag.all(Modes.sales, 5))
    }

    @Test
    fun aBadAnswerChangesNothing() = runTest {
        OnlineTopics({ _, _, _ -> HttpReply(200, list("Sales", *five)) }, store, TopicBag()).refresh()
        for (bad in listOf(HttpReply(404, "404: Not Found"), HttpReply(200, "<html>Sign in</html>"), HttpReply(500, list("Sales", *five.map { "$it, wrong" }.toTypedArray())))) {
            val bag = TopicBag()
            OnlineTopics({ _, _, _ -> bad }, store, bag).refresh()
            assertEquals(five.toSet(), bag.all(Modes.sales, 5))
        }
    }

    @Test
    fun itAsksOnceInAWhileButTriesAgainAfterAProblem() = runTest {
        var asked = 0
        val online = OnlineTopics({ url, _, body ->
            assertEquals(OnlineTopics.URL to null, url to body)
            if (++asked == 1) error("No internet") else HttpReply(200, list("Sales", *five))
        }, store, TopicBag())
        repeat(4) { online.refresh() }
        assertEquals(2, asked)
    }

    @Test
    fun blockedStorageDoesNotStopTheDownload() = runTest {
        val blocked = object : Store {
            override suspend fun list(folder: String) = error("Blocked")
            override suspend fun read(key: String) = error("Blocked")
            override suspend fun write(key: String, bytes: ByteArray) = error("Blocked")
            override suspend fun delete(key: String) = error("Blocked")
        }
        val bag = TopicBag()
        OnlineTopics({ _, _, _ -> HttpReply(200, list("Sales", *five)) }, blocked, bag).refresh()
        assertEquals(five.toSet(), bag.all(Modes.sales, 5))
    }
}
