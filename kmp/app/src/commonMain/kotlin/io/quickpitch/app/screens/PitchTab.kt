package io.quickpitch.app.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.Screen
import io.quickpitch.app.ui.Expand
import io.quickpitch.app.ui.IconButton
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.core.Modes

private const val ANY = "any"

@Composable
fun PitchTab(app: AppState) {
    val settings by app.library.settings.collectAsState()
    var chosen by rememberSaveable { mutableStateOf(settings.lastMode) }
    Page {
        TopBar("Quick Pitch.io") {
            IconButton(Icons.Settings, "Settings") { app.open(Screen.Preferences) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.Center) {
            for (mode in Modes.all) ModeRow(mode.name, mode.tagline, chosen == mode.id) { chosen = mode.id }
            ModeRow("Surprise me", "Any mode, any topic", chosen == ANY) { chosen = ANY }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LineButton("My topic", Modifier.weight(1f)) {
                app.open(Screen.Setup(chosen.takeIf { it != ANY } ?: settings.lastMode))
            }
            SolidButton("Quick pitch", Modifier.weight(1.4f), Icons.Shuffle) { app.open(Screen.Quick(chosen.takeIf { it != ANY })) }
        }
    }
}

/** The mode list is the page. The chosen one grows into a headline. */
@Composable
private fun ModeRow(name: String, tagline: String, chosen: Boolean, onSelect: () -> Unit) {
    val colors = Look.colors
    val grow by animateFloatAsState(if (chosen) 1f else 0f, tween(420, easing = Settle))
    Column(
        Modifier.fillMaxWidth()
            .selectable(chosen, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 6.dp),
    ) {
        Text(
            name,
            Modifier.graphicsLayer {
                val scale = .72f + .28f * grow
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, .5f)
            },
            style = Look.type.display,
            color = lerp(colors.soft, colors.ink, grow),
            maxLines = 1,
        )
        Expand(chosen) {
            Column {
                Text(tagline, color = colors.soft)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
