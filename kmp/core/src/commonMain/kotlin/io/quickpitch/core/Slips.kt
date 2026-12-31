package io.quickpitch.core

import kotlinx.serialization.Serializable

@Serializable
enum class SlipKind {
    /** An "uhh", whether the recogniser wrote it down or not. */
    Sound,
    /** A real word doing no work, such as "basically". */
    Filler,
    Repeat,
    /** A stop in the middle of a phrase. */
    Hesitation,
    /** Nothing at all for several seconds. */
    Gap,
}

/** Something that broke the flow, and when, so everything the feedback claims can be checked by ear. */
@Serializable
data class Slip(val kind: SlipKind, val start: Float, val end: Float, val text: String)

/** What the feedback calls a sound that the recogniser didn't write down. */
const val SOUND_NAME = "uhh"

/** The slips of the tongue in a take. Where the engine was only guessing at a word, the speaker gets the benefit of the doubt. */
class Stumbles(words: List<Word>, sounds: List<Sound>) {
    /** The words as said, with an empty string for each one the engine wasn't sure of. */
    val sure: List<String> = words.map { word -> normalize(word.text).let { if (word.unsure && it !in spokenSounds) "" else it } }
    val slips: List<Slip>
    /** How often each filler came up, most common first. */
    val fillers: Map<String, Int>
    /** The words that would be missing from a clean take. */
    val indices: List<Int>

    init {
        val said = findFillers(sure).found
        val written = said.filter { it.name in spokenSounds }.map { words[it.at.first] }
        // A long "um" can be both written down and heard as a sound. It is still one "um".
        val unwritten = sounds.filter { sound -> written.none { it.start < sound.end + .2f && it.end > sound.start - .2f } }
        val repeats = findRepeats(words, sure)
        slips = buildList {
            unwritten.forEach { add(Slip(SlipKind.Sound, it.start, it.end, SOUND_NAME)) }
            said.forEach { add(Slip(if (it.name in spokenSounds) SlipKind.Sound else SlipKind.Filler, words[it.at.first].start, words[it.at.last].end, it.name)) }
            repeats.forEach { repeat ->
                val all = repeat.extra.first..repeat.extra.last + repeat.size
                add(Slip(SlipKind.Repeat, words[all.first].start, words[all.last].end, all.joinToString(" ") { sure[it] }))
            }
        }.sortedBy { it.start }
        fillers = slips.filter { it.kind != SlipKind.Repeat }.groupingBy { it.text }.eachCount().entries.sortedByDescending { it.value }.associate { it.key to it.value }
        indices = (said.flatMap { it.at } + repeats.flatMap { it.extra }).distinct().sorted()
    }
}

/** [extra] is every copy but the last, each [size] words long. */
internal class Repeat(val extra: IntRange, val size: Int)

/** Words said again right away because the speaker started over. "Very, very" and "day after day" are on purpose. */
internal fun findRepeats(words: List<Word>, sure: List<String>): List<Repeat> {
    fun ends(i: Int, marks: String) = words[i].text.trimEnd('"', '”', '’').lastOrNull()?.let { it in marks } == true
    fun same(a: Int, b: Int, size: Int) = b + size <= words.size &&
        (0 until size).all { sure[a + it].isNotEmpty() && sure[a + it] == sure[b + it] } &&
        words[b].start - words[b - 1].end < 2f && (a until b).none { ends(it, ".?!") }

    val result = mutableListOf<Repeat>()
    var i = 0
    while (i < words.size) {
        val size = (1..3).firstOrNull { same(i, i + it, it) }
        if (size == null) { i++; continue }
        var copies = 2
        while (same(i + (copies - 1) * size, i + copies * size, size)) copies++
        val phrase = sure.subList(i, i + size)
        val plain = phrase.all { it in stopWords }
        val deliberate = when {
            size == 1 -> phrase[0] in emphatic || isNumber(phrase[0])
            else -> phrase.last() in links || phrase.first() in links && (phrase[1] !in stopWords || phrase[1] == "on")
        } || !plain && (copies > 2 || ends(i + size - 1, ",;:"))
        if (!deliberate) result += Repeat(i until i + size * (copies - 1), size)
        i += size * (copies - 1)
    }
    return result
}

private val emphatic = "very really so too much many more most no yes never always ever again please now bye ha go wow well long far big had that".split(' ').toSet()
private val links = setOf("and", "after", "by", "upon")

