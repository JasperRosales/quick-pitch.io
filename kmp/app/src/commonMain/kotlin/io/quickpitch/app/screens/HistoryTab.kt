package io.quickpitch.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.Screen
import io.quickpitch.app.Tab
import io.quickpitch.app.ui.Choices
import io.quickpitch.app.ui.LineChart
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Rule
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
            Empty("No pitches yet", "Every pitch lands here with its feedback, so you can see yourself improve.") {
                SolidButton("Start one") { app.tab = Tab.Pitch }
            }
            return@Page
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (used.size > 1) item(key = "filter") {
                Choices(listOf(null) + used, active, { if (it == null) "All" else Modes.byId(it).name }, Modifier.padding(bottom = 16.dp)) { filter = it }
            }
            if (scored.size >= 3) item(key = "trend $active") {
                val scores = scored.map { it.feedback.overall!! }
                LineChart(
                    values = scores,
                    range = 0..100,
                    description = "Scores from oldest to newest: ${scores.joinToString()}",
                    caption = { i -> if (i == null) "Latest ${scores.last()}, best ${scores.max()}" else "${scores[i]}: ${scored[i].take.topic}" },
                    modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp),
                )
            }
            items(shown, key = { it.id }) { session ->
                SessionRow(session, app.platform.formatDate(session.createdAt), Modifier.animateItem()) { app.open(Screen.Review(session.id, fresh = false)) }
            }
        }
    }
}

@Composable
private fun SessionRow(session: Session, date: String, modifier: Modifier, onOpen: () -> Unit) {
    Column(modifier.padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().press(onClick = onOpen).heightIn(min = 72.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(session.take.topic, style = Look.type.heading, maxLines = 2)
                Text(
                    "${Modes.byId(session.take.modeId).name}, ${clock(session.take.elapsedSec.roundToInt())}, $date",
                    Modifier.padding(top = 4.dp), style = Look.type.small, color = Look.colors.soft,
                )
            }
            session.feedback.overall?.let { Text(it.toString(), Modifier.padding(start = 16.dp), style = Look.type.title) }
        }
        Rule()
    }
}

@Composable
fun ColumnScope.Empty(title: String, text: String, action: @Composable () -> Unit) {
    Column(Modifier.weight(1f).padding(20.dp), verticalArrangement = Arrangement.Center) {
        Text(title, style = Look.type.display)
        Text(text, Modifier.padding(top = 10.dp, bottom = 24.dp), color = Look.colors.soft)
        action()
    }
}
