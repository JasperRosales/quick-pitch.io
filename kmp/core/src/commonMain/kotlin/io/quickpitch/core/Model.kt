package io.quickpitch.core

import kotlinx.serialization.Serializable

/** One recognised word. Times are seconds of recorded audio, so user pauses never count. */
@Serializable
data class Word(val text: String, val start: Float, val end: Float)

@Serializable
enum class MaterialKind { Script, Slides }

/** A slide, a page, or a headed part of a script. */
@Serializable
data class Segment(val title: String = "", val body: String = "", val notes: String = "") {
    val spoken: String get() = notes.ifBlank { listOf(title, body).filter { it.isNotBlank() }.joinToString("\n") }
}

@Serializable
data class Material(
    val id: String,
    val title: String,
    val kind: MaterialKind,
    val createdAt: Long,
    val segments: List<Segment>,
    val source: String = "",
) {
    val wordCount: Int get() = segments.sumOf { countWords(it.spoken) }
}

/** The moment the speaker moved to a slide. */
@Serializable
data class Mark(val index: Int, val at: Float)

@Serializable
enum class Theme { System, Light, Dark }

@Serializable
data class Settings(
    val theme: Theme = Theme.System,
    val keepAudio: Boolean = true,
    val geminiKey: String = "",
    val prepSeconds: Int = 30,
    val lastMode: String = "business",
)

/** Everything captured during one pitch. The feedback engine is a pure function of this. */
@Serializable
data class Take(
    val modeId: String,
    val topic: String,
    val stance: String? = null,
    val targetSec: Int,
    val elapsedSec: Float,
    val words: List<Word> = emptyList(),
    /** Loudness, 0..100, at [LEVELS_PER_SEC] samples a second. Empty when the mic was off. */
    val levels: List<Int> = emptyList(),
    val marks: List<Mark> = emptyList(),
    val pausesUsed: Int = 0,
)

const val LEVELS_PER_SEC = 10

@Serializable
data class Session(
    val id: String,
    val createdAt: Long,
    val quick: Boolean,
    val take: Take,
    val feedback: Feedback,
    val materialId: String? = null,
    val materialTitle: String? = null,
    val hasAudio: Boolean = false,
    val ai: AiFeedback? = null,
)

@Serializable
data class Score(
    val name: String,
    /** 1..10, or null when there was nothing to measure. */
    val value: Int?,
    val finding: String,
    val tip: String = "",
)

@Serializable
data class Metrics(
    val words: Int = 0,
    val wpm: Int = 0,
    /** Words per minute in consecutive windows of [PACE_WINDOW_SEC]. */
    val pace: List<Int> = emptyList(),
    val fillers: Map<String, Int> = emptyMap(),
    val fillerIndices: List<Int> = emptyList(),
    val hedges: Int = 0,
    val evidence: Int = 0,
    val beats: Int = 0,
    val deadAir: Int = 0,
    val longestPause: Float = 0f,
    /** 0..100, or null without audio. */
    val vocalVariety: Int? = null,
    val sectionsHit: List<String> = emptyList(),
    val sectionsMissed: List<String> = emptyList(),
    /** Share of the script that was actually said, 0..100. */
    val scriptCoverage: Int? = null,
    val skippedSegments: List<Int> = emptyList(),
    /** Seconds spent on each slide. */
    val segmentSeconds: List<Float> = emptyList(),
) {
    val fillerTotal: Int get() = fillers.values.sum()
}

const val PACE_WINDOW_SEC = 10

@Serializable
data class Feedback(
    /** 0..100, or null when too little was heard to score fairly. */
    val overall: Int?,
    val headline: String,
    val scores: List<Score>,
    val strengths: List<String>,
    val focus: String,
    val drill: String,
    val questions: List<String>,
    val metrics: Metrics,
)

@Serializable
data class AiFeedback(val scores: List<Score>, val summary: String)

fun countWords(text: String): Int = text.split(' ', '\n', '\t').count { part -> part.any(Char::isLetterOrDigit) }

/** Seconds as m:ss. */
fun clock(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
