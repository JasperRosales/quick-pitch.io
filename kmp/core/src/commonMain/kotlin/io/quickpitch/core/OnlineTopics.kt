package io.quickpitch.core

import kotlin.time.Duration.Companion.hours
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps [bag] filled from topics.md at the top of the repository, so new topics reach people without an app update.
 * Offline, it uses the last list it got. Before there is one, the bag deals the topics in [Modes].
 */
class OnlineTopics(private val http: Http, private val store: Store, private val bag: TopicBag) {
    private val turn = Mutex()
    private var opened = false
    private var saved: String? = null
    private var checked: TimeSource.Monotonic.ValueTimeMark? = null

    /** Call it whenever the app comes to the front. It only goes online now and then. */
    suspend fun refresh() = turn.withLock {
        if (!opened) {
            opened = true
            quietly {
                saved = store.read(FILE)?.decodeToString()
                saved?.let(::parse)?.takeIf { it.isNotEmpty() }?.let(bag::use)
            }
        }
        if (checked?.let { it.elapsedNow() < 6.hours } == true) return@withLock
        quietly {
            val reply = http.send(URL, emptyMap(), null)
            // Public Wi-Fi can answer with a sign-in page, which has no topics in it.
            val topics = if (reply.status == 200) parse(reply.body) else emptyMap()
            if (topics.isEmpty()) return@quietly
            checked = TimeSource.Monotonic.markNow()
            bag.use(topics)
            if (reply.body != saved) {
                saved = reply.body
                store.write(FILE, reply.body.encodeToByteArray())
            }
        }
    }

    /** There are always topics to fall back on, so nobody needs to hear about a problem here. */
    private inline fun quietly(block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val URL = "https://raw.githubusercontent.com/JasperRosales/quick-pitch.io/main/topics.md"
        private const val FILE = "topics.md"

        /** Longer ones don't fit on a small phone. */
        const val LONGEST = 60

        /** With fewer than this, a mode repeats itself so soon that its built-in topics are better. */
        const val FEWEST = 5

        /** Reads a heading for each mode with a bulleted topic per line, by mode id. It skips whatever it can't use. */
        fun parse(text: String): Map<String, List<String>> {
            if (text.length > 200_000) return emptyMap()
            val found = mutableMapOf<String, MutableMap<String, String>>()
            var mode: Mode? = null
            for (line in text.lineSequence().map { it.trim() }) {
                if (line.startsWith('#')) {
                    val name = line.trim('#', ' ')
                    mode = Modes.all.firstOrNull { it.name.equals(name, ignoreCase = true) }
                } else if (mode != null && line.isNotEmpty() && line.first() in "-*+•–—") {
                    val topic = line.drop(1).trim()
                    // A doubled mark is a ruler or bold text.
                    if (topic.length in 3..LONGEST && topic.first() != line.first()) found.getOrPut(mode.id) { linkedMapOf() }.getOrPut(topic.lowercase()) { topic }
                }
            }
            return found.mapValues { it.value.values.toList() }.filterValues { it.size >= FEWEST }
        }
    }
}
