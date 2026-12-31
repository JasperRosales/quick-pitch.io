package io.quickpitch.core

import kotlin.math.roundToInt
import kotlin.random.Random

/** Scores a take on the device. Pure and deterministic: the same take always gets the same feedback. */
object FeedbackEngine {
    /** Below this, a score would say more about the microphone than the speaker. */
    const val MIN_WORDS = 20

    /** Goes up when the same pitch would get a clearly different score. Since 2, "uhh"s and restarts count. */
    const val RULES = 2

    /** With more guessed words than this, a score would be a guess too. */
    private const val MOST_UNSURE = .35f

    fun review(take: Take, material: Material? = null): Feedback {
        val mode = Modes.byId(take.modeId)
        // Credit goes to everything that was heard. Blame needs words the engine was sure of.
        val words = take.words.map { normalize(it.text) }
        val stumbles = Stumbles(take.words, take.sounds)
        val some = words.size >= MIN_WORDS
        val enough = some && take.words.count { it.unsure } <= words.size * MOST_UNSURE
        // Without words, a noisy room looks like speech with long gaps. So no clear words, no slips.
        val metrics = measure(take, mode, words, stumbles, material).let { if (enough) it else it.copy(slips = emptyList()) }
        val why = if (some) "Too many words were unclear." else NOT_ENOUGH

        // Answers to questions follow no set outline and no clock, so a live Q&A isn't judged on either.
        val talk = take.turns.isNotEmpty()
        val scores = listOfNotNull(
            if (enough) pace(metrics) else unheard(ScoreNames.PACE, why),
            if (enough) clarity(metrics, stumbles.sure, take) else unheard(ScoreNames.CLARITY, why),
            if (talk) null else if (enough) structure(metrics, mode) else unheard(ScoreNames.STRUCTURE, why),
            if (enough) persuasion(metrics, words, stumbles, mode) else unheard(ScoreNames.PERSUASION, why),
            if (enough) delivery(take, metrics) else unheard(ScoreNames.DELIVERY, why),
            if (talk) null else timing(take, metrics),
            // Rounding must not call something perfect and give advice on it at once.
        ).map { if (it.value == 10 && it.tip.isNotEmpty()) it.copy(value = 9) else it }
        val measured = scores.filter { it.value != null }
        val overall = if (!enough) null else {
            val total = measured.sumOf { mode.weights.getValue(it.name) }
            val average = (measured.sumOf { mode.weights.getValue(it.name) * it.value!! } * 10.0 / total).roundToInt()
            // A brilliant 20 seconds is not a two-minute pitch, so missing the clock by a lot caps the score.
            // And listeners remember what went wrong, so one very weak part keeps a pitch from being called strong.
            val worst = measured.filter { it.name != ScoreNames.PACE && it.name != ScoreNames.TIMING }.minOf { it.value!! }
            minOf(average, if (talk) 100 else 50 + 5 * scores.last().value!!, 55 + 5 * worst)
        }
        // Someone who talked for half a minute said more than this, so the trouble is on the way in.
        val unheard = !enough && take.levels.isNotEmpty() && (some || words.isEmpty() || take.elapsedSec >= 30)
        val weakest = measured.filter { it.tip.isNotEmpty() }.maxByOrNull { mode.weights.getValue(it.name) * (10 - it.value!!) }
        return Feedback(
            overall = overall,
            headline = headline(overall, take),
            scores = scores,
            strengths = measured.filter { it.value!! >= 8 && it.tip.isEmpty() }.sortedByDescending { it.value!! * mode.weights.getValue(it.name) }.take(2).map { it.finding },
            focus = if (unheard) MIC_TIP else weakest?.tip ?: "Nothing stands out. Try it again with a shorter clock.",
            drill = when {
                unheard -> MIC_DRILL
                weakest?.name == ScoreNames.TIMING && take.elapsedSec < take.targetSec -> SHORT_DRILL
                weakest?.name == ScoreNames.CLARITY && metrics.repeats > metrics.fillerTotal -> REPEAT_DRILL
                else -> drills[weakest?.name] ?: "Cut the clock by a third and pitch the same idea again."
            },
            questions = mode.questions.shuffled(Random(take.topic.hashCode() * 31 + take.elapsedSec.toInt())).take(3),
            metrics = metrics,
            rules = RULES,
        )
    }

