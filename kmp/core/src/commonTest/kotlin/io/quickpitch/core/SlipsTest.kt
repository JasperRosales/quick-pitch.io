package io.quickpitch.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive

/** Lays out [text] as [speak] does, except that "~" is half a second of "uhh" and "?word" is one the engine was only guessing at. */
private fun said(text: String): Take {
    val step = 60f / 145
    var at = .5f
    val words = mutableListOf<Word>()
    val sounds = mutableListOf<Sound>()
    val quiet = mutableListOf<ClosedFloatingPointRange<Float>>()
    for (token in text.split(' ', '\n').filter { it.isNotBlank() }) {
        when {
            token == "|" -> { quiet += at..at + 1f; at += 1f }
            token == "||" -> { quiet += at..at + 4f; at += 4f }
            token == "~" -> { sounds += Sound(at, at + .5f); at += .55f }
            else -> { words += Word(token.removePrefix("?"), at, at + step * .85f, unsure = token[0] == '?'); at += step }
        }
    }
    val levels = List((at * LEVELS_PER_SEC).toInt() + 5) { i ->
        val t = (i + .5f) / LEVELS_PER_SEC
        if (t < .5f || t > at || quiet.any { t in it }) 12 else 55 + ((t / 3).toInt() % 3) * 8
    }
    val elapsed = levels.size.toFloat() / LEVELS_PER_SEC
    return Take("business", "Free buses for students", null, elapsed.toInt(), elapsed, words, levels, sounds = sounds, melody = 7f)
}

private fun Feedback.score(name: String) = scores.first { it.name == name }

private const val CLEAN = """
Imagine you miss the last bus tonight. | The problem is that two thousand students walk home in the dark, because the fare is too high. |
So we built a free bus that runs until midnight. | It helps you get home in ten minutes. |
We tested it for a month, and eighty percent of riders felt safer. | Our customers are schools, and they pay one dollar per student. |
We are looking for three schools to join us this June. | Will yours be the first?
"""

class SlipsTest {
    @Test
    fun anUhhIsNeverPraisedAsAPause() {
        val clean = FeedbackEngine.review(said(CLEAN))
        val stuck = FeedbackEngine.review(said(CLEAN.replace(". |", ". | ~").replace("the ", "~ the ")))
        assertTrue(clean.score(ScoreNames.DELIVERY).value!! >= 9 && "end of a thought" in clean.score(ScoreNames.DELIVERY).finding, clean.score(ScoreNames.DELIVERY).toString())
        assertEquals(10, clean.score(ScoreNames.CLARITY).value)
        assertEquals(0, clean.metrics.hesitations)

        assertTrue(stuck.metrics.fillers.getValue("uhh") >= 8, stuck.metrics.fillers.toString())
        assertEquals(0, stuck.metrics.beats)
        assertTrue(stuck.score(ScoreNames.DELIVERY).value!! <= 5, stuck.score(ScoreNames.DELIVERY).toString())
        assertTrue("got stuck" in stuck.score(ScoreNames.DELIVERY).finding)
        assertTrue(stuck.score(ScoreNames.CLARITY).value!! <= 3 && "\"uhh\"" in stuck.score(ScoreNames.CLARITY).tip, stuck.score(ScoreNames.CLARITY).toString())
        assertTrue(stuck.overall!! <= clean.overall!! - 15, "${stuck.overall} ${clean.overall}")
    }

    @Test
    fun startingOverIsASlipAndEmphasisIsNot() {
        fun repeats(text: String) = Stumbles(said(text).words, emptyList()).slips.filter { it.kind == SlipKind.Repeat }.map { it.text }
        assertEquals(listOf("the the"), repeats("I think the the bus is late"))
        assertEquals(listOf("I, I".lowercase().replace(",", "")), repeats("I, I want a bus"))
        assertEquals(listOf("it will it will"), repeats("and it will it will save you money"))
        assertEquals(listOf("we are looking we are looking"), repeats("we are looking we are looking for schools"))
        assertEquals(listOf("random random"), repeats("those random random stops"))
        assertEquals(listOf("we we we"), repeats("we we we had two weeks"))
        for (fine in listOf(
            "It was very, very late.", "no no no", "many many people", "location, location, location", "day after day after day", "more and more and more",
            "on and on and on", "We waited for the bus. The bus never came.", "I know that that matters", "nine nine nine", "Yes we can. Yes we can.",
        )) assertEquals(emptyList(), repeats(fine), fine)
        // Seconds apart, it is a return to the point.
        assertEquals(emptyList(), repeats("buses || buses matter"))
        val twice = Stumbles(said("so the the bus and the the fare").words, emptyList())
        assertEquals(listOf(1, 5), twice.indices)
    }

