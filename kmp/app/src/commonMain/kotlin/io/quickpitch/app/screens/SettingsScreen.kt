package io.quickpitch.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.Stage
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.PanelTitle
import io.quickpitch.app.ui.Segments
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.core.Theme

private const val PAGES = "https://github.com/JasperRosales/quick-pitch.io/blob"

@Composable
fun SettingsScreen(app: AppState) {
    val settings by app.library.settings.collectAsState()
    val browser = LocalUriHandler.current
    Page {
        TopBar("Settings", onBack = app::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Setting(Icons.Contrast, "Appearance") {
                Segments(Theme.entries, settings.theme, { it.name }, track = Look.colors.paper) { value -> app.update { it.copy(theme = value) } }
            }
            Setting(Icons.Clock, "Thinking time", "How long you get with a quick pitch topic before you're on.") {
                Segments(listOf(0, 15, 30, 60), settings.prepSeconds, { if (it == 0) "No limit" else "$it s" }, track = Look.colors.paper) { value -> app.update { it.copy(prepSeconds = value) } }
            }
            Setting(Icons.Mic, "Recordings", "Listen back to yourself after each pitch. About 2 MB a minute, deleted along with the pitch.") {
                Segments(listOf(true, false), settings.keepAudio, { if (it) "Keep" else "Don't keep" }, track = Look.colors.paper) { value -> app.update { it.copy(keepAudio = value) } }
            }
            GeminiPanel(app)
            Setting(Icons.Lock, "Privacy", "Speech is recognized on this device. Nothing is uploaded unless you ask Gemini. For an opinion it gets the transcript, topic, timing and slip counts. For new topics it gets the kind of pitch and the subject you type. With a free Gemini key, Google may use what you send to improve its products." +
                (if (app.updates.version != null) " The app also asks GitHub if there is a newer version, and says nothing about you." else "")) {
                LineButton("Read the privacy policy", Modifier.fillMaxWidth(), fill = Look.colors.paper) { runCatching { browser.openUri("$PAGES/${if (app.updates.beta) "beta" else "main"}/PRIVACY.md") }.onFailure { app.notice = "Couldn't open your browser." } }
            }
            app.updates.version?.let { version ->
                Setting(Icons.Download, "Version $version", app.updates.note.takeIf { app.updates.release == null }) {
                    if (app.updates.release != null) UpdateBar(app)
                    else LineButton(if (app.updates.stage == Stage.Checking) "Checking" else "Check for updates", Modifier.fillMaxWidth(), fill = Look.colors.paper) { app.updates.check(asked = true) }
                }
            }
            Text(
                "Speech recognition by Vosk and, on Android, by sherpa-onnx with the Kroko ASR model from Banafo, shared under CC BY-SA.",
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = Look.type.small, color = Look.colors.soft,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Setting(icon: ImageVector, title: String, about: String? = null, control: (@Composable () -> Unit)? = null) {
    Panel {
        PanelTitle(icon, title)
        if (about != null) Text(about, Modifier.padding(top = 8.dp), color = Look.colors.soft)
        if (control != null) Column(Modifier.padding(top = 14.dp)) { control() }
    }
}
