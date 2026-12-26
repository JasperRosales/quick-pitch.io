package io.quickpitch.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.Screen
import io.quickpitch.app.rememberFilePicker
import io.quickpitch.app.ui.DeleteButton
import io.quickpitch.app.ui.Field
import io.quickpitch.app.ui.Icon
import io.quickpitch.app.ui.IconButton
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Rule
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.press
import io.quickpitch.core.Material
import io.quickpitch.core.MaterialKind
import io.quickpitch.core.clock
import io.quickpitch.core.countWords
import io.quickpitch.core.imports.Importer

private const val SPEAKING_RATE = 145

internal fun describe(material: Material): String {
    val words = material.wordCount
    val length = "about ${clock(words * 60 / SPEAKING_RATE)} aloud"
    val slides = material.segments.size
    return if (material.kind == MaterialKind.Slides) "$slides slide${if (slides == 1) "" else "s"}, $length" else "$words words, $length"
}

@Composable
fun MaterialsTab(app: AppState) {
    val materials by app.library.materials.collectAsState()
    val pick = rememberFilePicker(Importer.extensions) { file -> app.addFile(file) { app.open(Screen.MaterialView(it.id)) } }
    Page {
        TopBar("Materials")
        if (materials.isEmpty()) {
            Empty("Nothing here yet", "Bring a deck or a script. PowerPoint, Word, PDF and text files all work, and they stay on this device.") {}
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp)) {
                items(materials, key = { it.id }) { material ->
                    Column(Modifier.animateItem()) {
                        Row(
                            Modifier.fillMaxWidth().press { app.open(Screen.MaterialView(material.id)) }.heightIn(min = 72.dp).padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(material.title, style = Look.type.heading, maxLines = 2)
                                Text(describe(material), Modifier.padding(top = 4.dp), style = Look.type.small, color = Look.colors.soft)
                            }
                            Icon(Icons.Next, null, tint = Look.colors.soft)
                        }
                        Rule()
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LineButton("Write one", Modifier.weight(1f), Icons.Edit) { app.open(Screen.Editor(null)) }
            SolidButton("Add a file", Modifier.weight(1.2f), Icons.Plus, onClick = pick)
        }
    }
}

@Composable
fun MaterialScreen(app: AppState, id: String) {
    val materials by app.library.materials.collectAsState()
    val settings by app.library.settings.collectAsState()
    val material = materials.firstOrNull { it.id == id } ?: return
    val slides = material.kind == MaterialKind.Slides
    Page {
        TopBar(onBack = app::back) {
            if (!slides) IconButton(Icons.Edit, "Edit script") { app.open(Screen.Editor(material.id)) }
            DeleteButton("Delete this material") { app.delete(material) }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            item {
                Text(material.title, style = Look.type.title)
                Text(describe(material), Modifier.padding(top = 6.dp, bottom = 20.dp), style = Look.type.small, color = Look.colors.soft)
            }
            itemsIndexed(material.segments) { i, segment ->
                Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (slides) Text("Slide ${i + 1}", style = Look.type.small, color = Look.colors.soft)
                    if (segment.title.isNotBlank()) Text(segment.title, style = Look.type.heading)
                    if (segment.body.isNotBlank()) Text(segment.body, style = if (slides) Look.type.body else Look.type.reading)
                    if (segment.notes.isNotBlank()) Text(segment.notes, style = Look.type.reading, color = Look.colors.soft)
                }
            }
        }
        SolidButton("Pitch this", Modifier.fillMaxWidth().padding(20.dp)) { app.open(Screen.Setup(settings.lastMode, material.id)) }
    }
}

@Composable
fun EditorScreen(app: AppState, id: String?) {
    val existing = app.library.materials.value.firstOrNull { it.id == id }
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var text by rememberSaveable { mutableStateOf(existing?.let { Importer.asText(it.segments) }.orEmpty()) }
    val words = countWords(text)
    Page {
        TopBar(if (existing == null) "New script" else "Edit script", onBack = app::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Field(title, { title = it }, "Title", Modifier.fillMaxWidth(), style = Look.type.title)
            Field(
                text, { text = it }, "Write it the way you'd say it. Start a line with # to name a part.",
                Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 280.dp), style = Look.type.reading, singleLine = false,
            )
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (words == 0) "" else "$words words, about ${clock(words * 60 / SPEAKING_RATE)}", Modifier.weight(1f), style = Look.type.small, color = Look.colors.soft)
            SolidButton("Save", enabled = words > 0) {
                app.saveScript(id, title, text) { saved -> if (existing == null) app.replace(Screen.MaterialView(saved.id)) else app.back() }
            }
        }
    }
}
