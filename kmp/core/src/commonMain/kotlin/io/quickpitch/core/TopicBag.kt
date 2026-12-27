package io.quickpitch.core

import kotlin.random.Random

data class Prompt(val mode: Mode, val topic: String, val stance: String?)

/** Deals random topics without repeating one until its mode has run out. */
class TopicBag(private val random: Random = Random.Default) {
    private val decks = mutableMapOf<String, ArrayDeque<String>>()
    private val last = mutableMapOf<String, String>()
    private var lists = emptyMap<String, List<String>>()

    /** Deals from [topics], by mode id, from now on. Modes that aren't in there keep the topics they came with. */
    fun use(topics: Map<String, List<String>>) {
        for (mode in Modes.all) if (topics[mode.id] != lists[mode.id]) decks.remove(mode.id)
        lists = topics
    }

    private fun topicsOf(mode: Mode) = lists[mode.id] ?: mode.topics

    fun draw(mode: Mode): Prompt {
        val deck = decks.getOrPut(mode.id) { ArrayDeque() }
        if (deck.isEmpty()) {
            deck.addAll(topicsOf(mode).shuffled(random))
            // A fresh shuffle may start with the topic just dealt.
            if (deck.first() == last[mode.id]) deck.addLast(deck.removeFirst())
        }
        val topic = deck.removeFirst()
        last[mode.id] = topic
        return Prompt(mode, topic, mode.stances.randomOrNull(random))
    }

    /** Topics that fly past while the reel spins. */
    fun decoys(mode: Mode, count: Int): List<String> = List(count) { topicsOf(mode).random(random) }
}
