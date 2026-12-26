package io.quickpitch.app

import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

fun main() {
    val app = AppState(desktopPlatform(dataFolder()), CoroutineScope(SupervisorJob() + Dispatchers.Main))
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Quick Pitch",
            state = rememberWindowState(size = DpSize(520.dp, 860.dp)),
            onKeyEvent = { event ->
                val back = event.key == Key.Escape && event.type == KeyEventType.KeyDown && app.canGoBack
                if (back) app.back()
                back
            },
        ) {
            remember { window.minimumSize = Dimension(360, 600) }
            App(app)
        }
    }
}

private fun dataFolder(): File {
    val home = File(System.getProperty("user.home"))
    val system = System.getProperty("os.name").lowercase()
    val base = when {
        "win" in system && "darwin" !in system -> System.getenv("APPDATA")?.let(::File) ?: File(home, "AppData/Roaming")
        "mac" in system -> File(home, "Library/Application Support")
        else -> System.getenv("XDG_DATA_HOME")?.let(::File) ?: File(home, ".local/share")
    }
    return File(base, "QuickPitch")
}
