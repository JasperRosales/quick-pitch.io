package io.quickpitch.app.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.ui.Choices
import io.quickpitch.app.ui.Field
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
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
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Setting("Appearance") {
                Choices(Theme.entries, settings.theme, { it.name }) { value -> app.update { it.copy(theme = value) } }
            }
            Setting("Thinking time before a quick pitch") {
                Choices(listOf(0, 15, 30, 60), settings.prepSeconds, { if (it == 0) "No limit" else "$it s" }) { value -> app.update { it.copy(prepSeconds = value) } }
            }
            Setting("Recordings", "Listen back to yourself after each pitch. About 2 MB a minute, deleted along with the pitch.") {
                Choices(listOf(true, false), settings.keepAudio, { if (it) "Keep" else "Don't keep" }) { value -> app.update { it.copy(keepAudio = value) } }
            }
            Setting("Gemini key", "Optional. Adds written feedback from Google's AI when you ask for it. Get a free key at aistudio.google.com. It is stored on this device without encryption.") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Field(
                        key, { key = it }, "Paste your key", Modifier.weight(1f).padding(end = 12.dp),
                        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                        transformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                    )
                    if (key.isNotEmpty()) LineButton(if (shown) "Hide" else "Show") { shown = !shown }
                }
            }
            Setting("Privacy", "Speech is recognised on this device. Nothing is uploaded unless you ask Gemini for an opinion, and then only the transcript.") {}
        }
    }
}

@Composable
private fun Setting(title: String, about: String? = null, control: @Composable () -> Unit) {
    Column(Modifier.padding(vertical = 14.dp)) {
        Text(title, Modifier.padding(horizontal = 20.dp), style = Look.type.strong)
        if (about != null) Text(about, Modifier.padding(horizontal = 20.dp).padding(top = 4.dp), color = Look.colors.soft)
        Column(Modifier.padding(top = 12.dp)) { control() }
    }
}
