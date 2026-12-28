package io.quickpitch.core

import kotlin.math.log10
import kotlin.math.sqrt

/** Lowercase, keeping letters, digits and inner apostrophes. */
fun normalize(word: String): String = word.lowercase().replace('’', '\'').filter { it.isLetterOrDigit() || it == '\'' }.trim('\'')

fun tokens(text: String): List<String> = text.split(Regex("[\\s\\-–—/]+")).map(::normalize).filter { it.isNotEmpty() }

/** Start indices of [phrase] in [words]. Both must already be normalized. */
fun findPhrase(words: List<String>, phrase: List<String>): List<Int> {
    if (phrase.isEmpty()) return emptyList()
    return (0..words.size - phrase.size).filter { i -> phrase.indices.all { words[i + it] == phrase[it] } }
}

/** Words that show up in every sentence and say nothing about its content. */
internal val stopWords: Set<String> = (
    "a an the and or but so if then than that this these those there here it its it's is are was were be been being am i i'm i'll i've " +
        "i'd you you're you'll your yours we we're we'll we've our ours they they're their them he she his her him my me mine us to of in on at " +
        "by for from with without about into over under out up down off as not no yes do does did don't doesn't didn't can can't could " +
        "couldn't will won't would wouldn't should shouldn't may might must have has had having just very really also too more most much many " +
        "some any all each every other another such only own same what which who whom whose when where why how because while until again " +
        "get got go going goes went come one two three like know think say said make made want need let let's well okay um uh ah er hmm"
    ).split(' ').toSet()

/** Sounds the recogniser does write down now and then. */
internal val spokenSounds = setOf("um", "uh", "uhm", "umm", "er", "erm", "ah", "hmm", "mm")
/** Each of these is fine once. Coming back to it is the habit. */
private val crutches = setOf("basically", "literally", "actually", "obviously")
private val phraseFillers = listOf("you know", "i mean", "sort of", "kind of", "or something", "and stuff", "you see", "so yeah")
private val hedgePhrases = listOf(
    "i think", "i guess", "i feel like", "maybe", "perhaps", "probably", "hopefully", "i'm not sure", "i am not sure",
    "somewhat", "in a way", "more or less", "try to", "a little bit",
)

/** Words after which "like" is doing real work: "I like", "looks like", "something like". */
private val realLikeBefore = setOf(
    "i", "you", "we", "they", "he", "she", "would", "i'd", "you'd", "we'd", "they'd", "don't", "didn't", "doesn't", "to", "people", "customers",
    "users", "students", "look", "looks", "looked", "feel", "feels", "felt", "sound", "sounds", "sounded", "seem", "seems", "taste", "tastes",
    "something", "anything", "nothing", "things", "someone", "people", "just", "more", "much", "exactly", "tools", "apps", "places", "act", "work", "works",
)
private val articles = setOf("a", "an", "the", "this", "that", "these", "those", "my", "your", "our")

class Filler(val name: String, val at: IntRange)

class Fillers(val found: List<Filler>) {
    /** Most common first. */
    val counts: Map<String, Int> = found.groupingBy { it.name }.eachCount().entries.sortedByDescending { it.value }.associate { it.key to it.value }
}

fun findFillers(words: List<String>): Fillers {
    val found = mutableListOf<Filler>()
    fun add(name: String, at: IntRange) { found += Filler(name, at) }
    for (phrase in phraseFillers) {
        val parts = phrase.split(' ')
        for (i in findPhrase(words, parts)) {
            // "do you know", "how you see", "the kind of", "this sort of" are ordinary English.
            val before = words.getOrNull(i - 1)
            if (parts[0] == "you" && before in setOf("do", "did", "if", "what", "when", "how", "that", "because", "as", "once")) continue
            if (parts[0] in setOf("kind", "sort") && (before in articles || before in setOf("what", "some", "any", "every", "one", "different"))) continue
            add(phrase, i until i + parts.size)
        }
    }
    words.forEachIndexed { i, word ->
        if (word in spokenSounds || word in crutches && words.count { it == word } > 1) add(word, i..i)
        if (word == "like" && i > 0 && words[i - 1] !in realLikeBefore && words.getOrNull(i + 1) !in articles) add("like", i..i)
    }
    return Fillers(found.sortedBy { it.at.first })
}

fun countHedges(words: List<String>): Int = hedgePhrases.sumOf { findPhrase(words, it.split(' ')).size }

private val numberWords = (
    "one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty " +
        "thirty forty fifty sixty seventy eighty ninety hundred thousand million billion percent half quarter dozen double triple"
    ).split(' ').toSet()
