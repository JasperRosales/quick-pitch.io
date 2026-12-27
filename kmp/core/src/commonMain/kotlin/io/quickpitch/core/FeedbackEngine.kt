package io.quickpitch.core

import kotlin.math.roundToInt
import kotlin.random.Random

/** Scores a take on the device. Pure and deterministic: the same take always gets the same feedback. */
object FeedbackEngine {
    /** Below this, a score would say more about the microphone than the speaker. */
    const val MIN_WORDS = 20

    fun review(take: Take, material: Material? = null): Feedback {
        val mode = Modes.byId(take.modeId)
        val words = take.words.map { normalize(it.text) }
        val metrics = measure(take, mode, words, material)
        val enough = words.size >= MIN_WORDS

        val scores = listOf(
            if (enough) pace(metrics) else unheard(ScoreNames.PACE),
            if (enough) clarity(metrics, words) else unheard(ScoreNames.CLARITY),
            if (enough) structure(metrics, mode) else unheard(ScoreNames.STRUCTURE),
            if (enough) persuasion(metrics, words) else unheard(ScoreNames.PERSUASION),
            delivery(take, metrics),
            timing(take, metrics),
            // Rounding must not call something perfect and give advice on it at once.
        ).map { if (it.value == 10 && it.tip.isNotEmpty()) it.copy(value = 9) else it }
        val measured = scores.filter { it.value != null }
        val overall = if (!enough) null else {
            val total = measured.sumOf { mode.weights.getValue(it.name) }
            val average = (measured.sumOf { mode.weights.getValue(it.name) * it.value!! } * 10.0 / total).roundToInt()
            // A brilliant 20 seconds is not a two-minute pitch, so missing the clock by a lot caps the score.
            average.coerceAtMost(50 + 5 * scores.last().value!!)
        }
        val weakest = measured.filter { it.tip.isNotEmpty() }.maxByOrNull { mode.weights.getValue(it.name) * (10 - it.value!!) }
        return Feedback(
            overall = overall,
            headline = headline(overall, take),
            scores = scores,
            strengths = measured.filter { it.value!! >= 8 && it.tip.isEmpty() }.sortedByDescending { it.value!! * mode.weights.getValue(it.name) }.take(2).map { it.finding },
            focus = weakest?.tip ?: "Nothing stands out. Try it again with a shorter clock.",
            drill = (if (weakest?.name == ScoreNames.TIMING && take.elapsedSec < take.targetSec) SHORT_DRILL else drills[weakest?.name])
                ?: "Cut the clock by a third and pitch the same idea again.",
            questions = mode.questions.shuffled(Random(take.topic.hashCode() * 31 + take.elapsedSec.toInt())).take(3),
            metrics = metrics,
        )
    }

    private fun measure(take: Take, mode: Mode, words: List<String>, material: Material?): Metrics {
        val silences = findSilences(take.levels, take.words)
        val dead = silences.filter { it.length >= DEAD_AIR }
        val fillers = findFillers(words)
        val (hit, missed) = mode.sections.partition { covers(words, mode, it) }
        val coverage = material?.let { segmentCoverage(words, it) }.orEmpty()
        return Metrics(
            words = words.size,
            wpm = wordsPerMinute(take.words, dead),
            pace = paceWindows(take.words),
            fillers = fillers.counts,
            fillerIndices = fillers.indices,
            hedges = countHedges(words),
            evidence = countEvidence(words),
            beats = silences.size - dead.size,
            deadAir = dead.size,
            longestPause = silences.maxOfOrNull { it.length } ?: 0f,
            vocalVariety = vocalVariety(take.levels, take.words),
            sectionsHit = hit.map { it.name },
            sectionsMissed = missed.map { it.name },
            scriptCoverage = coverage.filterNotNull().takeIf { it.isNotEmpty() && words.size >= MIN_WORDS }?.let { c ->
                (c.sumOf { it.said }.toFloat() / c.sumOf { it.total } * 100).roundToInt()
            },
            skippedSegments = if (words.size < MIN_WORDS || coverage.size < 2) emptyList() else {
                coverage.indices.filter { i -> coverage[i]?.let { it.total >= 5 && it.said * 4 < it.total } == true }
            },
            segmentSeconds = segmentSeconds(take, material),
        )
    }

    private fun wordsPerMinute(words: List<Word>, dead: List<Silence>): Int {
        if (words.size < 2) return 0
        val span = words.last().end - words.first().start - dead.sumOf { it.length.toDouble() }.toFloat()
        return (words.size / span.coerceAtLeast(1f) * 60).roundToInt()
    }

