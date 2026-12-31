package io.quickpitch.app

import io.quickpitch.core.Speaker
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** Java has no voice of its own, so this borrows the one that comes with the computer. */
class DesktopSpeaker(private val command: List<String> = systemVoice()) : Speaker {
    override suspend fun say(text: String): Boolean {
        val process = try {
            runInterruptible(Dispatchers.IO) {
                ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            }
        } catch (_: IOException) { // No such program here.
            return false
        }
        return try {
            runInterruptible(Dispatchers.IO) {
                // Through the input rather than the command line, so nothing in the text can be taken for an option.
                process.outputStream.use { it.write((text.replace('\n', ' ') + "\n").encodeToByteArray()) }
                process.waitFor() == 0
            }
        } catch (_: IOException) {
            false
        } catch (e: CancellationException) {
            process.destroy()
            quiet()
            throw e
        }
    }

    /** On Linux the voice belongs to a service, which carries on after the program that asked has gone. */
    private fun quiet() {
        if ("spd-say" in command.last()) runCatching { ProcessBuilder("spd-say", "--cancel").start().waitFor(1, TimeUnit.SECONDS) }
    }
}

private fun systemVoice(): List<String> {
    val system = System.getProperty("os.name").lowercase()
    return when {
        "mac" in system -> listOf("say", "-f", "-")
        "windows" in system -> listOf(
            "powershell", "-NoProfile", "-Command",
            "[Console]::InputEncoding = [Text.Encoding]::UTF8; Add-Type -AssemblyName System.Speech; (New-Object System.Speech.Synthesis.SpeechSynthesizer).Speak([Console]::In.ReadToEnd())",
        )
        else -> listOf("sh", "-c", LINUX_VOICE)
    }
}

/** The text is only ever data here: it is read into a variable and passed on after "--". */
private const val LINUX_VOICE = "IFS= read -r line; exec spd-say --wait --language en -- \"\$line\""
