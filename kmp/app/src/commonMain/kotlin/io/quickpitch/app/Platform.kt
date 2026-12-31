package io.quickpitch.app

import androidx.compose.runtime.Composable
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.Http
import io.quickpitch.core.PitchMic
import io.quickpitch.core.Speaker
import io.quickpitch.core.Store

/** What each target has to provide. Everything else is shared. */
class Platform(
    val store: Store,
    val mic: PitchMic,
    val player: AudioPlayer,
    val http: Http,
    /** The text on the clipboard, or null if there is none or it is off limits. */
    val readClipboard: suspend () -> String?,
    /** Null where something else keeps the app up to date, such as an app store or a browser. */
    val updater: Updater? = null,
    /** The voice of the partner in a live Q&A. Without one, the questions are only shown. */
    val speaker: Speaker = Speaker { false },
    /** A short date in the reader's own format. */
    val formatDate: (Long) -> String,
)

/** How this copy of the app moves to a newer version. */
interface Updater {
    /** This copy's own version, such as 1.0.4. */
    val version: String

    /** The beta is a separate app that only moves to newer betas. */
    val beta: Boolean get() = false

    /** The file in each release that is for this device. */
    val file: String

    /** False if the person has to install it themselves. */
    val installs: Boolean

    /** Fetches and checks the file. Returns what went wrong, or null. */
    suspend fun download(release: Release, onProgress: (Float) -> Unit): String?

    /** Hands the downloaded file to the system, which asks the person to confirm. */
    fun install()
}

class PickedFile(val name: String, val bytes: ByteArray)

/** Returns a function that opens the system file picker. */
@Composable
expect fun rememberFilePicker(extensions: List<String>, onPicked: (Result<PickedFile>) -> Unit): () -> Unit

/** Stops the screen from sleeping while [on]. Only [App] calls this, because a second caller would switch it off for the first. */
@Composable
expect fun KeepAwake(on: Boolean)

/** The system back gesture or button, where there is one. */
@Composable
expect fun OnBack(enabled: Boolean, action: () -> Unit)
