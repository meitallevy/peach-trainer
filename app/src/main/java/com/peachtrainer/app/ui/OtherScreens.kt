package com.peachtrainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.data.Settings
import com.peachtrainer.app.data.Stats
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.update.Release
import com.peachtrainer.app.update.UpdateState

@Composable
fun StatsScreen(stats: Stats?, naming: NoteNaming) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Statistics", style = MaterialTheme.typography.headlineMedium)
        if (stats == null || stats.answers == 0) {
            Text("Finish your first drill and your progress will appear here.", style = MaterialTheme.typography.bodyLarge)
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Figure("${stats.masteryPercent}%", "Mastery", Modifier.weight(1f))
            Figure("${stats.accuracyPercent}%", "Accuracy", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Figure("${stats.answers}", "Answers", Modifier.weight(1f))
            Figure(practiceTime(stats.practiceMs), "Practice time", Modifier.weight(1f))
        }
        PeachCard {
            Text("Each note", style = MaterialTheme.typography.titleLarge)
            Text("Based on your latest 20 answers for the note", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
            Spacer(Modifier.height(8.dp))
            for (note in 0..11) {
                val score = stats.noteMastery[note]
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(naming.name(note), Modifier.width(48.dp), style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(
                        progress = { score?.toFloat() ?: 0f },
                        modifier = Modifier.weight(1f).height(12.dp),
                        color = Peach.Orange,
                        trackColor = Peach.Line,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    Text(
                        score?.let { "${(it * 100).toInt()}%" } ?: "New",
                        Modifier.width(56.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Peach.Quiet,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

private fun practiceTime(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    PeachCard(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = Peach.OrangeDeep)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
    }
}

@Composable
fun SettingsScreen(
    settings: Settings,
    update: UpdateState,
    version: String,
    onChange: (Settings) -> Unit,
    onCheck: () -> Unit,
    onInstall: (Release) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        PeachCard {
            Text("Note names", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (naming in NoteNaming.entries) {
                    val selected = naming == settings.naming
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Peach.Orange else Peach.Soft)
                            .selectable(selected, role = Role.RadioButton) { onChange(settings.copy(naming = naming)) }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(naming.label, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else Peach.Ink)
                    }
                }
            }
        }
        PeachCard {
            Text("During a drill", style = MaterialTheme.typography.titleLarge)
            Toggle("Play C first", "A reference note before every question", settings.referenceNote) {
                onChange(settings.copy(referenceNote = it))
            }
            Toggle("Reset your ear", "A short chord between questions, so the last note doesn’t help", settings.resetChord) {
                onChange(settings.copy(resetChord = it))
            }
        }
        UpdateCard(update, version, onCheck, onInstall)
    }
}

@Composable
private fun Toggle(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun UpdateCard(update: UpdateState, version: String, onCheck: () -> Unit, onInstall: (Release) -> Unit) {
    PeachCard {
        Text("App updates", style = MaterialTheme.typography.titleLarge)
        Text("You have version $version", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
        Spacer(Modifier.height(12.dp))
        when (update) {
            UpdateState.Idle -> CheckButton(onCheck)
            UpdateState.Checking -> Text("Checking GitHub…", style = MaterialTheme.typography.bodyLarge)
            UpdateState.UpToDate -> {
                Text("This is the newest version.", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(12.dp))
                CheckButton(onCheck)
            }
            UpdateState.NothingPublished -> {
                Text("No published version was found on GitHub.", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(12.dp))
                CheckButton(onCheck)
            }
            is UpdateState.Available -> {
                Text("Version ${update.release.version} is ready", style = MaterialTheme.typography.titleMedium)
                if (update.release.notes.isNotEmpty()) {
                    Text(update.release.notes, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
                ChunkyButton("Update", { onInstall(update.release) }, Modifier.fillMaxWidth())
            }
            is UpdateState.Downloading -> {
                Text("Downloading, ${update.percent}%", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator({ update.percent / 100f }, Modifier.fillMaxWidth(), color = Peach.Orange, trackColor = Peach.Line)
            }
            is UpdateState.Installing -> Text("Installing. The app will close when it’s done.", style = MaterialTheme.typography.bodyLarge)
            is UpdateState.Failed -> {
                Text(update.message, style = MaterialTheme.typography.bodyLarge, color = Peach.Bad)
                Spacer(Modifier.height(12.dp))
                val release = update.release
                if (release == null) CheckButton(onCheck) else ChunkyButton("Try again", { onInstall(release) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CheckButton(onCheck: () -> Unit) = ChunkyButton("Check now", onCheck, Modifier.fillMaxWidth(), quiet = true)