    private fun measure(take: Take, mode: Mode, words: List<String>, stumbles: Stumbles, material: Material?): Metrics {
        val pauses = judgePauses(take.levels, take.words, stumbles, take.turns)
        val (hit, missed) = mode.sections.partition { covers(words, mode, it) }
        val coverage = material?.let { segmentCoverage(words, it) }.orEmpty()
        return Metrics(
            words = words.size,
            wpm = wordsPerMinute(take.words, pauses.gaps + pauses.waits),
            // The waiting between answers would look like slowing down.
            pace = if (take.turns.isEmpty()) paceWindows(take.words) else emptyList(),
            fillers = stumbles.fillers,
            fillerIndices = stumbles.indices,
            slips = (stumbles.slips + pauses.slips).sortedBy { it.start },
            repeats = stumbles.slips.count { it.kind == SlipKind.Repeat },
            unsure = take.words.count { it.unsure },
            hedges = countHedges(stumbles.sure),
            evidence = countEvidence(words),
            beats = pauses.planned,
            hesitations = pauses.hesitations,
            pauses = pauses.all,
            deadAir = pauses.gaps.size,
            longestPause = pauses.longest,
            vocalVariety = vocalVariety(take.levels, take.words),
            melody = take.melody,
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
        // One "because" doesn't make an argument, so everyday phrases only count together.
        val found = section.cues.associateWith { cue -> findPhrase(words, tokens(cue)).count { it in range } }.filterValues { it > 0 }
        return found.keys.any { it !in everyday } || found.values.sum() >= 2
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

    private fun unheard(name: String, why: String = NOT_ENOUGH) = Score(name, null, why)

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

    /** How cleanly it was said. Judged by the minute, the way speaking clubs count it. */
    private fun clarity(m: Metrics, sure: List<String>, take: Take): Score {
        val sounds = m.fillers.filterKeys { it in spokenSounds || it == SOUND_NAME }
        val soundTotal = sounds.values.sum()
        val wordTotal = m.fillerTotal - soundTotal
        val total = m.fillerTotal + m.repeats
        val rate = total / (m.words.toFloat() / m.wpm.coerceAtLeast(1)).coerceAtLeast(.5f)
        val hedgeRate = m.hedges * 100f / sure.size
        // The topic has to come up again and again.
        val subject = tokens("${take.topic} ${take.stance.orEmpty()}").mapTo(mutableSetOf(), ::stem)
        val overused = sure.filter { it.length > 3 && it !in stopWords && stem(it) !in subject }.groupingBy { it }.eachCount().maxByOrNull { it.value }
            ?.takeIf { it.value >= 6 && it.value * 100f / sure.size > 4f }
        var value = curve(rate, 0f to 10f, 1f to 10f, 3f to 8f, 5f to 7f, 8f to 5f, 12f to 3f, 18f to 1f)
        if (hedgeRate > 1.5f) value -= 1
        if (hedgeRate > 3f) value -= 1
        if (overused != null) value -= 1
        value = value.coerceAtLeast(1)
        val topSound = sounds.keys.firstOrNull() ?: SOUND_NAME
        val topWord = m.fillers.keys.firstOrNull { it !in sounds }
        val parts = listOfNotNull(
            count(soundTotal, "\"$topSound\" sound").takeIf { soundTotal > 0 },
            count(m.repeats, "restart").takeIf { m.repeats > 0 },
            (count(wordTotal, "filler word") + if (wordTotal > 1) ", mostly \"$topWord\"" else " (\"$topWord\")").takeIf { wordTotal > 0 },
        ).let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString() + " and " + it.last() }
        return when {
            rate > 2.5f && total > 1 -> Score(
                ScoreNames.CLARITY, value, "$parts. That's about ${rate.roundToInt()} slips a minute.",
                when {
                    soundTotal >= maxOf(m.repeats, wordTotal) -> "When you feel \"$topSound\" coming, close your mouth and breathe in. The silence sounds confident. Aim for one or two slips a minute."
                    m.repeats >= wordTotal -> "You started over, as in \"${m.slips.first { it.kind == SlipKind.Repeat }.text}\". Pause until you have the whole sentence, then say it once."
                    else -> "When you feel \"$topWord\" coming, close your mouth and pause. The sentence is stronger without it."
                },
            )
            hedgeRate > 1.5f -> Score(ScoreNames.CLARITY, value, "${count(m.hedges, "hedge")} like \"I think\" or \"maybe\".", "Drop the hedges. Say \"this works\", not \"I think this could work\".")
            overused != null -> Score(ScoreNames.CLARITY, value, "You said \"${overused.key}\" ${overused.value} times.", "Swap some uses of \"${overused.key}\" for something more specific.")
            total == 0 -> Score(ScoreNames.CLARITY, value, "No filler words or restarts caught.")
            else -> Score(ScoreNames.CLARITY, value, "Only $parts.")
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
                Score(ScoreNames.STRUCTURE, value, "${m.sectionsHit.size} of $total parts were easy to spot. Not caught: ${missing.joinToString { it.name.lowercase() }}.", "Make the ${next.name.lowercase()} unmistakable, even if you did touch on it. ${next.prompt}")
            }
            m.skippedSegments.isNotEmpty() -> Score(ScoreNames.STRUCTURE, value, "All $total parts came through, but some material was skipped.", "You barely touched part ${m.skippedSegments.first() + 1} of your material. Say it or cut it.")
            else -> Score(ScoreNames.STRUCTURE, value, "All $total parts came through.")
        }
    }

