package io.quickpitch.core

/**
 * Puts right the words that speech recognition mixes up, such as "boating" for "voting". Many accents, Filipino ones among
 * them, say v like b, f like p, and th like t or d, so the sound alone can't settle it. What the pitch is about often can:
 * a word nobody expects here is swapped for the one in the topic or script that sounds the same.
 */
class Ear(topic: String, script: String = "") {
    private val expected = tokens(topic) + tokens(script)
    private val known = expected.mapTo(HashSet(), ::stem)
    private val wanted = expected.filter { it !in stopWords && it.length > 2 }.mapTo(HashSet(), ::stem)
    private val pairs = expected.map(::stem).zipWithNext().toHashSet()
    private val bySpelling = expected.filter { it !in stopWords && it.length > 3 }.associateBy(::swapped)

    private var source: List<Word>? = null
    private var words: List<Word> = emptyList()
    private var phrase = ""
    private var partial = ""

    /** The same pitch with its words put right. Cheap to call again while nothing new was said. */
    fun hear(heard: Heard): Heard {
        if (heard.words !== source) {
            source = heard.words
            val texts = fix(heard.words.map { it.text })
            words = heard.words.mapIndexed { i, word -> if (texts[i] == word.text) word else word.copy(text = texts[i], unsure = false) }
        }
        if (heard.partial != phrase) {
            phrase = heard.partial
            partial = if (phrase.isEmpty()) "" else fix(phrase.split(' ')).joinToString(" ")
        }
        return heard.copy(words = words, partial = partial)
    }

    internal fun fix(spoken: List<String>): List<String> {
        val words = spoken.map(::normalize)
        val said = expected.toHashSet().apply { addAll(words) }
        val hinted = hints.filterValues { clues -> clues.count { it in said } >= 2 }.keys.mapTo(HashSet(), ::stem)
        val likely = words.map { likely(it, hinted) }
        return spoken.mapIndexed { i, original ->
            val word = words[i]
            var meant = likely[i]
            // "In the past" is far more common than "fast", so it takes the next word of "fast fashion" to change it.
            if (meant != null && word in SoundAlikes.common) {
                val before = words.getOrNull(i - 1)?.let { stem(likely[i - 1] ?: it) }
                val after = words.getOrNull(i + 1)?.let { stem(likely[i + 1] ?: it) }
                if (before to stem(meant) !in pairs && stem(meant) to after !in pairs) meant = null
            }
            if (meant == null && stem(word) !in known) meant = SoundAlikes.unlikely[word]?.takeUnless { isName(spoken, i) } ?: number(words, i)
            if (meant == null) original else original.dressed(word, meant)
        }
    }

    /** The word from this pitch that [word] sounds like, unless [word] belongs here itself. */
    private fun likely(word: String, hinted: Set<String>): String? {
        if (word.length < 3 || word in stopWords || stem(word) in known) return null
        SoundAlikes.groups[word]?.forEach { group ->
            for (other in group) stem(other).let { if ((it in wanted || it in hinted) && it != stem(word)) return other }
        }
        return if (word.length > 3) bySpelling[swapped(word)] else null
    }

    /** A capital letter in the middle of a sentence, as in "according to Pew". */
    private fun isName(spoken: List<String>, i: Int) =
        spoken[i].firstOrNull { it.isLetterOrDigit() }?.isUpperCase() == true && i > 0 && spoken[i - 1].none { it in ".?!" }

    /** "Tree weeks" and "pipe hundred" are counted, whatever they sound like. */
    private fun number(words: List<String>, i: Int): String? {
        val number = numbers[words[i]] ?: return null
        val next = words.getOrNull(i + 1)
        // "Poor people" are more often poor than four.
        val counts = next in units || next in things && number != "four" || words.getOrNull(i - 1) == "at" && next == "in"
        return number.takeIf { counts }
    }

