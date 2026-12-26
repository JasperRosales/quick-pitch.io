package io.quickpitch.app.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.Plan
import io.quickpitch.app.rememberFilePicker
import io.quickpitch.app.ui.Choices
import io.quickpitch.app.ui.Expand
import io.quickpitch.app.ui.Field
import io.quickpitch.app.ui.Icon
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Label
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Rule
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.press
import io.quickpitch.core.Modes
import io.quickpitch.core.clock
import io.quickpitch.core.imports.Importer

/** Pitch something of your own: a topic you type, or a script or deck. */
@Composable
fun SetupScreen(app: AppState, initialMode: String, initialMaterial: String?) {
    val materials by app.library.materials.collectAsState()
    var modeId by rememberSaveable { mutableStateOf(initialMode) }
    val mode = Modes.byId(modeId)
    var topic by rememberSaveable { mutableStateOf("") }
    var seconds by rememberSaveable(modeId) { mutableIntStateOf(mode.defaultDuration) }
    var stance by rememberSaveable(modeId) { mutableStateOf(mode.stances.firstOrNull()) }
    var materialId by rememberSaveable { mutableStateOf(initialMaterial) }
    val material = materials.firstOrNull { it.id == materialId }
    val pick = rememberFilePicker(Importer.extensions) { file -> app.addFile(file) { materialId = it.id } }

    LaunchedEffect(Unit) { app.warmUp() }

    Page {
        TopBar("Your pitch", onBack = app::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Field(topic, { topic = it }, material?.title ?: "What are you pitching?", Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), style = Look.type.title)
            Spacer(Modifier.height(20.dp))
            Label("Mode")
            Choices(Modes.all, mode, { it.name }, Modifier.padding(top = 8.dp)) { modeId = it.id }
            Expand(mode.stances.isNotEmpty()) {
                Column(Modifier.padding(top = 24.dp)) {
                    Label("Your side")
                    Choices(mode.stances, stance, { it.orEmpty() }, Modifier.padding(top = 8.dp)) { stance = it }
                }
            }
            Spacer(Modifier.height(24.dp))
            Label("How long")
            Choices(mode.durations, seconds, ::clock, Modifier.padding(top = 8.dp)) { seconds = it }
            Spacer(Modifier.height(24.dp))
            Label("Follow a script or slides")
            Column(Modifier.padding(horizontal = 20.dp)) {
                for (item in materials) {
                    Row(
                        Modifier.fillMaxWidth().press { materialId = if (materialId == item.id) null else item.id }.heightIn(min = 56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                            Text(item.title, style = if (item.id == materialId) Look.type.strong else Look.type.body, maxLines = 1)
                            Text(describe(item), style = Look.type.small, color = Look.colors.soft)
                        }
                        if (item.id == materialId) Icon(Icons.Check, "Selected", tint = Look.colors.accent)
                    }
                    Rule()
                }
                Row(Modifier.fillMaxWidth().press(onClick = pick).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Add a file", Modifier.weight(1f), style = Look.type.strong)
                    Icon(Icons.Plus, null)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        SolidButton("Start", Modifier.fillMaxWidth().padding(20.dp)) {
            val title = topic.trim().ifEmpty { material?.title ?: "${mode.name} pitch" }
            app.perform(Plan(mode.id, title, stance, seconds, quick = false, material = material))
        }
    }
}
