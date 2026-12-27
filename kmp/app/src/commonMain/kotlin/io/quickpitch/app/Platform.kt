package io.quickpitch.app

import androidx.compose.runtime.Composable
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.Http
import io.quickpitch.core.PitchMic
import io.quickpitch.core.Store

/** What each target has to provide. Everything else is shared. */
class Platform(
    val store: Store,
    val mic: PitchMic,
    val player: AudioPlayer,
    val http: Http,
    /** The text on the clipboard, or null if there is none or it is off limits. */
    val readClipboard: suspend () -> String?,
    /** A short date in the reader's own format. */
    val formatDate: (Long) -> String,
)

class PickedFile(val name: String, val bytes: ByteArray)

/** Returns a function that opens the system file picker. */
@Composable
expect fun rememberFilePicker(extensions: List<String>, onPicked: (Result<PickedFile>) -> Unit): () -> Unit

/** Stops the screen from sleeping while this is on screen. */
@Composable
expect fun KeepAwake()

/** The system back gesture or button, where there is one. */
@Composable
expect fun OnBack(enabled: Boolean, action: () -> Unit)
