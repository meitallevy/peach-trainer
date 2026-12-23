package com.peachtrainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.data.Settings
import com.peachtrainer.app.data.SkillStats
import com.peachtrainer.app.data.Stats
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.Transposition
import com.peachtrainer.app.sound.Timbre
import com.peachtrainer.app.update.Release
import com.peachtrainer.app.update.UpdateState
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun StatsScreen(stats: Stats?, skills: List<Skill>, names: NoteNames) {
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
            Figure(practiceTime(stats.totalMs), "Practice time", Modifier.weight(1f))
        }
        WeekCard(stats)
        for (skill in skills) {
            CompositionLocalProvider(LocalAccent provides skill.accent) { SkillCard(skill, stats.skills.getValue(skill), names) }
        }
    }
}

/** Practice per day, with the user's own records. */
@Composable
private fun WeekCard(stats: Stats) {
    PeachCard {
        val total = stats.week.sumOf { it.second }
        Text("Last 7 days", style = MaterialTheme.typography.titleLarge)
        Text("${practiceTime(total)} of practice", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
        Spacer(Modifier.height(12.dp))
        val most = stats.week.maxOf { it.second }.coerceAtLeast(1)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((date, ms) in stats.week) {
                val day = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "$day, ${practiceTime(ms)}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (ms == 0L) "" else "${minutes(ms)}", style = MaterialTheme.typography.labelMedium, color = Peach.Quiet)
                    Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.BottomCenter) {
                        val share = (ms.toFloat() / most).coerceAtLeast(0.04f)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(share)
                                .background(if (ms == 0L) Peach.Line else Peach.Orange, RoundedCornerShape(6.dp)),
                        )
                    }
                    Text(day, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, softWrap = false)
                }
            }
        }
        Text("Minutes per day", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
        Spacer(Modifier.height(12.dp))
        Record("Days in a row", "${stats.streak}")
        Record("Best day", practiceTime(stats.bestDayMs))
        Record("Best week", practiceTime(stats.bestWeekMs))
    }
}

@Composable
private fun Record(label: String, value: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SkillCard(skill: Skill, stats: SkillStats, names: NoteNames) {
    var open by rememberSaveable(skill) { mutableStateOf(false) }
    PeachCard(Modifier.clickable(onClickLabel = if (open) "Hide details" else "Show details") { open = !open }) {
        Text(skill.label, style = MaterialTheme.typography.titleLarge)
        Text(
            if (stats.answers == 0) "Not practised yet" else "${stats.accuracyPercent}% right in ${stats.answers} answers",
            style = MaterialTheme.typography.bodyMedium,
            color = Peach.Quiet,
        )
        Spacer(Modifier.height(10.dp))
        ScoreRow("Mastery", stats.masteryPercent / 100.0, 84)
        if (open) {
            Text(
                "Each score comes from your latest 20 answers and fades if you stop practising.",
                Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Peach.Quiet,
            )
            for (item in skill.items) ScoreRow(item.name(names), stats.scores[item.id], if (skill == Skill.NOTES) 52 else 132)
        } else {
            Text("Tap for details", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, color = LocalAccent.current.deep)
        }
    }
}

@Composable
private fun ScoreRow(label: String, score: Double?, labelWidth: Int) {
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(labelWidth.dp).padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
        LinearProgressIndicator(
            progress = { score?.toFloat() ?: 0f },
            modifier = Modifier.weight(1f).height(12.dp),
            color = LocalAccent.current.main,
            trackColor = Peach.Line,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Text(
            score?.let { "${(it * 100).toInt()}%" } ?: "New",
            Modifier.width(52.dp),
            style = MaterialTheme.typography.labelMedium,
            color = Peach.Quiet,
            textAlign = TextAlign.End,
        )
    }
}

private fun minutes(ms: Long): Long = (ms + 59_999) / 60_000

private fun practiceTime(ms: Long): String {
    val minutes = minutes(ms)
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
    onPlacement: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onCheck: () -> Unit,
    onInstall: (Release) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        OptionCard("Instrument") {
            for (timbre in Timbre.entries) {
                ChoiceChip(timbre.label, timbre == settings.timbre, { onChange(settings.copy(timbre = timbre)) }, single = true)
            }
            ChoiceChip("Random", settings.timbre == null, { onChange(settings.copy(timbre = null)) }, single = true)
        }
        OptionCard("Note names") {
            for (naming in NoteNaming.entries) {
                ChoiceChip(
                    naming.label,
                    naming == settings.names.naming,
                    { onChange(settings.copy(names = settings.names.copy(naming = naming))) },
                    single = true,
                )
            }
        }
        PeachCard {
            Text("Transposed note names", style = MaterialTheme.typography.titleLarge)
            Text(
                "For instruments that write a different note from the one that sounds. Lesson texts stay the same.",
                style = MaterialTheme.typography.bodyMedium,
                color = Peach.Quiet,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (transposition in Transposition.entries) {
                    ChoiceChip(
                        transposition.label,
                        transposition == settings.names.transposition,
                        { onChange(settings.copy(names = settings.names.copy(transposition = transposition))) },
                        single = true,
                    )
                }
            }
        }
        PeachCard {
            Text("Note drills", style = MaterialTheme.typography.titleLarge)
            Toggle("Play C first", "A reference note before every question", settings.referenceNote) {
                onChange(settings.copy(referenceNote = it))
            }
            Toggle("Reset your ear", "A short chord between questions, so the last note doesn’t help", settings.resetChord) {
                onChange(settings.copy(resetChord = it))
            }
        }
        PeachCard {
            Text("Trainers", style = MaterialTheme.typography.titleLarge)
            Text("Switched-off trainers leave the path and today’s session. Your progress is kept.", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
            for (skill in Skill.entries) {
                val isOn = skill !in settings.hidden
                Toggle(skill.label, null, isOn) { on ->
                    // At least one has to stay.
                    if (on || settings.skills.size > 1) {
                        onChange(settings.copy(hidden = if (on) settings.hidden - skill else settings.hidden + skill))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            ChunkyButton("Take the placement test", onPlacement, Modifier.fillMaxWidth(), quiet = true)
        }
        BackupCard(onExport, onImport)
        UpdateCard(update, version, onCheck, onInstall)
    }
}

@Composable
private fun Toggle(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun BackupCard(onExport: () -> Unit, onImport: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    PeachCard {
        Text("Backup", style = MaterialTheme.typography.titleLarge)
        Text(
            "Uninstalling the app deletes your progress. A backup file keeps progress, lesson changes and settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = Peach.Quiet,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ChunkyButton("Save", onExport, Modifier.weight(1f), quiet = true)
            ChunkyButton("Restore", { confirming = true }, Modifier.weight(1f), quiet = true)
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            containerColor = Peach.Card,
            title = { Text("Replace everything?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Restoring a backup replaces the progress, lesson changes and settings that are in the app now.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                TextButton({ confirming = false; onImport() }) { Text("Choose a backup", style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                TextButton({ confirming = false }) { Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Peach.Quiet) }
            },
        )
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