    private fun paceWindows(words: List<Word>): List<Int> {
        if (words.isEmpty()) return emptyList()
        val end = words.last().end
        val windows = (end / PACE_WINDOW_SEC).toInt() + 1
        val counts = IntArray(windows)
        words.forEach { counts[(it.start / PACE_WINDOW_SEC).toInt().coerceIn(0, windows - 1)]++ }
        val tail = end - (windows - 1) * PACE_WINDOW_SEC
        // A sliver of a window would show a wild rate, so it is folded away.
        return counts.toList().mapIndexedNotNull { i, count ->
            val length = if (i == windows - 1) tail else PACE_WINDOW_SEC.toFloat()
            if (length < PACE_WINDOW_SEC / 2f && windows > 1) null else (count / length.coerceAtLeast(1f) * 60).roundToInt()
        }
    }

    /** An opening only counts near the start and a close near the end; the middle can come in any order. */
    private fun covers(words: List<String>, mode: Mode, section: Section): Boolean {
        val range = when (section) {
            mode.sections.first() -> 0..(words.size * .4f).toInt()
            mode.sections.last() -> (words.size * .6f).toInt()..words.size
            else -> 0..words.size
        }
        return section.cues.any { cue -> findPhrase(words, tokens(cue)).any { it in range } }
    }

    private class Said(val said: Int, val total: Int)

    private fun segmentCoverage(words: List<String>, material: Material): List<Said?> {
        // Compare word stems so "solves" matches "solve", and a misheard ending is forgiven.
        val spoken = words.mapTo(mutableSetOf(), ::stem)
        return material.segments.map { segment ->
            val content = tokens(segment.spoken).filter { it.length > 2 && it !in stopWords }.map(::stem).toSet()
            if (content.isEmpty()) null else Said(content.count { it in spoken }, content.size)
        }
    }

    private fun stem(word: String) = word.take(5)

    private fun segmentSeconds(take: Take, material: Material?): List<Float> {
        if (material == null || material.kind != MaterialKind.Slides || take.marks.isEmpty()) return emptyList()
        val seconds = FloatArray(material.segments.size)
        take.marks.forEachIndexed { i, mark ->
            val until = take.marks.getOrNull(i + 1)?.at ?: take.elapsedSec
            if (mark.index in seconds.indices) seconds[mark.index] += (until - mark.at).coerceAtLeast(0f)
        }
        return seconds.toList()
    }

    private fun unheard(name: String) = Score(name, null, "Not enough speech to measure.")

    private fun pace(m: Metrics): Score {
        val value = curve(m.wpm.toFloat(), 60f to 2f, 90f to 5f, 125f to 10f, 165f to 10f, 190f to 6f, 220f to 2f)
        val swing = if (m.pace.size >= 3) m.pace.max() - m.pace.min() else 0
        return when {
            m.wpm > 165 -> Score(ScoreNames.PACE, value, "${m.wpm} words a minute. That's fast.", "Slow down. Breathe at the end of each sentence and aim for 130 to 160 words a minute.")
            m.wpm < 125 -> Score(ScoreNames.PACE, value, "${m.wpm} words a minute. That's slow.", "Pick up the energy. Aim for 130 to 160 words a minute, and save slowness for key lines.")
            swing > 90 -> Score(ScoreNames.PACE, value - 1, "${m.wpm} words a minute on average, but uneven.", "Your speed jumped around. Pick two lines to slow down on, and keep the rest steady.")
            else -> Score(ScoreNames.PACE, value, "${m.wpm} words a minute. Easy to follow.")
        }
    }

    private fun clarity(m: Metrics, words: List<String>): Score {
        val fillerRate = m.fillerTotal * 100f / words.size
        val hedgeRate = m.hedges * 100f / words.size
        val repeated = words.filter { it.length > 3 && it !in stopWords }.groupingBy { it }.eachCount().maxByOrNull { it.value }
            ?.takeIf { it.value >= 6 && it.value * 100f / words.size > 6f }
        var value = curve(fillerRate, 0f to 10f, 1f to 10f, 3f to 8f, 6f to 5f, 10f to 2f)
        if (hedgeRate > 1.5f) value -= 1
        if (hedgeRate > 3f) value -= 1
        if (repeated != null) value -= 1
        value = value.coerceAtLeast(1)
        val top = m.fillers.entries.firstOrNull()
        return when {
            fillerRate > 2f && top != null -> Score(
                ScoreNames.CLARITY, value,
                "${m.fillerTotal} filler words, mostly \"${top.key}\".",
                "When you feel \"${top.key}\" coming, close your mouth and pause. Silence sounds confident.",
            )
            hedgeRate > 1.5f -> Score(ScoreNames.CLARITY, value, "${count(m.hedges, "hedge")} like \"I think\" or \"maybe\".", "Drop the hedges. Say \"this works\", not \"I think this could work\".")
            repeated != null -> Score(ScoreNames.CLARITY, value, "You said \"${repeated.key}\" ${repeated.value} times.", "Swap some uses of \"${repeated.key}\" for something more specific.")
            m.fillerTotal == 0 -> Score(ScoreNames.CLARITY, value, "No filler words caught.")
            else -> Score(ScoreNames.CLARITY, value, "Only ${count(m.fillerTotal, "filler word")}.")
        }
    }

