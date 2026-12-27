package io.quickpitch.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class TopicFileTest {
    /** Every dash under a heading should be a topic the app deals. */
    @Test
    fun theListInTheRepositoryIsUsedInFull() {
        val text = File("../../topics.md").readText()
        val topics = OnlineTopics.parse(text)
        assertEquals(Modes.all.map { it.id }.toSet(), topics.keys)
        assertEquals(text.substringAfter("\n## ").lines().count { it.startsWith("- ") }, topics.values.sumOf { it.size })
    }
}