    @Test
    fun pausesAreJudgedByWhereTheyFall() {
        fun pauses(text: String) = said(text).let { judgePauses(it.levels, it.words, Stumbles(it.words, it.sounds)) }
        assertEquals(1, pauses("We built a bus. | It is free.").planned)
        assertEquals(1, pauses("When it rains, | you still get home.").planned)
        pauses("We built it for the | students of this town.").let {
            assertEquals(0, it.planned)
            assertEquals(1, it.hesitations)
            assertEquals("for the…", it.slips.single().text)
        }
        // Neither praised nor blamed.
        pauses("Our bus carries students | home every night.").let { assertEquals(listOf(0, 0, 1), listOf(it.planned, it.hesitations, it.all)) }
        // An "uhh", the silence after it and a restart are one moment, not three.
        assertEquals(1, pauses("We built ~ | the the bus last year for you.").hesitations)
        assertEquals(SlipKind.Gap, pauses("We built a bus. || It is free.").slips.single().kind)
        // Without punctuation, only a new clause shows that a thought had ended.
        assertEquals(1, pauses("we built a bus | it is free").planned)
        assertEquals(0, pauses("we built a bus | station near here").planned)
    }

    @Test
    fun nobodyIsBlamedForAWordTheEngineGuessed() {
        val sure = FeedbackEngine.review(said(CLEAN.replace("home", "basically basically you know home")))
        val unsure = FeedbackEngine.review(said(CLEAN.replace("home", "?basically ?basically ?you ?know home")))
        assertTrue(sure.metrics.fillerTotal > 4 && unsure.metrics.fillerTotal == 0, "${sure.metrics.fillers} ${unsure.metrics.fillers}")
        assertEquals(8, unsure.metrics.unsure)
        // Guesses still earn credit: this is the only word that gives the opening away.
        assertTrue("Hook" in FeedbackEngine.review(said(CLEAN.replace("Imagine", "?Imagine"))).metrics.sectionsHit)

        val mumbled = FeedbackEngine.review(said(CLEAN.split(' ').mapIndexed { i, word -> if (i % 2 == 0 && word.any(Char::isLetter) && '\n' !in word) "?$word" else word }.joinToString(" ")))
        assertNull(mumbled.overall)
        assertTrue("unclear" in mumbled.headline && "unclear" in mumbled.score(ScoreNames.CLARITY).finding)
        // Whether a pause came at the end of a thought depends on the same guessed words.
        assertNull(mumbled.score(ScoreNames.DELIVERY).value)
        assertEquals(emptyList(), mumbled.metrics.slips)
        assertTrue("microphone" in mumbled.focus, mumbled.focus)
    }

    @Test
    fun claimsAboutWordsAreFair() {
        // The topic has to come up.
        val topic = FeedbackEngine.review(said(CLEAN + "A bus is hope. A bus is time. A bus is safety. Buses matter. Every bus counts. One bus helps. The bus works."))
        assertTrue("bus" !in topic.score(ScoreNames.CLARITY).finding, topic.score(ScoreNames.CLARITY).finding)
        assertEquals(emptyMap(), findFillers(tokens("It actually works")).counts)
        assertEquals(mapOf("actually" to 2), findFillers(tokens("It actually works and I actually use it")).counts)
        assertEquals(0, countEvidence(tokens("There are three reasons. Number one, students study here.")))
        assertEquals(2, countEvidence(tokens("Three schools joined. A study found it works.")))
        // One "because" isn't an argument, and "you know" isn't talking to anyone.
        val debate = FeedbackEngine.review(said("Homework is bad because it takes time away from sleep and family and play and sport and rest for every single child in town").copy(modeId = "debate"))
        assertTrue("Argument" in debate.metrics.sectionsMissed)
    }

