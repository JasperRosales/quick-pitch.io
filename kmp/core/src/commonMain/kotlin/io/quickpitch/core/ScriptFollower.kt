package io.quickpitch.core

/**
 * Finds the speaker's place in a script from what the recogniser hears, so the teleprompter can follow the
 * voice instead of a fixed speed. It tolerates misheard words, ad-libs and small skips.
 */
class ScriptFollower(script: List<String>) {
    private val words = script.map(::normalize)

    /** Number of script words already said. */
    var position = 0
        private set

    private var settled = 0
    private var consumed = 0

    /** [spoken] are the confirmed words so far; [partial] is the phrase still being recognised. */
    fun update(spoken: List<String>, partial: List<String> = emptyList()): Int {
        while (consumed < spoken.size) {
            consumed++
            settled = advance(settled, spoken, consumed)
        }
        // Partials change under us, so they only move the visible place, never the settled one.
        var ahead = settled
        val all = spoken + partial
        for (end in spoken.size + 1..all.size) ahead = advance(ahead, all, end)
        position = maxOf(position, ahead)
        return position
    }

    private fun advance(from: Int, heard: List<String>, end: Int): Int {
        val word = normalize(heard[end - 1])
        if (word.isEmpty()) return from
        for (i in from until minOf(from + NEAR, words.size)) if (words[i] == word) return i + 1
        // Further ahead a single word proves nothing: "the" is everywhere. Two in a row is a real jump.
        val before = heard.getOrNull(end - 2)?.let(::normalize) ?: return from
        for (i in from + NEAR until minOf(from + FAR, words.size)) if (words[i] == word && words[i - 1] == before) return i + 1
        return from
    }

    private companion object {
        const val NEAR = 4
        const val FAR = 60
    }
}