    private fun structure(m: Metrics, mode: Mode): Score {
        val total = mode.sections.size
        var value = 1 + (9f * m.sectionsHit.size / total).roundToInt()
        if (m.skippedSegments.isNotEmpty()) value = (value - 1).coerceAtLeast(1)
        val missing = mode.sections.filter { it.name in m.sectionsMissed }
        return when {
            missing.isNotEmpty() -> {
                // The ending is what people remember, so ask for it before anything else.
                val next = missing.firstOrNull { it == mode.sections.last() } ?: missing.first()
                Score(ScoreNames.STRUCTURE, value, "Heard ${m.sectionsHit.size} of $total parts. Not clear: ${missing.joinToString { it.name.lowercase() }}.", "Make the ${next.name.lowercase()} unmistakable. ${next.prompt}")
            }
            m.skippedSegments.isNotEmpty() -> Score(ScoreNames.STRUCTURE, value, "All $total parts came through, but some material was skipped.", "You barely touched part ${m.skippedSegments.first() + 1} of your material. Say it or cut it.")
            else -> Score(ScoreNames.STRUCTURE, value, "All $total parts came through.")
        }
    }

    private fun persuasion(m: Metrics, words: List<String>): Score {
        val minutes = (words.size / 145f).coerceAtLeast(.5f)
        val reasons = listOf("because", "so that", "which means", "that's why", "that is why", "therefore").sumOf { findPhrase(words, tokens(it)).size }
        val audience = words.count { it in setOf("you", "your", "you're", "you'll", "yours", "imagine", "let's") }
        val weakOpening = weakOpenings.any { opening -> findPhrase(words.take(12), tokens(opening)).isNotEmpty() }
        val points = 3f +
            3.5f * (m.evidence / (1.5f * minutes)).coerceAtMost(1f) +
            2f * (reasons / minutes).coerceAtMost(1f) +
            1.5f * (audience / (3f * minutes)).coerceAtMost(1f) -
            (if (weakOpening) 1f else 0f)
        val value = points.roundToInt().coerceIn(1, 10)
        return when {
            m.evidence == 0 -> Score(ScoreNames.PERSUASION, value, "No numbers or examples came through.", "Add one number and one real example. Specifics are what people repeat afterwards.")
            weakOpening -> Score(ScoreNames.PERSUASION, value, "The opening introduced you, not the idea.", "Cut the greeting. Start with the moment, the number or the question.")
            reasons == 0 -> Score(ScoreNames.PERSUASION, value, "${count(m.evidence, "specific")}, but the why was missing.", "Link each claim to a reason. Use the word \"because\" at least twice.")
            audience == 0 -> Score(ScoreNames.PERSUASION, value, "Solid proof, but nothing spoke to the listener.", "Say \"you\". Put the listener inside the problem.")
            value < 8 -> Score(ScoreNames.PERSUASION, value, "${count(m.evidence, "number or example", "numbers or examples")} backed it up.", "Add another number or example. One per main point is a good target.")
            else -> Score(ScoreNames.PERSUASION, value, "${count(m.evidence, "number or example", "numbers or examples")} backed it up.")
        }
    }

    private fun delivery(take: Take, m: Metrics): Score {
        val speech = speechFrames(take.levels, take.words)
        // Room noise alone never gets this far without words, or a clear gap between loud and quiet.
        val heard = take.words.size >= MIN_WORDS || (take.levels.maxOrNull() ?: 0) - (take.levels.minOrNull() ?: 0) >= 20
        if (speech.size < 10 * LEVELS_PER_SEC || !heard) return unheard(ScoreNames.DELIVERY)
        val minutes = speech.size / LEVELS_PER_SEC / 60f
        val beatsPerMinute = m.beats / minutes
        val points = 5f +
            (m.vocalVariety?.let { it / 100f * 3f } ?: 1.5f) +
            curve(beatsPerMinute, 0f to 0f, 2f to 2f, 14f to 2f, 24f to 0f) -
            (m.deadAir / minutes * 1.5f).coerceAtMost(4f)
        val value = points.roundToInt().coerceIn(1, 10)
        val longest = (m.longestPause * 10).roundToInt() / 10f
        return when {
            m.deadAir > 0 -> Score(ScoreNames.DELIVERY, value, "${count(m.deadAir, "long gap")}. The longest was $longest seconds.", "Know your next line before you finish this one. Keep pauses to a second or two.")
            beatsPerMinute < 2f -> Score(ScoreNames.DELIVERY, value, "Almost no pauses.", "Stop for a full second after your most important line. Let it land.")
            (m.vocalVariety ?: 50) < 25 -> Score(ScoreNames.DELIVERY, value, "Your volume barely changed.", "Pick three words that matter and hit them harder. Say one line almost quietly.")
            else -> Score(ScoreNames.DELIVERY, value, "${count(m.beats, "well-placed pause")} gave it rhythm.")
        }
    }

