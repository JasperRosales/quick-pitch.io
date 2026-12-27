package io.quickpitch.app.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.quickpitch.app.AppState
import io.quickpitch.app.OnBack
import io.quickpitch.app.Screen
import io.quickpitch.app.rememberFilePicker
import io.quickpitch.app.ui.DeleteButton
import io.quickpitch.app.ui.EmptyArt
import io.quickpitch.app.ui.Field
import io.quickpitch.app.ui.IconButton
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Inks
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.press
import io.quickpitch.app.ui.skinOf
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
            Empty("Nothing here yet", "Bring a deck or a script. PowerPoint, Word, PDF and text files all work, and they stay on this device.", { EmptyArt(Mood.Idle, it, papers = true) }) {}
        } else {
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(materials, key = { it.id }) { material ->
                    Column(Modifier.animateItem().press { app.open(Screen.MaterialView(material.id)) }) {
                        MaterialThumb(material, Modifier.fillMaxWidth().aspectRatio(1.25f))
                        Text(material.title, Modifier.padding(top = 10.dp), style = Look.type.heading.copy(fontSize = 15.sp, lineHeight = 21.sp), maxLines = 2)
                        Text(remember(material) { describe(material) }, Modifier.padding(top = 2.dp), style = Look.type.small, color = Look.colors.soft)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LineButton("Write one", Modifier.weight(1f), Icons.Edit) { app.open(Screen.Editor(null)) }
            SolidButton("Add a file", Modifier.weight(1.2f), Icons.Plus, onClick = pick)
        }
    }
}

/** The first lines of a script or slide, as bars, so a preview keeps the shape of the real page. */
private fun previewLines(material: Material): List<Float> {
    val lines = mutableListOf<Float>()
    for (segment in material.segments) for (text in segment.spoken.removePrefix(segment.title).lines()) {
        var width = 0
        for (word in text.split(' ').filter { it.isNotBlank() }) {
            if (width > 0 && width + word.length > LINE) { lines += width / LINE.toFloat(); width = 0 }
            width += word.length + 1
        }
        if (width > 0) lines += width / LINE.toFloat()
        if (lines.size > 9) return lines
    }
    return lines
}

private const val LINE = 30

/** A small print of the material itself: blue for decks, yellow for scripts. */
@Composable
fun MaterialThumb(material: Material, modifier: Modifier = Modifier) {
    val slides = material.kind == MaterialKind.Slides
    val lines = remember(material) { previewLines(material) }
    val heading = material.segments.firstNotNullOfOrNull { it.title.takeIf(String::isNotBlank) } ?: material.title
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(if (slides) skinOf("elevator").ground else skinOf("business").ground).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        if (slides) Box(Modifier.fillMaxHeight(.66f).aspectRatio(1.6f).graphicsLayer { rotationZ = 5f }.clip(RoundedCornerShape(6.dp)).background(Inks.juice))
        Column(
            (if (slides) Modifier.fillMaxHeight(.66f).aspectRatio(1.6f) else Modifier.fillMaxHeight(.9f).aspectRatio(.86f).offset(y = 14.dp))
                .graphicsLayer { rotationZ = if (slides) -2f else 2f }.clip(RoundedCornerShape(6.dp)).background(Inks.cream).padding(10.dp),
        ) {
            Text(heading, style = Look.type.heading.copy(fontSize = 11.sp, lineHeight = 14.sp), color = Inks.ink, maxLines = 2)
            Canvas(Modifier.padding(top = 7.dp).fillMaxWidth().weight(1f)) {
                val step = 8.dp.toPx()
                lines.forEachIndexed { i, width ->
                    if ((i + 1) * step <= size.height) drawRoundRect(Inks.ink, Offset(0f, i * step), Size(size.width * width.coerceAtMost(1f), 3.dp.toPx()), CornerRadius(2.dp.toPx()), alpha = .28f)
                }
            }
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
                MaterialThumb(material, Modifier.fillMaxWidth().height(190.dp))
                Text(material.title, Modifier.padding(top = 18.dp), style = Look.type.poster.copy(fontSize = 30.sp, lineHeight = 36.sp))
                Text(remember(material) { describe(material) }, Modifier.padding(top = 6.dp, bottom = 18.dp), color = Look.colors.soft)
            }
            itemsIndexed(material.segments) { i, segment ->
                Panel(Modifier.padding(bottom = 10.dp)) {
                    if (slides) Text("Slide ${i + 1}", Modifier.padding(bottom = 6.dp), style = Look.type.small, color = Look.colors.soft)
                    if (segment.title.isNotBlank()) Text(segment.title, style = Look.type.heading)
                    if (segment.body.isNotBlank()) Text(segment.body, Modifier.padding(top = 6.dp), style = if (slides) Look.type.body else Look.type.reading)
                    if (segment.notes.isNotBlank()) Text(segment.notes, Modifier.padding(top = 10.dp), style = Look.type.reading, color = Look.colors.soft)
                }
            }
        }
        SolidButton("Pitch this", Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), Icons.Mic) { app.open(Screen.Setup(settings.lastMode, material.id)) }
    }
}

/** Android crashes if an app asks it to remember much more than this. */
private val LongText = Saver<MutableState<String>, String>({ state -> state.value.takeIf { it.length < 100_000 } }, { mutableStateOf(it) })

@Composable
fun EditorScreen(app: AppState, id: String?) {
    val existing = app.library.materials.value.firstOrNull { it.id == id }
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    val before = remember { existing?.let { Importer.asText(it.segments) }.orEmpty() }
    var text by rememberSaveable(saver = LongText) { mutableStateOf(before) }
    val words = countWords(text)
    val unsaved = words > 0 && (text != before || title != existing?.title.orEmpty())
    var warned by remember { mutableStateOf(false) }
    fun leave() {
        if (!unsaved || warned) return app.back()
        warned = true
        app.notice = "This isn't saved yet. Go back again to leave without saving."
    }
    LaunchedEffect(text, title) { warned = false }
    OnBack(unsaved && !warned, ::leave)
    Page {
        TopBar(if (existing == null) "New script" else "Edit script", onBack = ::leave)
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
