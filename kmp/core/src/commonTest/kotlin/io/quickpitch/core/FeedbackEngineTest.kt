package io.quickpitch.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lays words out at a steady rate, with "|" standing for a one-second pause and "||" for a four-second one. */
internal fun speak(text: String, wpm: Int = 145, start: Float = 0.5f): Pair<List<Word>, List<Int>> {
    val step = 60f / wpm
    var at = start
    val words = mutableListOf<Word>()
    for (token in text.split(' ', '\n').filter { it.isNotBlank() }) {
        when (token) {
            "|" -> at += 1f
            "||" -> at += 4f
            else -> { words += Word(token, at, at + step * .85f); at += step }
        }
    }
    val levels = List((at * LEVELS_PER_SEC).toInt() + 1) { i ->
        val t = i.toFloat() / LEVELS_PER_SEC
        val word = words.firstOrNull { t in it.start..(it.start + step) }
        if (word == null) 12 else 55 + ((t / 3).toInt() % 3) * 8
    }
    return words to levels
}

private fun take(text: String, mode: String = "business", wpm: Int = 145, target: Int? = null, marks: List<Mark> = emptyList()): Take {
    val (words, levels) = speak(text, wpm)
    val elapsed = levels.size.toFloat() / LEVELS_PER_SEC
    return Take(mode, "Topic", null, target ?: elapsed.toInt(), elapsed, words, levels, marks)
}

private const val GOOD = """
imagine you lose your phone tonight | what would you do first |
the problem is that two million phones go missing every year and only eight percent come back | because nobody knows who to call |
so we built a tag that costs less than lunch | it helps strangers return what they find in five minutes |
we tested it with two hundred students and eighty percent got their phone back |
our customers are schools and they pay one dollar per student | that market is growing because every student carries a phone |
we are looking for three schools to join us for a pilot this june | your students will thank you
"""

class FeedbackEngineTest {
    private fun Feedback.score(name: String) = scores.first { it.name == name }

    @Test
    fun strongPitchScoresHighAndCoversEveryPart() {
        val feedback = FeedbackEngine.review(take(GOOD))
        assertEquals(emptyList(), feedback.metrics.sectionsMissed)
        assertEquals(0, feedback.metrics.fillerTotal, feedback.metrics.fillers.toString())
        assertTrue(assertNotNull(feedback.overall) >= 80, feedback.toString())
        assertTrue(feedback.strengths.isNotEmpty())
        assertEquals(3, feedback.questions.toSet().size)
    }

    @Test
    fun fillersAndMissingAskPullTheScoreDown() {
        val weak = "um so my name is ana and um i think maybe the thing is like really good you know and um it is basically a thing that uh does stuff and i guess people might use it um yeah"
        val good = assertNotNull(FeedbackEngine.review(take(GOOD)).overall)
        val feedback = FeedbackEngine.review(take(weak))
        assertTrue(assertNotNull(feedback.overall) < good - 25, "weak ${feedback.overall} good $good")
        assertEquals(4, feedback.metrics.fillers["um"])
        assertTrue("Ask" in feedback.metrics.sectionsMissed)
        assertTrue("um" in feedback.score(ScoreNames.CLARITY).tip)
        assertTrue(feedback.focus.isNotBlank() && feedback.drill.isNotBlank())
    }

    @Test
    fun paceIsMeasuredWithoutDeadAir() {
        assertEquals(10, FeedbackEngine.review(take(GOOD.replace("|", ""), wpm = 145)).score(ScoreNames.PACE).value)
        assertTrue(FeedbackEngine.review(take(GOOD, wpm = 230)).score(ScoreNames.PACE).tip.startsWith("Slow down"))
        val gaps = FeedbackEngine.review(take(GOOD.replaceFirst("|", "||").replaceFirst("money", "||")))
        assertEquals(1, gaps.metrics.deadAir)
        assertTrue(gaps.metrics.longestPause in 3.5f..4.6f, "${gaps.metrics.longestPause}")
        assertTrue(gaps.metrics.wpm in 110..150, "${gaps.metrics.wpm}")
    }

    @Test
    fun adviceNeverComesWithAPerfectScore() {
        for (wpm in 100..200) for (target in listOf(30, 60, 120)) {
            FeedbackEngine.review(take(GOOD, wpm = wpm, target = target)).scores.forEach { assertTrue(it.tip.isEmpty() || (it.value ?: 0) < 10, "$wpm $target $it") }
        }
    }

    @Test
    fun nothingIsScoredThatWasNotHeard() {
        val silent = FeedbackEngine.review(Take("debate", "Topic", "For", 60, 58f))
        assertNull(silent.overall)
        assertEquals(10, silent.score(ScoreNames.TIMING).value)
        assertTrue(silent.scores.filter { it.name != ScoreNames.TIMING }.all { it.value == null })

        val room = FeedbackEngine.review(Take("debate", "Topic", "For", 60, 58f, levels = List(580) { 20 + it % 3 }))
        assertNull(room.score(ScoreNames.DELIVERY).value)

        // Turned up, a noisy room looks a lot like someone talking with long gaps.
        val noisy = FeedbackEngine.review(Take("business", "Topic", null, 60, 58f, levels = List(580) { if (it / 45 % 2 == 0) 70 + it % 9 else it % 4 }))
        assertTrue(noisy.scores.filter { it.name != ScoreNames.TIMING }.all { it.value == null })
        assertEquals(emptyList(), noisy.metrics.slips)
        assertTrue("microphone" in noisy.focus, noisy.focus)

        val few = FeedbackEngine.review(take("just a few words here"))
        assertNull(few.overall)
        assertTrue("5 words" in few.headline)
    }