/** What the quiet moments of a take were worth. */
class Pauses(
    /** Stops that a listener would take as planned. */
    val planned: Int,
    /** Every moment the speaker lost the thread: an "uhh", a restart or a stop in the middle of a phrase. */
    val hesitations: Int,
    /** Every silence, whatever it was. */
    val all: Int,
    val longest: Float,
    val gaps: List<Silence>,
    val slips: List<Slip>,
    /** The quiet between two answers in a live Q&A, when the speaker had finished or was thinking about a question. */
    val waits: List<Silence> = emptyList(),
)

/** [turns] are the moments an answer ended. The silence around each one is how a conversation works, not a slip. */
fun judgePauses(levels: List<Int>, words: List<Word>, stumbles: Stumbles, turns: List<Float> = emptyList()): Pauses {
    val (waits, silences) = findSilences(levels, words, SHORTEST_PAUSE).partition { quiet -> turns.any { it in quiet.start - .3f..quiet.start + quiet.length + .3f } }
    val punctuated = isPunctuated(words)
    val sounds = stumbles.slips.filter { it.kind == SlipKind.Sound }
    val repeats = stumbles.slips.filter { it.kind == SlipKind.Repeat }
    val lost = (sounds + repeats).map { it.start to it.end }.toMutableList()
    val gaps = mutableListOf<Silence>()
    val slips = mutableListOf<Slip>()
    var planned = 0
    for (silence in silences) {
        val start = silence.start
        val end = start + silence.length
        val before = words.indexOfLast { it.start < start + .15f }
        val mark = words.getOrNull(before)?.text?.trimEnd('"', '”', '’')?.lastOrNull()
        val stuck = sounds.any { it.start <= end + .5f && it.end >= start - .5f } || repeats.any { it.start < start && it.end > end }
        val broken = mark !in sentenceEnds && stumbles.sure.getOrNull(before) in unfinished
        val thought = !stuck && !broken && before in 0 until words.lastIndex &&
            (mark in sentenceEnds || mark in clauseEnds || stumbles.sure[before + 1] in if (punctuated) joins else clauseStarts)
        when {
            // After a finished thought, a longer silence still reads as confidence.
            silence.length >= if (thought) LONG_PAUSE else DEAD_AIR -> {
                gaps += silence
                slips += Slip(SlipKind.Gap, start, end, seconds(silence.length))
            }
            thought -> planned++
            stuck -> lost += start to end
            // A short catch of breath is nobody's mistake.
            broken && silence.length >= .7f -> {
                lost += start to end
                slips += Slip(SlipKind.Hesitation, start, end, words.subList(maxOf(0, before - 1), before + 1).joinToString(" ") { it.text.trimEnd(',') } + "…")
            }
        }
    }
    var moments = 0
    var until = Float.NEGATIVE_INFINITY
    for ((start, end) in lost.sortedBy { it.first }) {
        // An "uhh", a silence and a restart in a row are one moment of being lost.
        if (start > until + .7f) moments++
        until = maxOf(until, end)
    }
    return Pauses(planned, moments, silences.size, silences.maxOfOrNull { it.length } ?: 0f, gaps, slips, waits)
}

private const val SHORTEST_PAUSE = .5f
private const val DEAD_AIR = 2.5f
private const val LONG_PAUSE = 3.5f
private val sentenceEnds = setOf('.', '?', '!')
private val clauseEnds = setOf(',', ';', ':')

/** The recogniser on iPhone and desktop writes no punctuation, so what it heard says less about where sentences end. */
internal fun isPunctuated(words: List<Word>) = words.any { word -> word.text.lastOrNull()?.let { it in ".?!," } == true }

/** Nobody plans to stop on one of these. */
private val unfinished = "a an the my your our their its of to with from into".split(' ').toSet()

private val joins = "and but so because if when while which or".split(' ').toSet()

/** Without punctuation, the word after a pause has to show that a new thought began. */
private val clauseStarts = joins + (
    "what how why who where i we you they he she it it's this that these those there the our my your " +
        "imagine now then first second third finally today let's i'm we're they're you're"
    ).split(' ').toSet()

internal fun seconds(length: Float): String {
    val tenths = (length * 10 + .5f).toInt()
    return "${tenths / 10}.${tenths % 10} seconds"
}
