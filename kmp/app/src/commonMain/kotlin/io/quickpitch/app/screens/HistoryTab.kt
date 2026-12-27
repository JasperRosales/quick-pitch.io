package io.quickpitch.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.quickpitch.app.AppState
import io.quickpitch.app.Screen
import io.quickpitch.app.Tab
import io.quickpitch.app.ui.Choices
import io.quickpitch.app.ui.Emblem
import io.quickpitch.app.ui.EmptyArt
import io.quickpitch.app.ui.LineChart
import io.quickpitch.app.ui.OneLine
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.ScoreRing
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.press
import io.quickpitch.core.Modes
import io.quickpitch.core.Session
import io.quickpitch.core.clock
import kotlin.math.roundToInt

@Composable
fun HistoryTab(app: AppState) {
    val sessions by app.library.sessions.collectAsState()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val used = remember(sessions) { Modes.all.filter { mode -> sessions.any { it.take.modeId == mode.id } }.map { it.id } }
    val active = filter?.takeIf { it in used }
    val shown = remember(sessions, active) { sessions.filter { active == null || it.take.modeId == active } }
    val scored = remember(shown) { shown.filter { it.feedback.overall != null }.take(30).reversed() }

    Page {
        TopBar("History")
        if (sessions.isEmpty()) {
            Empty("No pitches yet", "Every pitch lands here with its feedback, so you can see yourself improve.", { EmptyArt(Mood.Sleep, it) }) {
                SolidButton("Start one") { app.tab = Tab.Pitch }
            }
            return@Page
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (used.size > 1) item(key = "filter") {
                Choices(listOf(null) + used, active, { if (it == null) "All" else Modes.byId(it).name }, Modifier.padding(bottom = 16.dp)) { filter = it }
            }
            item(key = "totals") { Totals(shown) }
            if (scored.size >= 3) item(key = "trend $active") {
                val scores = scored.map { it.feedback.overall!! }
                Panel(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) { LineChart(
                    values = scores,
                    range = 0..100,
                    description = "Scores from oldest to newest: ${scores.joinToString()}",
                    caption = { i -> if (i == null) "Latest ${scores.last()}, best ${scores.max()}" else "${scores[i]}: ${scored[i].take.topic}" },
                ) }
            }
            items(shown, key = { it.id }) { session ->
                SessionRow(session, app.platform.formatDate(session.createdAt), Modifier.animateItem()) { app.open(Screen.Review(session.id, fresh = false)) }
            }
        }
    }
}

@Composable
private fun Totals(sessions: List<Session>) {
    val minutes = remember(sessions) { (sessions.sumOf { it.take.elapsedSec.toDouble() } / 60).roundToInt() }
    val best = remember(sessions) { sessions.mapNotNull { it.feedback.overall }.maxOrNull() }
    Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Total("${sessions.size}", if (sessions.size == 1) "pitch" else "pitches", Modifier.weight(1f))
        Total(best?.toString() ?: "–", "best", Modifier.weight(1f))
        Total(if (minutes < 1) "<1" else "$minutes", if (minutes <= 1) "minute" else "minutes", Modifier.weight(1f))
    }
}

@Composable
private fun Total(value: String, what: String, modifier: Modifier) {
    Panel(modifier.semantics(mergeDescendants = true) {}, PaddingValues(16.dp)) {
        Text(value, style = Look.type.poster.copy(fontSize = 30.sp, lineHeight = 34.sp), maxLines = 1)
        OneLine(what, Modifier.padding(top = 2.dp), Look.type.small, Look.colors.soft)
    }
}

@Composable
private fun SessionRow(session: Session, date: String, modifier: Modifier, onOpen: () -> Unit) {
    Row(
        modifier.padding(horizontal = 20.dp).fillMaxWidth().press(onClick = onOpen).heightIn(min = 76.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Emblem(session.take.modeId, size = 52.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(session.take.topic, style = Look.type.heading.copy(fontSize = 16.sp, lineHeight = 22.sp), maxLines = 2)
            Text(
                "${Modes.byId(session.take.modeId).name}, ${clock(session.take.elapsedSec.roundToInt())}, $date",
                Modifier.padding(top = 3.dp), style = Look.type.small, color = Look.colors.soft, maxLines = 1,
            )
        }
        session.feedback.overall?.let { ScoreRing(it) }
    }
}

@Composable
fun ColumnScope.Empty(title: String, text: String, art: @Composable (Modifier) -> Unit, action: @Composable () -> Unit) {
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        art(Modifier.size(230.dp))
        Text(title, Modifier.padding(top = 20.dp), style = Look.type.poster.copy(fontSize = 32.sp, lineHeight = 38.sp), align = TextAlign.Center)
        Text(text, Modifier.padding(top = 10.dp, bottom = 24.dp).widthIn(max = 380.dp), color = Look.colors.soft, align = TextAlign.Center)
        action()
    }
}
