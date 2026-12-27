@file:OptIn(ExperimentalForeignApi::class)

package io.quickpitch.app

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import kotlinx.coroutines.runBlocking
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPCMFormatFloat32

class IosLayerTest {
    /** Two seconds of a 440 Hz tone, in the size of pieces an iPhone hands over. */
    private fun tone(rate: Double, channels: UInt): ShortArray {
        val format = AVAudioFormat(commonFormat = AVAudioPCMFormatFloat32, sampleRate = rate, channels = channels, interleaved = false)
        val resampler = Resampler()
        var out = ShortArray(0)
        var at = 0
        while (at < rate * 2) {
            val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = 4800u)
            buffer.setFrameLength(4800u)
            for (channel in 0 until channels.toInt()) for (i in 0 until 4800) buffer.floatChannelData!![channel]!![i] = (.5 * sin(2 * PI * 440 * (at + i) / rate)).toFloat()
            out += resampler.convert(buffer)
            at += 4800
        }
        return out
    }

    @Test
    fun microphoneSoundKeepsItsLengthPitchAndLoudness() {
        for ((rate, channels) in listOf(48_000.0 to 1u, 44_100.0 to 1u, 48_000.0 to 2u, 16_000.0 to 1u)) {
            val out = tone(rate, channels)
            assertTrue(abs(out.size - 32_000) < 1600, "$rate Hz gave ${out.size} samples")
            val middle = out.sliceArray(4000 until 28_000)
            // A click between pieces would add crossings.
            val crossings = middle.toList().zipWithNext().count { (a, b) -> a < 0 && b >= 0 }
            assertTrue(abs(crossings - 660) <= 1, "$rate Hz gave $crossings crossings")
            assertTrue(middle.maxOf { it.toInt() } in 14_000..18_500, "$rate Hz peaked at ${middle.maxOf { it.toInt() }}")
        }
    }

    @Test
    fun filesAreSavedListedAndDeleted() = runBlocking {
        val store = FolderStore()
        val bytes = ByteArray(70_000) { it.toByte() }
        assertNull(store.read("test/a.bin"))
        store.write("test/a.bin", bytes)
        store.write("test/empty.bin", ByteArray(0))
        assertContentEquals(bytes, store.read("test/a.bin"))
        assertEquals(0, store.read("test/empty.bin")?.size)
        assertEquals(setOf("a.bin", "empty.bin"), store.list("test").toSet())
        store.delete("test/a.bin")
        store.delete("test/empty.bin")
        assertNull(store.read("test/a.bin"))
        assertFalse("a.bin" in store.list("test"))
        assertEquals(emptyList(), store.list("nowhere"))
    }
}
