package io.quickpitch.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive

class TalkTest {
    private fun words(text: String, from: Float = 0f) = text.split(' ').mapIndexed { i, w -> Word(w, from + i * .4f, from + i * .4f + .34f) }
    private val answer = "i led a team of four students and we finished the project early"

    @Test
    fun repliesOnlyOnceTheAnswerIsOver() {
        val turn = TurnTaker(0)
        assertFalse(turn.over(Heard(), 0f))
        assertFalse(turn.over(Heard(), 60f), "Nobody has said anything yet")
        assertFalse(turn.over(Heard(words(answer)), 61f))
        assertFalse(turn.over(Heard(words(answer)), 63f))
        assertFalse(turn.over(Heard(words(answer), "on"), 63.1f), "Still talking")
        assertTrue(turn.over(Heard(words("$answer on friday")), 66f).not())
        assertTrue(turn.over(Heard(words("$answer on friday")), 68.3f))
    }

    @Test
    fun waitsLongerForSomeoneWhoIsThinking() {
        fun after(text: String, seconds: Float) = TurnTaker(0).run { over(Heard(words(text)), 0f); over(Heard(words(text)), seconds) }
        assertTrue(after(answer, 2.5f))
        assertFalse(after("well yes", 2.5f))
        assertTrue(after("well yes", 3.5f))
        assertFalse(after("$answer because", 3.5f))
        assertTrue(after("$answer because", 4.5f))
    }

    @Test
    fun anUhhKeepsTheTurnButNoiseDoesNotKeepItForever() {
        val loud = List(40) { 20 } + List(60) { 80 }
        fun after(seconds: Float, levels: List<Int>) = TurnTaker(0).run { over(Heard(words(answer), levels = levels), 0f); over(Heard(words(answer), levels = levels), seconds) }
        assertFalse(after(2.5f, loud))
        assertTrue(after(2.5f, loud + List(20) { 20 }))
        assertTrue(after(6.5f, loud))
    }

    @Test
    fun wordsFromBeforeAreNotThisAnswer() {
        val turn = TurnTaker(3)
        // The last words of the answer before become certain late.
        assertFalse(turn.over(Heard(words("one two"), "three"), 0f))
        assertFalse(turn.over(Heard(words("one two three")), 9f))
        assertEquals("four five", Heard(words("one two three four"), "five").textFrom(3))
    }

    @Test
    fun everyPartnerCanTalkWithoutGemini() {
        for (mode in Modes.all) {
            val lines = mutableListOf(Line(true, Partners.opening(mode, "Free buses")))
            repeat(4) { lines += Line(true, assertNotNull(Partners.question(mode, lines), mode.id)) }
            assertEquals(5, lines.map { it.text }.toSet().size)
        }
        val all = Modes.business.questions.map { Line(true, it) }
        assertNull(Partners.question(Modes.business, all))
    }

    @Test
    fun followsUpOnTheAnswerWithoutAConnection() {
        fun after(mode: Mode, vararg texts: String) = Partners.reply(mode, texts.mapIndexed { i, t -> Line(i % 2 == 0, t) }).orEmpty()
        assertTrue("more detail" in after(Modes.business, "Go on.", "we sell soap"))
        assertTrue("do yourself" in after(Modes.interview, "Go on.", "we planned the event together and then we made our posters and we sold every ticket"))
        assertTrue("number" in after(Modes.business, "Go on.", "our refill station is cheaper and much better for the sea than the shops near the school"))
        val full = "we tested it with two hundred students and eighty percent came back because it costs less than lunch"
        assertTrue(after(Modes.business, "Go on.", full) in Modes.business.questions)
        // One follow-up, then on to something new.
        val probe = after(Modes.business, "Go on.", "we sell soap")
        assertTrue(after(Modes.business, "Go on.", "we sell soap", probe, "we just do") in Modes.business.questions)
    }

    @Test
    fun readsWhatGeminiSays() {
        val coach = AiCoach { _, _, _ -> error("offline") }
        fun body(text: String) = """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(text)}}]}}]}"""
        assertEquals("Four students? What did you do?", coach.parseLine(body("\"Four students? What did you do?\"")))
        assertEquals("Plain text works too.", coach.parseLine(body("*Plain* text works too.")))
        assertNull(coach.parseLine(body("\"\"")))
        assertNull(coach.parseLine("{}"))
    }

    @Test
    fun thePromptKeepsTheConversationAndTakesTheOtherSide() {
        val prompt = talkPrompt(TalkPlan("debate", "Ban homework", "For", 5), listOf(Line(true, "Go first."), Line(false, answer)))
        assertTrue("Speaker: $answer" in prompt)
        assertTrue("question 2 of 5" in prompt)
        assertTrue("argues \"For\", and you argue the opposite" in prompt)
    }

    @Test
    fun waitingForAReplyIsNotASlip() {
        val first = words("$answer because we planned every week for example in march we saved ten days")
        val gapStart = first.last().end
        val second = words("i would ask for help sooner because it cost us two weeks and i learned that from you", gapStart + 6f)
        val all = first + second
        val levels = List((all.last().end * LEVELS_PER_SEC).toInt()) { i -> val t = i / LEVELS_PER_SEC.toFloat(); if (t > gapStart && t < gapStart + 6f) 5 else 70 }
        val pitch = Take("interview", "Shop manager", null, 60, 25f, all, levels)
        val alone = FeedbackEngine.review(pitch)
        val talk = FeedbackEngine.review(pitch.copy(turns = listOf(gapStart + 2.5f, all.last().end)))
        assertEquals(1, alone.metrics.deadAir)
        assertEquals(0, talk.metrics.deadAir)
        assertTrue(talk.metrics.wpm in 130..160, "${talk.metrics.wpm}")
        assertEquals(listOf(ScoreNames.PACE, ScoreNames.CLARITY, ScoreNames.PERSUASION, ScoreNames.DELIVERY), talk.scores.map { it.name })
        assertNotNull(talk.overall)
    }
}