    @Test
    fun everySlipSaysWhenItHappened() {
        val take = said("We built ~ a bus for the | the students, you know, | and it is um free. || It runs all night for you and me and them.")
        val slips = FeedbackEngine.review(take).metrics.slips
        assertEquals(slips.sortedBy { it.start }, slips)
        assertEquals(setOf(SlipKind.Sound, SlipKind.Filler, SlipKind.Repeat, SlipKind.Gap), slips.map { it.kind }.toSet())
        assertTrue(slips.all { it.start in 0f..take.elapsedSec && it.end >= it.start })
        assertEquals(take.sounds.single().start, slips.first().start)
        // A long "um" that was also written down is still one.
        val um = take.words.first { it.text == "um" }
        assertEquals(1, Stumbles(take.words, listOf(Sound(um.start, um.end + .3f))).slips.count { it.kind == SlipKind.Sound })
    }

    @Test
    fun geminiCannotPutWordsInAnyonesMouth() = runTest {
        val take = said(CLEAN.replace("midnight", "?midnight"))
        val session = Session("a", 0, false, take, FeedbackEngine.review(take))
        var sent = ""
        val answer = """{"scores":[
            {"category":"Clarity","quote":"runs until midnight","feedback":"Plain words.","improve":"Say \"home by ten\" instead.","score":7},
            {"category":"Persuasiveness","quote":"we have a million happy riders","feedback":"It opens well. You said \"we have a million riders\", which is vague. The \"eighty percent of riders\" figure works.","improve":"","score":14}
        ],"summary":"Strong start."}"""
        val review = AiCoach { _, _, body -> sent = body.orEmpty(); HttpReply(200, """{"candidates":[{"content":{"parts":[{"text":${JsonPrimitive(answer)}}]}}]}""") }.review(session, "key")
        assertEquals(listOf("runs until midnight", ""), review.scores.map { it.quote })
        assertEquals("It opens well. The \"eighty percent of riders\" figure works.", review.scores[1].finding)
        assertEquals("Say \"home by ten\" instead.", review.scores[0].tip)
        assertEquals(10, review.scores[1].value)
        assertTrue("[midnight" in sent && "never comment on voice" in sent && "Delivery" !in sent)
    }
}

class VoiceTest {
    private val random = Random(1)

    /** A voice made of pulses through three resonances. [mouth] and [note] say how each moment sounds, or null for silence. */
    private fun voice(seconds: Float, volume: Float = .2f, sound: (Float) -> Pair<Triple<Float, Float, Float>, Float>?): ShortArray {
        val out = FloatArray((seconds * 16000).toInt())
        val memory = Array(3) { FloatArray(2) }
        var phase = 0f
        for (i in out.indices) {
            val now = sound(i / 16000f)
            var value = (random.nextFloat() - .5f) * .002f
            if (now != null) {
                phase += now.second / 16000f
                if (phase >= 1f) { phase -= 1f; value += 1f }
                listOf(now.first.first, now.first.second, now.first.third).forEachIndexed { k, formant ->
                    val r = exp(-PI * (60 + 30 * k) / 16000).toFloat()
                    val next = value + 2 * r * cos(2 * PI * formant / 16000).toFloat() * memory[k][0] - r * r * memory[k][1]
                    memory[k][1] = memory[k][0]
                    memory[k][0] = next
                    value = next * (1 - r)
                }
            }
            out[i] = value
        }
        val top = out.maxOf(::abs)
        return ShortArray(out.size) { (out[it] / top * volume * 32767).toInt().toShort() }
    }

    private val schwa = Triple(550f, 1200f, 2500f)

    /** Mouth and pitch both on the move, as in running speech. */
    private fun talking(t: Float) = Triple(500 + 250 * sin(t * 19), 1500 + 600 * sin(t * 13 + 1), 2600 + 200 * sin(t * 17)) to 120 * (1 + .15f * sin(t * 7))

