package io.quickpitch.core

import kotlin.random.Random

data class Prompt(val mode: Mode, val topic: String, val stance: String?)

/** Deals random topics without repeating one until its mode has run out. */
class TopicBag(private val random: Random = Random.Default) {
    private val decks = mutableMapOf<String, ArrayDeque<String>>()
    private val last = mutableMapOf<String, String>()
    private var lists = emptyMap<String, List<String>>()
    private val made = mutableMapOf<String, ArrayDeque<String>>()

    /** Deals from [topics], by mode id, from now on. Modes that aren't in there keep the topics they came with. */
    fun use(topics: Map<String, List<String>>) {
        for (mode in Modes.all) if (topics[mode.id] != lists[mode.id]) decks.remove(mode.id)
        lists = topics
    }

    /** Deals [topics] next, before going back to the usual ones. They were made to order, so they come in the order given. */
    fun add(mode: Mode, topics: List<String>) { made[mode.id] = ArrayDeque(topics) }

    /** The mode that still has made to order topics to deal, if any. */
    val ordered: Mode? get() = made.entries.firstOrNull { it.value.isNotEmpty() }?.let { Modes.byId(it.key) }

    private fun topicsOf(mode: Mode) = lists[mode.id] ?: mode.topics

    fun draw(mode: Mode): Prompt {
        made[mode.id]?.removeFirstOrNull()?.let { return Prompt(mode, it, mode.stances.randomOrNull(random)) }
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