    private fun persuasion(m: Metrics, words: List<String>, stumbles: Stumbles, mode: Mode): Score {
        val personal = mode.id == "story" || mode.id == "interview"
        val minutes = (words.size / 145f).coerceAtLeast(.5f)
        val reasons = listOf("because", "so that", "which means", "that's why", "that is why", "therefore").sumOf { findPhrase(words, tokens(it)).size }
        // "You know" isn't talking to anyone.
        val audience = words.indices.count { words[it] in listener && it !in stumbles.indices }
        // Saying who you are is polite in an interview, and expected of a researcher.
        val weakOpening = !personal && mode.id != "academic" && weakOpenings.any { opening -> findPhrase(stumbles.sure.take(12), tokens(opening)).isNotEmpty() }
        val points = 3f +
            3.5f * (m.evidence / ((if (personal) .75f else 1.5f) * minutes)).coerceAtMost(1f) +
            2f * (reasons / minutes).coerceAtMost(1f) +
            1.5f * (audience / (3f * minutes)).coerceAtMost(1f) -
            (if (weakOpening) 1f else 0f)
        val value = points.roundToInt().coerceIn(1, 10)
        val proof = "${count(m.evidence, "number or example", "numbers or examples")} backed it up."
        return when {
            m.evidence == 0 && personal -> Score(ScoreNames.PERSUASION, value, "No number, date or example was caught.", "Add one detail people can picture: how long, how many, or what someone said.")
            m.evidence == 0 -> Score(ScoreNames.PERSUASION, value, "No numbers or examples were caught.", "Add one number and one real example. Specifics are what people repeat afterwards.")
            weakOpening -> Score(ScoreNames.PERSUASION, value, "You opened with a greeting or an introduction, not the idea.", "Start with the moment, the number or the question. Say who you are after that.")
            reasons == 0 -> Score(ScoreNames.PERSUASION, value, "${count(m.evidence, "specific")}, but no \"because\".", "Link each claim to a reason. Use the word \"because\" at least twice.")
            audience == 0 -> Score(ScoreNames.PERSUASION, value, "Solid proof, but nothing spoke to the listener.", "Say \"you\". Put the listener inside the problem.")
            value < 8 -> Score(ScoreNames.PERSUASION, value, proof, "Add another number or example. One per main point is a good target.")
            else -> Score(ScoreNames.PERSUASION, value, proof)
        }
    }