    @Test
    fun aHeldSoundIsFoundAndSpeechIsLeftAlone() {
        val words = listOf(Word("one", 0f, .9f), Word("two", .9f, 1.9f), Word("three", 3.1f, 4f), Word("four", 4f, 5f))
        val sound = voice(5f) { t -> if (t in 2.1f..2.8f) schwa to 118f else if (t in 1.95f..3.1f) null else talking(t) }
        val meter = VoiceMeter()
        // Any size of buffer will do.
        var at = 0
        while (at < sound.size) { val n = minOf(1 + random.nextInt(3000), sound.size - at); meter.accept(sound.copyOfRange(at, at + n)); at += n }
        val found = meter.sounds(words, finished = true).single()
        assertTrue(abs(found.start - 2.1f) < .12f && abs(found.end - 2.8f) < .12f, "$found")
        // The words that explain it may still be on their way.
        assertEquals(emptyList(), meter.sounds(words.take(2), finished = false))
        assertEquals(1, meter.sounds(words, finished = false).size)

        val fluent = VoiceMeter().apply { accept(voice(5f, sound = ::talking)) }
        assertEquals(emptyList(), fluent.sounds(List(10) { Word("word", it * .5f, it * .5f + .5f) }, finished = true))
        // A whole sentence that the engine missed isn't one long "uhh".
        assertEquals(emptyList(), fluent.sounds(List(4) { Word("word", it * .5f, it * .5f + .5f) }, finished = true))
        assertEquals(emptyList(), VoiceMeter().sounds(words, finished = true))
    }

    @Test
    fun wordsMadeUpForAnUhhAreDropped() {
        val heard = Heard(listOf(Word("sell", 0f, .4f), Word("a", .5f, .6f, true), Word("liar", .6f, 1f, true), Word("tomatoes", 1.2f, 1.6f, true)), sounds = listOf(Sound(.45f, 1.05f)))
        assertEquals(listOf("sell", "tomatoes"), heard.settled().words.map { it.text })
    }

    @Test
    fun melodyTellsAFlatVoiceFromALivelyOne() {
        val words = List(24) { Word("word", it * .5f, it * .5f + .5f) }
        fun melody(range: Float) = VoiceMeter().apply { accept(voice(12f) { t -> Triple(500 + 200 * sin(t * 4), 1400f, 2500f) to 120 * (1 + range * sin(t * 2)) }) }.melody(words)!!
        assertTrue(melody(.02f) < 2f, "${melody(.02f)}")
        assertTrue(melody(.3f) in 7f..12f, "${melody(.3f)}")
        assertNull(VoiceMeter().melody(words))
    }

    @Test
    fun aQuietVoiceIsTurnedUpAndKeepsItsShape() {
        fun strength(samples: ShortArray) = sqrt(samples.sumOf { it.toDouble() * it } / samples.size) / 32768
        val volumes = listOf(.01f, .05f, .5f).map { loud ->
            val samples = voice(6f, loud) { t -> if (t % 1 > .7f) null else talking(t) }
            val volume = Volume(16000)
            val out = samples.toList().chunked(1600).flatMap { block -> block.toShortArray().also { volume.even(it) }.toList() }.toShortArray()
            assertTrue(out.none { it == Short.MAX_VALUE || it == Short.MIN_VALUE })
            strength(out.copyOfRange(16000 * 3, out.size))
        }
        assertTrue(volumes.max() / volumes.min() < 1.6, "$volumes")

        val silence = ShortArray(1600)
        Volume(16000).even(silence)
        assertTrue(silence.all { it == 0.toShort() })
        val levels = listOf(.01f, .4f).map { loud -> LevelMeter(16000) { }.apply { accept(voice(4f, loud) { t -> if (t % 1 > .7f) null else talking(t) }, 64000) }.evened() }
        assertTrue(levels[0].zip(levels[1]).count { (a, b) -> b > 40 && abs(a - b) > 4 } <= 2, "$levels")
    }
}
