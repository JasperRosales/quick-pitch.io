package io.quickpitch.core

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue
import kotlinx.coroutines.runBlocking

/** Runs the real speech model over a recorded clip, through the same code the apps use. */
class RecordingMicTest {
    private val folder = Files.createTempDirectory("quickpitch").toFile()
    private val engine = VoskEngine(SpeechModel(File(folder, "model")) { File(System.getProperty("speechModel")).inputStream() })

    @AfterTest
    fun clean() { folder.deleteRecursively() }

    private class Clip(private val samples: ShortArray, private val ended: CountDownLatch) : PcmSource {
        private var at = 0
        override fun read(buffer: ShortArray): Int {
            val count = minOf(buffer.size, samples.size - at)
            samples.copyInto(buffer, 0, at, at + count)
            at += count
            if (count == 0) ended.countDown()
            return count
        }
        override fun close() = Unit
    }

    @Test
    fun hearsWordsMeasuresPausesAndRecords() = runBlocking {
        val wav = javaClass.getResourceAsStream("/clip.wav")!!.readBytes()
        val samples = ShortArray((wav.size - 44) / 2) { i -> ((wav[44 + i * 2].toInt() and 0xff) or (wav[45 + i * 2].toInt() shl 8)).toShort() }
        val ended = CountDownLatch(1)
        val mic = RecordingMic(engine, { File(folder, it) }) { Result.success(Clip(samples, ended)) }

        assertNull(mic.start("audio/a.wav"))
        ended.await()
        val heard = mic.stop()

        val text = heard.words.joinToString(" ") { it.text }
        assertTrue("imagine you lose your phone" in text && "two hundred students" in text, text)
        assertEquals("", heard.partial)
        assertEquals(samples.size / 1600, heard.levels.size)
        val seconds = samples.size / 16000f
        val feedback = FeedbackEngine.review(Take("business", "Phones", null, 15, seconds, heard.words, heard.levels))
        assertTrue(feedback.metrics.wpm in 100..220, "${feedback.metrics.wpm}")
        // The clip has one deliberate 1.5 second break.
        assertTrue(feedback.metrics.longestPause in 1.2f..2.6f, "${feedback.metrics.longestPause}")
        assertEquals(44L + samples.size * 2, File(folder, "audio/a.wav").length())
    }

    @Test
    fun keepsListeningWhenTheRecordingCannotBeWritten() = runBlocking {
        File(folder, "audio").writeText("a file where the folder should be")
        val ended = CountDownLatch(1)
        val mic = RecordingMic(engine, { File(folder, it) }) { Result.success(Clip(ShortArray(16_000), ended)) }
        assertNull(mic.start("audio/a.wav"))
        ended.await()
        assertEquals(10, mic.stop().levels.size)
    }

    @Test
    fun aSlowPhoneDoesNotHoldUpTheEnd() = runBlocking {
        val slow = SpeechEngine {
            {
                object : Recogniser {
                    private var at = 0f
                    override val partial = ""
                    override fun accept(samples: ShortArray): List<Word> {
                        Thread.sleep(200)
                        return listOf(Word("word", at++, at))
                    }
                    override fun finish() = listOf(Word("end", at, at))
                    override fun close() = Unit
                }
            }
        }
        val ended = CountDownLatch(1)
        val mic = RecordingMic(slow, { File(folder, it) }, patience = 300.milliseconds) { Result.success(Clip(ShortArray(160_000), ended)) }
        assertNull(mic.start("audio/a.wav"))
        ended.await()
        val (heard, took) = measureTimedValue { mic.stop() }
        // Working through all ten seconds would take twenty. What it got to is kept, and so is the whole recording.
        assertTrue(took < 5.seconds, "$took")
        assertTrue(heard.words.size in 2..20 && heard.words.last().text == "end", "${heard.words.size}")
        assertEquals(100, heard.levels.size)
        assertEquals(44L + 320_000, File(folder, "audio/a.wav").length())
    }

    @Test
    fun explainsWhyItCannotStart() = runBlocking {
        fun mic(error: Exception) = RecordingMic(engine, { File(folder, it) }) { Result.failure(error) }
        assertEquals(MicProblem.Denied, mic(SecurityException()).start(null))
        assertEquals(MicProblem.Missing, mic(IllegalStateException()).start(null))
        val broken = RecordingMic(VoskEngine(SpeechModel(File(folder, "x")) { ByteArray(9).inputStream() }), { File(folder, it) }) { Result.success(Clip(ShortArray(0), CountDownLatch(1))) }
        assertEquals(MicProblem.Model, broken.start(null))
    }
}