    private companion object {
        val numbers = mapOf("tree" to "three", "poor" to "four", "pipe" to "five", "pie" to "five")
        val units = "hundred thousand million billion percent pesos dollars years weeks months days hours minutes seconds times o'clock".split(' ').toSet()
        val things = "people students friends reasons things steps points ways parts bottles markets machines groups stores".split(' ').toSet()

        /** Words that come up in many pitches without being in the topic, and what gives them away. */
        val hints = mapOf(
            "vote" to "election elections elect elected ballot ballots government democracy candidate candidates president mayor senator citizen citizens campaign mandatory",
            "vet" to "cat cats dog dogs pet pets animal animals stray strays clinic vaccine vaccines vaccination rabies puppy kitten",
            "van" to "driver drivers deliver delivery drive passenger passengers route parking wheels vehicle vehicles",
            "fan" to "electric heat hot cool air summer blades breeze",
            "face" to "skin mask masks eyes smile wash makeup",
            "file" to "document documents computer folder folders upload laptop saved",
            "coffee" to "cup cups drink drinks milk sugar beans cafe barista tea",
            "ferry" to "port ports island islands passenger passengers boat boats sea",
            "fare" to "jeepney jeepneys bus buses passenger passengers ride rides commute commuters driver drivers taxi",
        ).mapValues { it.value.split(' ').toSet() }
    }
}

/** Keeps the capital letter and the comma of the word that was there. */
private fun String.dressed(word: String, meant: String): String {
    val from = indexOfFirst { it.isLetterOrDigit() }
    val to = indexOfLast { it.isLetterOrDigit() } + 1
    // Something inside it, like a hyphen, went missing on the way to [word], so there is nowhere to put it back.
    if (from < 0 || !substring(from, to).equals(word, ignoreCase = true)) return meant
    return substring(0, from) + (if (this[from].isUpperCase()) meant.replaceFirstChar { it.uppercase() } else meant) + substring(to)
}

private fun stem(word: String): String {
    if (word.length > 3) for (ending in endings) if (word.endsWith(ending) && word.length - ending.length >= 3) return word.dropLast(ending.length)
    return word
}

private val endings = listOf("ing", "ers", "ed", "er", "es", "s", "e")

/** Spells a word with the sounds that get mixed up written the same way. */
private fun swapped(word: String) = word.replace("ph", "p").replace("ff", "p").replace('f', 'p').replace('v', 'b').replace("th", "t").replace('z', 's')

private object SoundAlikes {
    val common = HashSet<String>()

    /** The words that sound like each word, likeliest first. A word with two pronunciations has two groups. */
    val groups: Map<String, List<List<String>>>

    /** Words that are almost certainly a mistake, and what was meant. */
    val unlikely = HashMap<String, String>()

    init {
        val found = HashMap<String, MutableList<List<String>>>()
        for (group in SOUND_ALIKES.split(',')) {
            val words = words(group).map { word -> word.removeSuffix("*").also { if (it.length < word.length) common += it } }
            for (word in words) found.getOrPut(word) { ArrayList(1) } += words
        }
        groups = found
        for (word in words(SWAPPED_SPELLINGS)) for (heard in misspellings(word)) if (heard !in unlikely) unlikely[heard] = word
        for (pair in words(RARELY_MEANT)) unlikely[pair.substringBefore('/')] = pair.substringAfter('/')
    }

    private fun words(text: String) = text.split(' ', '\n').filter { it.isNotEmpty() }

    private fun misspellings(word: String): Set<String> {
        val p = word.replace("ph", "p").replace("ff", "pp").replace('f', 'p')
        val spellings = setOf(p, word.replace('v', 'b'), p.replace('v', 'b'))
        return spellings.flatMap { listOf(it, it.replace("th", "t"), if (it.startsWith("th")) "d" + it.drop(2) else it) }
            .flatMapTo(HashSet()) { listOf(it, it.replace('z', 's')) } - word
    }
}