    private fun delivery(take: Take, m: Metrics): Score {
        val speech = speechFrames(take.levels, take.words)
        if (speech.size < 10 * LEVELS_PER_SEC) return unheard(ScoreNames.DELIVERY)
        val minutes = speech.size / LEVELS_PER_SEC / 60f
        // A voice can move in pitch or in volume. A flat one does neither.
        val melody = m.melody?.let { curve(it, 3f to 0f, 5f to 5f, 8f to 10f) * 10 }
        val movement = listOfNotNull(m.vocalVariety, melody).let { if (it.isEmpty()) 50 else it.max() }
        val points = 5f + movement / 100f * 3f +
            curve(m.beats / minutes, 0f to 0f, 3f to 2f, 18f to 2f, 30f to 0f) -
            (m.hesitations / minutes * .5f).coerceAtMost(4f) -
            (m.deadAir / minutes * 1.5f).coerceAtMost(4f)
        val punctuated = isPunctuated(take.words)
        val scattered = punctuated && m.pauses >= 4 && m.beats * 2 < m.pauses
        val breathless = m.pauses / minutes < 3f
        val value = points.roundToInt().coerceIn(1, if (scattered) 7 else if (breathless || m.deadAir > 0) 8 else 10)
        val planned = when {
            !punctuated -> "${count(m.pauses, "pause")} gave your lines room."
            m.beats == 0 -> "No pause came at the end of a thought."
            m.beats < m.pauses -> "${m.beats} of your ${m.pauses} pauses came at the end of a thought."
            m.beats == 1 -> "Your one pause came at the end of a thought."
            else -> "All ${m.pauses} pauses came at the end of a thought."
        }
        val stuck = m.hesitations / minutes > 2f && m.hesitations > 1
        return when {
            stuck && m.deadAir > 0 -> Score(
                ScoreNames.DELIVERY, value, "You got stuck ${m.hesitations} times, and the longest silence was ${seconds(m.longestPause)}.",
                "Know your next line before you finish this one. If you lose it, stop quietly, breathe and go on.",
            )
            m.deadAir > 0 -> Score(ScoreNames.DELIVERY, value, "${count(m.deadAir, "long gap")}. The longest silence was ${seconds(m.longestPause)}.", "Know your next line before you finish this one. Keep pauses to a second or two.")
            stuck -> Score(
                ScoreNames.DELIVERY, value,
                "You got stuck ${m.hesitations} times." + if (punctuated) " $planned" else "",
                "A pause works after a full thought, not inside one. Finish the sentence, stop, and only start when you know the next line.",
            )
            breathless -> Score(ScoreNames.DELIVERY, value, if (m.pauses == 0) "No pause of half a second or more." else "Only ${count(m.pauses, "pause")} of half a second or more.", "Stop for a full second after your most important line. Let it land.")
            movement < 25 -> Score(ScoreNames.DELIVERY, value, if (m.melody == null) "Your volume barely changed." else "Your voice stayed on nearly one note.", "Pick three words that matter and hit them harder. Say one line almost quietly.")
            scattered -> Score(ScoreNames.DELIVERY, value, planned, "The rest fell in the middle of a sentence. Finish the sentence first, then let the silence work.")
            value < 8 -> Score(ScoreNames.DELIVERY, value, planned, "Pick your two best lines and stop for a full second after each.")
            else -> Score(ScoreNames.DELIVERY, value, planned)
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
        overall == null && take.words.size >= MIN_WORDS -> "Too much was unclear to score this fairly."
        overall == null -> "Only ${count(take.words.size, "word")} came through. That's too few to score."
        overall >= 85 -> "Ready for the room."
        overall >= 70 -> "Strong. One thing to tighten."
        overall >= 55 -> "The shape is there."
        overall >= 40 -> "A start. Go again while it's fresh."
        else -> "A rough first pass. Go again."
    }

    private val listener = setOf("you", "your", "you're", "you'll", "yours", "imagine", "let's")

    /** Cues that turn up in ordinary sentences too. */
    private val everyday = setOf(
        "because", "first", "should", "must", "but", "until", "once", "only", "already", "without", "different", "better", "people", "years", "case",
        "start", "today", "talk", "call", "meet", "why", "pay", "lose", "lost", "wrong", "wanted", "remember", "during", "however", "therefore",
        "although", "finally", "question", "price", "even if", "it was", "there was", "i was", "we were", "i am", "i'm", "we are", "we're", "this is",
        "you can", "you will", "you'll", "i know", "you know", "do you", "have you", "you may", "you might", "in my", "at my", "would you", "let's",
        "can i", "could we", "now i",
    )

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
    private const val REPEAT_DRILL = "Say each sentence in your head first, then aloud in one go. If you start over, do that sentence again."
    private const val MIC_TIP = "Check the microphone. Keep it uncovered and within arm's reach, then speak up."
    private const val MIC_DRILL = "Start a pitch and say one line. The bars at the bottom should jump when you speak."
    private const val NOT_ENOUGH = "Not enough speech to measure."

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
