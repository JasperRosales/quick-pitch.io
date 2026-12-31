package io.quickpitch.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.window.ComposeUIViewController
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.quickpitch.core.Http
import io.quickpitch.core.HttpReply
import io.quickpitch.core.Theme
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

/**
 * The whole app as one view controller. [clip] is a recording to use in place of the microphone, for the simulator.
 * [version] is this copy's own, if it has to be updated by hand. [onDark] says when the status bar needs light text.
 */
fun quickPitch(speech: SpeechEngine, clip: String?, version: String?, onDark: (Boolean) -> Unit): UIViewController {
    val app = AppState(iosPlatform(speech, clip, version), MainScope())
    return ComposeUIViewController {
        val settings by app.library.settings.collectAsState()
        val screen = app.screen
        // The stage is always dark and the splash always light.
        val dark = screen.onStage || screen != Screen.Splash && if (settings.theme == Theme.System) isSystemInDarkTheme() else settings.theme == Theme.Dark
        LaunchedEffect(dark) { onDark(dark) }
        App(app)
    }
}

private fun iosPlatform(speech: SpeechEngine, clip: String?, version: String?): Platform {
    val store = FolderStore()
    val dates = NSDateFormatter().apply {
        dateStyle = NSDateFormatterMediumStyle
        timeStyle = NSDateFormatterNoStyle
    }
    return Platform(
        store = store,
        mic = IosMic(speech, store, { clip != null || askForMicrophone() }, { if (clip != null) ClipFeed(clip) else MicFeed() }),
        player = FilePlayer(store),
        http = urlSession,
        readClipboard = Clipboard()::read,
        updater = version?.let(::ByHand),
        speaker = IosSpeaker(),
        formatDate = { dates.stringFromDate(NSDate.dateWithTimeIntervalSince1970(it / 1000.0)) },
    )
}

/** Apple doesn't let an app install anything, so this can only say that there is a newer version. */
private class ByHand(override val version: String) : Updater {
    override val file = "quick-pitch.ipa"
    override val installs = false
    override suspend fun download(release: Release, onProgress: (Float) -> Unit): String? = null
    override fun install() = Unit
}

/**
 * iOS asks permission each time an app reads something copied elsewhere, and asking takes the focus away and gives it
 * back, which looks like the speaker returning. So each thing that is copied is only read once.
 */
private class Clipboard {
    private var seen = -1L
    private var text: String? = null

    suspend fun read(): String? {
        val board = UIPasteboard.generalPasteboard
        if (board.changeCount != seen) {
            seen = board.changeCount
            text = if (board.hasStrings) board.string else null
        }
        return text
    }
}

private val urlSession = Http { url, headers, body ->
    val request = NSMutableURLRequest(uRL = NSURL(string = url)).apply {
        headers.forEach { (name, value) -> setValue(value, forHTTPHeaderField = name) }
        if (body != null) {
            setHTTPMethod("POST")
            setValue("application/json", forHTTPHeaderField = "Content-Type")
            setHTTPBody(body.encodeToByteArray().toData())
        }
    }
    suspendCancellableCoroutine { waiting ->
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            if (response is NSHTTPURLResponse) waiting.resume(HttpReply(response.statusCode.toInt(), data?.toByteArray()?.decodeToString().orEmpty()))
            else waiting.resumeWithException(IllegalStateException(error?.localizedDescription ?: "No reply"))
        }
        waiting.invokeOnCancellation { task.cancel() }
        task.resume()
    }
}

/** Types aren't filtered, because many apps mislabel Office files. The importer explains what it can't read. */
@Composable
actual fun rememberFilePicker(extensions: List<String>, onPicked: (Result<PickedFile>) -> Unit): () -> Unit {
    val screen = LocalUIViewController.current
    val picked by rememberUpdatedState(onPicked)
    // The picker only keeps a weak reference to this.
    val delegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                val file = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
                picked(runCatching { PickedFile(file.lastPathComponent ?: "file", checkNotNull(NSData.dataWithContentsOfURL(file)).toByteArray()) })
            }
        }
    }
    return {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
        picker.delegate = delegate
        screen.presentViewController(picker, animated = true, completion = null)
    }
}

@Composable
actual fun KeepAwake(on: Boolean) {
    DisposableEffect(on) {
        UIApplication.sharedApplication.idleTimerDisabled = on
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

/** The swipe from the left edge. */
@Composable
actual fun OnBack(enabled: Boolean, action: () -> Unit) =
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = enabled, onBackCompleted = action)
