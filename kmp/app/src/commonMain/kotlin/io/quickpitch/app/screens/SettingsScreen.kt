package io.quickpitch.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.ui.Field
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
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(app: AppState) {
    val settings by app.library.settings.collectAsState()
    var key by remember { mutableStateOf(settings.geminiKey) }
    var shown by remember { mutableStateOf(false) }
    fun saveKey() {
        if (key.trim() != settings.geminiKey) app.update { it.copy(geminiKey = key.trim()) }
    }
    LaunchedEffect(key) {
        delay(400)
        saveKey()
    }
    // Leaving straight after pasting must not lose the key.
    DisposableEffect(Unit) { onDispose { saveKey() } }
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
            Setting(Icons.Key, "Gemini key", "Optional. Adds written feedback from Google's AI when you ask for it. Get a free key at aistudio.google.com. It is stored on this device without encryption.") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Field(
                        key, { key = it }, "Paste your key", Modifier.weight(1f).padding(end = 12.dp),
                        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                        transformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                    )
                    if (key.isNotEmpty()) LineButton(if (shown) "Hide" else "Show") { shown = !shown }
                }
            }
            Setting(Icons.Lock, "Privacy", "Speech is recognised on this device. Nothing is uploaded unless you ask Gemini for an opinion, and then only the transcript.")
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
