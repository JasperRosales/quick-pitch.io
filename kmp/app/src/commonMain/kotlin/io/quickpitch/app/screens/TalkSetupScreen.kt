package io.quickpitch.app.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.quickpitch.app.AppState
import io.quickpitch.app.sharedPoster
import io.quickpitch.app.ui.Expand
import io.quickpitch.app.ui.Field
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.PanelTitle
import io.quickpitch.app.ui.Segments
import io.quickpitch.app.ui.Shapes
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Spout
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.outfitOf
import io.quickpitch.app.ui.skinOf
import io.quickpitch.core.Modes
import io.quickpitch.core.Partners
import io.quickpitch.core.TalkPlan

private val lengths = listOf(3, 5, 7)

/** Who to talk to, and about what. */
@Composable
fun TalkSetupScreen(app: AppState, initialMode: String, initialTopic: String) {
    val connected = app.library.settings.collectAsState().value.geminiKey.isNotBlank()
    var modeId by rememberSaveable { mutableStateOf(initialMode) }
    val mode = Modes.byId(modeId)
    var topic by rememberSaveable { mutableStateOf(initialTopic) }
    var stance by rememberSaveable(modeId) { mutableStateOf(mode.stances.firstOrNull()) }
    var questions by rememberSaveable { mutableIntStateOf(5) }
    var online by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { app.warmUp() }

    val skin = skinOf(mode.id)
    val ground by animateColorAsState(skin.ground, tween(400))
    val partner = Partners.name(mode)

    Page {
        TopBar("Live Q&A", onBack = app::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(250.dp).sharedPoster().clip(Shapes.poster).background(ground)) {
                Column(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, end = 150.dp, bottom = 22.dp)) {
                    Text(partner, style = Look.type.title, color = skin.on)
                    Text("Asks out loud, listens, and replies by itself", Modifier.padding(top = 4.dp), style = Look.type.small, color = skin.on)
                }
                Spout(Mood.Tell, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 8.dp).size(124.dp, 148.dp), outfitOf(mode.id), skin.on)
                Field(
                    topic, { topic = it }, if (mode.id == "interview") "Which job is it for?" else "What's it about?",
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
                Panel {
                    PanelTitle(Icons.Target, "How many questions")
                    Segments(lengths, questions, Int::toString, Modifier.padding(top = 14.dp), track = Look.colors.paper) { questions = it }
                }
                Panel {
                    PanelTitle(Icons.Lock, "Who thinks of the replies")
                    if (connected) Segments(listOf(false, true), online, { if (it) "Gemini" else "This device" }, Modifier.padding(top = 14.dp), track = Look.colors.paper) { online = it }
                    Text(
                        if (connected && online) "Closer follow-ups, but it needs a connection. It sends the topic and the words of the conversation to Google. The recording stays here."
                        else "Works without a connection. Your device listens, picks up on what was missing and asks about it. Nothing you say is sent anywhere.",
                        Modifier.padding(top = 14.dp), style = Look.type.small, color = Look.colors.soft,
                    )
                }
            }
        }
        SolidButton("Start talking", Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), Icons.Mic) {
            // Without a topic, one from the mode's own list gives the partner something to ask about.
            val about = topic.trim().ifEmpty { if (mode.id == "interview") "" else mode.topics.random() }
            app.talk(TalkPlan(mode.id, about.ifEmpty { "Job interview" }, stance, questions, online = connected && online))
        }
    }
}
