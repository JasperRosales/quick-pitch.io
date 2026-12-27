@file:OptIn(ExperimentalForeignApi::class)

package io.quickpitch.app

import io.quickpitch.core.AudioPlayer
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.pointed
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioConverter
import platform.AVFAudio.AVAudioConverterInputStatus_HaveData
import platform.AVFAudio.AVAudioConverterInputStatus_NoDataNow
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioEngineConfigurationChangeNotification
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPCMFormatInt16
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionCategoryRecord
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionModeDefault
import platform.AVFAudio.AVAudioSessionModeMeasurement
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSLock
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.darwin.NSObjectProtocol

suspend fun askForMicrophone(): Boolean = suspendCancellableCoroutine { answer ->
    AVAudioSession.sharedInstance().requestRecordPermission { answer.resume(it) }
}

/** The phone's microphone, turned into what the speech engine expects. */
class MicFeed : PcmFeed {
    private val session = AVAudioSession.sharedInstance()
    private val engine = AVAudioEngine()
    private var watching = emptyList<NSObjectProtocol>()
    private var tapped = false

    /** Restarting happens on the main thread and stopping elsewhere, so the microphone could otherwise be left on. */
    private val lock = NSLock()
    private var running = false

    override fun start(onSamples: (ShortArray) -> Unit): Boolean {
        val opened = locked { open(onSamples).also { running = it } }
        // Calls, alarms, unplugged headphones and a trip to another app all stop the engine. Carry on afterwards.
        if (opened) watching = listOf(AVAudioEngineConfigurationChangeNotification, AVAudioSessionInterruptionNotification, UIApplicationDidBecomeActiveNotification).map { name ->
            NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) { locked { if (running && !engine.running) open(onSamples) } }
        }
        return opened
    }

    private fun open(onSamples: (ShortArray) -> Unit): Boolean {
        untap()
        session.setCategory(AVAudioSessionCategoryRecord, AVAudioSessionModeMeasurement, 0u, null)
        if (!session.setActive(true, null)) return false
        val input = engine.inputNode
        // With no microphone the format is empty, and listening to it would crash.
        if (input.outputFormatForBus(0u).run { sampleRate == 0.0 || channelCount == 0u }) return false
        val resampler = Resampler()
        input.installTapOnBus(0u, 4096u, null) { buffer, _ -> if (buffer != null) onSamples(resampler.convert(buffer)) }
        tapped = true
        engine.prepare()
        return engine.startAndReturnError(null)
    }

    private fun untap() {
        if (tapped) engine.inputNode.removeTapOnBus(0u)
        tapped = false
    }

    override fun stop() {
        watching.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
        watching = emptyList()
        locked {
            running = false
            untap()
            engine.stop()
            session.setActive(false, AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, null)
        }
    }

    private inline fun <T> locked(block: () -> T): T {
        lock.lock()
        try { return block() } finally { lock.unlock() }
    }
}

/** Turns whatever a microphone delivers, usually 48 kHz, into 16 kHz mono. One of these handles one stream, in order. */
class Resampler {
    private val wanted = AVAudioFormat(commonFormat = AVAudioPCMFormatInt16, sampleRate = SAMPLE_RATE.toDouble(), channels = 1u, interleaved = true)
    private var converter: AVAudioConverter? = null

    fun convert(buffer: AVAudioPCMBuffer): ShortArray {
        val active = converter?.takeIf { it.inputFormat == buffer.format } ?: AVAudioConverter(fromFormat = buffer.format, toFormat = wanted).also { converter = it }
        val room = (buffer.frameLength.toDouble() * SAMPLE_RATE / buffer.format.sampleRate).toUInt() + 64u
        val out = AVAudioPCMBuffer(pCMFormat = wanted, frameCapacity = room)
        var given = false
        active.convertToBuffer(out, null) { _, status ->
            // "None right now" rather than "the end", so the next buffer carries on without a click.
            status?.pointed?.value = if (given) AVAudioConverterInputStatus_NoDataNow else AVAudioConverterInputStatus_HaveData
            if (given) null else buffer.also { given = true }
        }
        val data = out.int16ChannelData?.get(0) ?: return ShortArray(0)
        return ShortArray(out.frameLength.toInt()) { data[it] }
    }
}

/** Plays a WAV into the app at normal speed, over and over. The simulator has no microphone of its own, so the tests use this. */
class ClipFeed(private val path: String) : PcmFeed {
    private val scope = CoroutineScope(Dispatchers.Default)

    override fun start(onSamples: (ShortArray) -> Unit): Boolean {
        val bytes = NSData.dataWithContentsOfFile(path)?.toByteArray() ?: return false
        val clip = ShortArray((bytes.size - 44) / 2) { i -> ((bytes[44 + i * 2].toInt() and 0xff) or (bytes[45 + i * 2].toInt() shl 8)).toShort() }
        scope.launch {
            var at = 0
            while (isActive) {
                delay(100)
                onSamples(ShortArray(SAMPLE_RATE / 10) { clip[(at + it) % clip.size] })
                at += SAMPLE_RATE / 10
            }
        }
        return true
    }

    override fun stop() = scope.cancel()
}

class FilePlayer(private val store: FolderStore) : AudioPlayer {
    private var player: AVAudioPlayer? = null

    override suspend fun load(key: String): Boolean {
        release()
        val path = store.path(key)
        player = withContext(Dispatchers.IO) {
            if (!NSFileManager.defaultManager.fileExistsAtPath(path)) return@withContext null
            runCatching { AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(path), error = null) }.getOrNull()?.takeIf { it.prepareToPlay() }
        }
        return player != null
    }

    override fun play() {
        // Without this, the silent switch would mute it.
        AVAudioSession.sharedInstance().run {
            setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionModeDefault, 0u, null)
            setActive(true, null)
        }
        player?.play()
    }

    override fun pause() { player?.pause() }
    override fun seek(seconds: Float) { player?.setCurrentTime(seconds.toDouble()) }
    override val position: Float get() = player?.currentTime?.toFloat() ?: 0f
    override val playing: Boolean get() = player?.playing ?: false

    override fun release() {
        val last = player ?: return
        last.stop()
        player = null
        // Lets music from another app carry on.
        AVAudioSession.sharedInstance().setActive(false, AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, null)
    }
}