private val evidencePhrases = listOf(
    "for example", "for instance", "according to", "research shows", "research says", "research found", "research suggests", "our research", "my research",
    "a study", "one study", "the study", "this study", "our study", "my study", "recent study", "studies", "survey", "surveyed", "the data", "our data",
    "data shows", "evidence", "tested", "the results", "our results", "statistics", "proven", "interviewed",
)

/** "Three reasons" is a list, not a fact. */
private val listed = "reasons things points parts ways steps questions ideas topics words sides options factors sections".split(' ').toSet()

internal fun isNumber(word: String) = word in numberWords || word.any(Char::isDigit)

/** Numbers and proof phrases. A run of number words ("two hundred thousand") is one piece of evidence. */
fun countEvidence(words: List<String>): Int {
    var count = evidencePhrases.sumOf { findPhrase(words, it.split(' ')).size }
    var i = 0
    while (i < words.size) {
        var end = i
        while (end < words.size && (isNumber(words[end]) || (words[end] == "and" && end > i))) end++
        while (end > i && words[end - 1] == "and") end--
        val run = words.subList(i, end)
        // A lone "one" is almost always a pronoun, not a figure.
        if (run.isNotEmpty() && run != listOf("one") && words.getOrNull(end) !in listed && words.getOrNull(i - 1) != "number") count++
        i = maxOf(end, i + 1)
    }
    return count
}

/** A stretch of quiet, in seconds of recorded audio. */
class Silence(val start: Float, val length: Float)

/**
 * Pauses between the first and last sound. Quiet is judged against the room's own noise floor, and any
 * moment inside a recognised word counts as speech even if it was soft.
 */
fun findSilences(levels: List<Int>, words: List<Word>, minLength: Float = 0.7f): List<Silence> {
    val speech = speechFrames(levels, words)
    val first = speech.indexOf(true)
    val last = speech.lastIndexOf(true)
    if (first < 0) return emptyList()
    val result = mutableListOf<Silence>()
    var start = -1
    for (i in first..last) {
        if (!speech[i]) {
            if (start < 0) start = i
        } else if (start >= 0) {
            val length = (i - start).toFloat() / LEVELS_PER_SEC
            if (length >= minLength) result += Silence(start.toFloat() / LEVELS_PER_SEC, length)
            start = -1
        }
    }
    return result
}

fun speechFrames(levels: List<Int>, words: List<Word>): BooleanArray {
    if (levels.isEmpty()) return BooleanArray(0)
    val sorted = levels.sorted()
    val floor = sorted[sorted.size / 10]
    val loud = sorted[(sorted.size * 95 / 100).coerceAtMost(sorted.lastIndex)]
    val threshold = floor + maxOf(8, (loud - floor) / 4)
    val speech = BooleanArray(levels.size) { levels[it] >= threshold }
    for (word in words) {
        val from = (word.start * LEVELS_PER_SEC).toInt().coerceIn(0, levels.size)
        val to = (word.end * LEVELS_PER_SEC).toInt().coerceIn(from, levels.size)
        for (i in from until to) speech[i] = true
    }
    return speech
}

/** How much the volume moves from phrase to phrase: 0 is flat, 100 is lively. */
fun vocalVariety(levels: List<Int>, words: List<Word>): Int? {
    val speech = speechFrames(levels, words)
    val phrases = levels.indices.chunked(LEVELS_PER_SEC)
        .map { second -> second.filter { speech[it] }.map { levels[it] } }
        .filter { it.size >= LEVELS_PER_SEC / 2 }
        .map { it.average() }
    if (phrases.size < 5) return null
    val mean = phrases.average()
    val deviation = sqrt(phrases.sumOf { (it - mean) * (it - mean) } / phrases.size)
    return ((deviation - 1.7) / (6.5 - 1.7) * 100).toInt().coerceIn(0, 100)
}

/** The average strength of 16-bit samples, from 0 to 1. */
internal fun volume(samples: ShortArray): Float {
    var sum = 0.0
    for (sample in samples) sum += sample.toDouble() * sample
    return (sqrt(sum / samples.size) / 32768.0).toFloat()
}

/** A [volume] on a 0..100 scale covering -60..0 dBFS. */
internal fun loudness(volume: Float): Int = if (volume <= .001f) 0 else ((20 * log10(volume) + 60) / 60 * 100).toInt().coerceIn(0, 100)

/** Words a minute over the last few seconds of speech, or null until there is enough to go on. */
fun recentPace(words: List<Word>, window: Float = 15f): Int? {
    val end = words.lastOrNull()?.end ?: return null
    val recent = words.takeLastWhile { it.start >= end - window }
    val span = end - recent.first().start
    return if (span < 6f) null else (recent.size / span * 60).toInt()
}