    @Test
    fun timingFollowsTheClock() {
        fun timing(elapsed: Float) = FeedbackEngine.review(Take("business", "T", null, 100, elapsed)).score(ScoreNames.TIMING)
        assertEquals(10, timing(95f).value)
        assertTrue(timing(50f).value!! <= 4)
        assertTrue(timing(150f).value!! <= 3)
        assertTrue("0:50" in timing(150f).tip)
        // The same good words, stopped a quarter of the way in, are not ready for anyone.
        assertTrue(FeedbackEngine.review(take(GOOD, target = 200)).overall!! <= 65)
    }

    @Test
    fun everyModeCanBeScored() {
        for (mode in Modes.all) {
            assertEquals(100, mode.weights.values.sum(), mode.id)
            assertEquals(1f, mode.sections.map { it.share }.sum(), .001f, mode.id)
            assertEquals(mode.topics.size, mode.topics.toSet().size, mode.id)
            assertTrue(mode.defaultDuration in mode.durations, mode.id)
            assertNotNull(FeedbackEngine.review(take(GOOD, mode.id)).overall, mode.id)
            // Cues are compared with normalized words, so they must survive normalization themselves.
            mode.sections.flatMap { it.cues }.forEach { assertEquals(it, tokens(it).joinToString(" "), mode.id) }
        }
    }

    @Test
    fun comparesSpeechWithTheMaterial() {
        val deck = Material(
            "m", "Deck", MaterialKind.Slides, 0,
            listOf(
                Segment("Lost phones", "Two million phones missing every year"),
                Segment("Competitors", "Apple Samsung Google Huawei tracking hardware ecosystems"),
                Segment("Pilot", "Three schools join this June"),
            ),
        )
        val feedback = FeedbackEngine.review(take(GOOD, marks = listOf(Mark(0, 0f), Mark(1, 10f), Mark(2, 15f), Mark(0, 40f))), deck)
        assertEquals(listOf(1), feedback.metrics.skippedSegments)
        assertTrue(feedback.metrics.scriptCoverage!! in 40..75, "${feedback.metrics.scriptCoverage}")
        assertEquals(5f, feedback.metrics.segmentSeconds[1])
        assertEquals(25f, feedback.metrics.segmentSeconds[2])
    }
}

class SpeechTest {
    @Test
    fun likeAndYouKnowAreOnlyFillersWhenTheyDoNoWork() {
        fun fillers(text: String) = findFillers(tokens(text)).counts
        assertEquals(emptyMap(), fillers("I like it. It looks like rain. It's like a library for tools. Do you know what kind of app this is?"))
        assertEquals(mapOf("like" to 2, "you know" to 1), fillers("It was like really like good, you know"))
    }

    @Test
    fun numbersCountOncePerFigure() {
        assertEquals(1, countEvidence(tokens("two hundred and fifty thousand people")))
        assertEquals(0, countEvidence(tokens("no one knows")))
        assertEquals(3, countEvidence(tokens("for example 40 percent of them paid ten dollars")))
    }

    @Test
    fun bagDealsEveryTopicBeforeRepeating() {
        val bag = TopicBag(kotlin.random.Random(7))
        val mode = Modes.debate
        val first = List(mode.topics.size) { bag.draw(mode) }
        assertEquals(mode.topics.toSet(), first.map { it.topic }.toSet())
        assertTrue(first.map { it.stance }.toSet() == setOf("For", "Against"))
        assertTrue(bag.draw(mode).topic != first.last().topic)
    }

    @Test
    fun levelMeterDoesNotDependOnBufferSize() {
        val audio = ShortArray(16000) { (kotlin.math.sin(it * .1) * 8000).toInt().toShort() }
        fun levels(chunk: Int) = buildList {
            val meter = LevelMeter(16000) { add(it) }
            audio.toList().chunked(chunk).forEach { meter.accept(it.toShortArray(), it.size) }
        }
        assertEquals(10, levels(1600).size)
        assertEquals(levels(1600), levels(777))
        assertTrue(levels(1600).all { it in 70..80 }, levels(1600).toString())
    }
}

class ScriptFollowerTest {
    private val script = "Imagine you lose your phone tonight. What would you do first? We built a tag that helps strangers return what they find.".split(' ')

    @Test
    fun followsThroughMisheardWordsAndSkips() {
        val follower = ScriptFollower(script)
        assertEquals(3, follower.update(listOf("imagine", "you", "lose")))
        assertEquals(6, follower.update(listOf("imagine", "you", "lose"), listOf("your", "foam", "tonight")))
        // The skipped question: "we built" is found further on.
        assertEquals(13, follower.update("imagine you lose your phone tonight we built".split(' ')))
        assertEquals(13, follower.update("imagine you lose your phone tonight we built um well you see".split(' ')))
    }

    @Test
    fun neverMovesBackOrPastTheEnd() {
        val follower = ScriptFollower(script)
        follower.update(script)
        assertEquals(script.size, follower.position)
        assertEquals(script.size, follower.update(script + listOf("imagine", "you")))
    }
}
