package io.quickpitch.app.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.quickpitch.app.AppState
import io.quickpitch.app.Plan
import io.quickpitch.app.rememberFilePicker
import io.quickpitch.app.sharedPoster
import io.quickpitch.app.ui.Emblem
import io.quickpitch.app.ui.Expand
import io.quickpitch.app.ui.Field
import io.quickpitch.app.ui.Icon
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.OneLine
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.PanelTitle
import io.quickpitch.app.ui.Segments
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.Shapes
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Spout
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.outfitOf
import io.quickpitch.app.ui.press
import io.quickpitch.app.ui.rememberPuppet
import io.quickpitch.app.ui.skinOf
import io.quickpitch.core.Mode
import io.quickpitch.core.Modes
import io.quickpitch.core.imports.Importer
import kotlinx.coroutines.flow.first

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

    val skin = skinOf(mode.id)
    val ground by animateColorAsState(skin.ground, tween(400))
    val puppet = rememberPuppet(Mood.Idle)
    LaunchedEffect(modeId, seconds, stance, materialId) { puppet.poke() }

    Page {
        TopBar("Your pitch", onBack = app::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(270.dp).sharedPoster().clip(Shapes.poster).background(ground)) {
                Column(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, end = 150.dp, bottom = 22.dp)) {
                    Text(mode.name, style = Look.type.title, color = skin.on)
                    Text(mode.tagline, Modifier.padding(top = 4.dp), style = Look.type.small, color = skin.on)
                }
                Spout(Mood.Idle, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 8.dp).size(132.dp, 158.dp), outfitOf(mode.id), skin.on, puppet = puppet)
                Field(
                    topic, { topic = it }, material?.title ?: "What's your pitch?",
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp), style = Look.type.title.copy(fontSize = 26.sp, lineHeight = 34.sp), color = skin.on,
                )
            }
            ModePicker(mode) { modeId = it.id }
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Expand(mode.stances.isNotEmpty()) {
                    Panel {
                        PanelTitle(Icons.Chat, "Your side")
                        Segments(mode.stances, stance, { it.orEmpty() }, Modifier.padding(top = 14.dp), track = Look.colors.paper) { stance = it }
                    }
                }
                TimePanel(mode, seconds) { seconds = it }
            }
            Panel(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), PaddingValues(vertical = 20.dp)) {
                PanelTitle(Icons.Papers, "Follow a script or slides", Modifier.padding(horizontal = 20.dp))
                Row(
                    Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (item in materials) {
                        val picked = item.id == materialId
                        val ring by animateFloatAsState(if (picked) 1f else 0f, tween(260, easing = Settle))
                        Column(
                            Modifier.width(132.dp).press(role = Role.Checkbox) { materialId = if (picked) null else item.id }
                                .semantics { selected = picked },
                        ) {
                            Box(Modifier.border(3.dp, Look.colors.ink.copy(alpha = ring), RoundedCornerShape(18.dp)).padding(5.dp)) {
                                MaterialThumb(item, Modifier.fillMaxWidth().height(88.dp))
                                if (picked) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(Look.colors.ink), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Check, null, tint = Look.colors.paper, size = 16.dp)
                                }
                            }
                            Text(item.title, Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp), style = if (picked) Look.type.small.copy(fontWeight = FontWeight.SemiBold) else Look.type.small, maxLines = 1)
                        }
                    }
                    AddTile(Modifier.width(132.dp).padding(5.dp).height(88.dp), pick)
                }
            }
        }
        SolidButton("Start", Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), Icons.Mic) {
            val title = topic.trim().ifEmpty { material?.title ?: "${mode.name} pitch" }
            app.perform(Plan(mode.id, title, stance, seconds, quick = false, material = material))
        }
    }
}

@Composable
internal fun ModePicker(mode: Mode, onSelect: (Mode) -> Unit) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    // The mode you came with can start past the edge, so bring it to the middle.
    LaunchedEffect(mode) {
        val width = snapshotFlow { scroll.viewportSize }.first { it > 0 }
        val middle = with(density) { (14.dp + 78.dp * Modes.all.indexOf(mode) + 39.dp).roundToPx() }
        scroll.animateScrollTo(middle - width / 2, tween(420, easing = Settle))
    }
    Row(Modifier.horizontalScroll(scroll).padding(horizontal = 14.dp, vertical = 14.dp)) {
        for (option in Modes.all) {
            val picked = option == mode
            val lift by animateFloatAsState(if (picked) 1f else 0f, spring(dampingRatio = .55f, stiffness = 420f))
            Column(
                Modifier.width(78.dp).selectable(picked, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onSelect(option) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Emblem(
                    option.id,
                    Modifier.graphicsLayer {
                        val scale = .86f + .16f * lift
                        scaleX = scale
                        scaleY = scale
                    },
                    size = 56.dp,
                )
                OneLine(option.name, Modifier.padding(top = 6.dp), if (picked) Look.type.small.copy(fontWeight = FontWeight.SemiBold) else Look.type.small, if (picked) Look.colors.ink else Look.colors.soft)
            }
        }
    }
}

@Composable
private fun AddTile(modifier: Modifier, onClick: () -> Unit) {
    val line = Look.colors.soft
    Column(
        modifier.press(onClick = onClick).drawBehind {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            drawRoundRect(line, cornerRadius = CornerRadius(14.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = dash))
        },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Plus, null)
        Text("Add a file", Modifier.padding(top = 4.dp), style = Look.type.small)
    }
}
