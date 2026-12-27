package io.quickpitch.app.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.Stage
import io.quickpitch.app.Updates
import io.quickpitch.app.ui.Icon
import io.quickpitch.app.ui.IconButton
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Inks
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Shapes
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.press
import io.quickpitch.app.ui.skinOf
import kotlin.math.roundToInt

/** One tap moves to the newer version. It fills with juice as the download comes in. */
@Composable
fun UpdateBar(app: AppState, modifier: Modifier = Modifier, onLater: (() -> Unit)? = null) {
    val updates = app.updates
    val release = updates.release ?: return
    val browser = LocalUriHandler.current
    val full by animateFloatAsState(if (updates.stage == Stage.Ready) 1f else if (updates.stage == Stage.Loading) updates.progress else 0f, tween(260))
    val skin = skinOf("business")
    val megabytes = (release.bytes / 1e6).roundToInt()
    val (title, about) = when {
        updates.stage == Stage.Loading -> "Getting version ${release.version}" to "${(updates.progress * 100).roundToInt()}% of $megabytes MB"
        updates.stage == Stage.Ready -> "Version ${release.version} is ready" to "Tap to install it."
        !updates.installs -> "Version ${release.version} is out" to "Tap to see how to get it."
        updates.note != null -> "Tap to try again" to updates.note!!
        else -> "Update to version ${release.version}" to "One tap, $megabytes MB. Your pitches stay."
    }
    Row(
        modifier.fillMaxWidth().clip(Shapes.control).background(skin.ground)
            .drawBehind { drawRect(Inks.juice, size = Size(size.width * full, size.height)) }.heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).press {
                if (updates.installs) updates.update()
                else runCatching { browser.openUri(Updates.PAGE) }.onFailure { app.notice = "Couldn't open your browser." }
            }.padding(start = 18.dp, end = if (onLater == null) 18.dp else 0.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Download, null, tint = Inks.ink, size = 22.dp)
            Column(Modifier.padding(start = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(title, style = Look.type.strong, color = Inks.ink)
                Text(about, Modifier.padding(top = 2.dp), style = Look.type.small, color = Inks.ink)
            }
        }
        if (onLater != null && updates.stage != Stage.Loading) IconButton(Icons.Close, "Later", tint = Inks.ink, onClick = onLater)
    }
}