    private fun timing(take: Take, m: Metrics): Score {
        val ratio = take.elapsedSec / take.targetSec.coerceAtLeast(1)
        val value = curve(ratio, 0f to 1f, .25f to 2f, .5f to 4f, .7f to 7f, .85f to 10f, 1.05f to 10f, 1.15f to 8f, 1.3f to 5f, 1.6f to 2f)
        val used = clock(take.elapsedSec.roundToInt())
        val target = clock(take.targetSec)
        val slow = m.segmentSeconds.indices.maxByOrNull { m.segmentSeconds[it] }
            ?.takeIf { m.segmentSeconds.count { s -> s > 0 } >= 4 && m.segmentSeconds[it] > take.elapsedSec * .4f }
        return when {
            ratio < .5f -> Score(ScoreNames.TIMING, value, "Stopped at $used of $target.", "Keep going until the clock runs out, even if it gets messy. Finishing is the skill to build first.")
            ratio < .85f -> Score(ScoreNames.TIMING, value, "$used of $target used.", "You have ${clock((take.targetSec - take.elapsedSec).roundToInt())} to spare. Spend it on one more example.")
            ratio > 1.05f -> Score(ScoreNames.TIMING, value, "Ran over: $used against $target.", "Cut ${clock((take.elapsedSec - take.targetSec).roundToInt())}. Start with whatever you'd skip if someone interrupted.")
            slow != null -> Score(ScoreNames.TIMING, (value - 2).coerceAtLeast(1), "On time, but slide ${slow + 1} took ${(m.segmentSeconds[slow] / take.elapsedSec * 100).roundToInt()}% of it.", "Split slide ${slow + 1} in two, or say less about it.")
            else -> Score(ScoreNames.TIMING, value, "$used of $target. Right on time.")
        }
    }

    private fun headline(overall: Int?, take: Take) = when {
        overall == null && take.levels.isEmpty() -> "Timed run. Turn on the mic to get scored."
        overall == null && take.words.isEmpty() -> "No speech came through."
        overall == null -> "Only ${count(take.words.size, "word")} came through. That's too few to score."
        overall >= 85 -> "Ready for the room."
        overall >= 70 -> "Strong. One thing to tighten."
        overall >= 55 -> "The shape is there."
        overall >= 40 -> "A start. Go again while it's fresh."
        else -> "A rough first pass. Go again."
    }

    private val weakOpenings = listOf("my name is", "good morning", "good afternoon", "good evening", "i'm going to talk", "i am going to talk", "today i will", "today i'm going", "i will be talking", "i want to talk about")

    private val drills = mapOf(
        ScoreNames.PACE to "Read your first three sentences aloud three times: too slow, too fast, then right.",
        ScoreNames.CLARITY to "Pitch for 30 seconds. Every time you say a filler, start over.",
        ScoreNames.STRUCTURE to "Say one sentence per part, nothing more. Then pitch it in full.",
        ScoreNames.PERSUASION to "Finish this out loud five ways: \"This matters because…\"",
        ScoreNames.DELIVERY to "Mark three places to pause. At each one, count \"one, two\" in your head.",
        ScoreNames.TIMING to "Pitch it in half the time. Whatever survives is the core.",
    )

    private const val SHORT_DRILL = "Set a one-minute clock and don't stop talking until it ends, whatever comes out."
    private const val DEAD_AIR = 2.5f

    private fun count(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

    /** Piecewise-linear lookup, flat beyond both ends. */
    private fun curve(x: Float, vararg points: Pair<Float, Float>): Int {
        val next = points.indexOfFirst { it.first >= x }
        if (next == 0) return points.first().second.roundToInt()
        if (next < 0) return points.last().second.roundToInt()
        val (x0, y0) = points[next - 1]
        val (x1, y1) = points[next]
        return (y0 + (y1 - y0) * (x - x0) / (x1 - x0)).roundToInt()
    }
}
