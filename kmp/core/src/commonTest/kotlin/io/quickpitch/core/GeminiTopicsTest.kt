package io.quickpitch.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive

class GeminiTopicsTest {
    private fun reply(text: String) = """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(text)}}]}}]}"""

    @Test
    fun itAsksForTheSubjectAndTidiesTheAnswer() = runTest {
        var sent = ""
        val coach = AiCoach { url, headers, body ->
            assertTrue(url.endsWith(":generateContent") && headers["x-goog-api-key"] == "key")
            sent = body.orEmpty()
            HttpReply(200, reply("""```json\n["A taho cart app.", "- A taho  cart app", "x", "${"long ".repeat(20)}", 7, "Rent a wok"]```"""))
        }
        assertEquals(listOf("A taho cart app", "Rent a wok"), coach.topics(Modes.business, " food\nbusiness ", "key"))
        assertTrue("food business" in sent && Modes.business.tagline in sent)
        coach.topics(Modes.debate, "", "key")
        assertTrue("this subject" !in sent)
    }

    @Test
    fun anAnswerWithoutTopicsIsReported() = runTest {
        for (body in listOf(reply("Sorry, I can't"), reply("[]"), "{}", "")) assertFailsWith<CoachException> { AiCoach { _, _, _ -> HttpReply(200, body) }.topics(Modes.sales, "", "key") }
        assertTrue(assertFailsWith<CoachException> { AiCoach { _, _, _ -> HttpReply(403, "") }.topics(Modes.sales, "", "key") }.badKey)
    }

    @Test
    fun madeToOrderTopicsComeFirstAndThenTheUsualOnes() {
        val bag = TopicBag()
        bag.draw(Modes.debate)
        bag.add(Modes.debate, listOf("One", "Two"))
        assertEquals(Modes.debate, bag.ordered)
        // A fresh list from the internet doesn't throw them away.
        bag.use(mapOf("debate" to listOf("a", "b", "c", "d", "e")))
        val first = bag.draw(Modes.debate)
        assertEquals("One", first.topic)
        assertTrue(first.stance in Modes.debate.stances)
        assertEquals("Two", bag.draw(Modes.debate).topic)
        assertEquals(null, bag.ordered)
        assertTrue(bag.draw(Modes.debate).topic in listOf("a", "b", "c", "d", "e"))
    }
}
