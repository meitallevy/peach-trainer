package com.peachtrainer.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.Octave
import com.peachtrainer.app.music.Play
import com.peachtrainer.app.music.Skill

/** Choose exactly what to practise. */
@Composable
fun CustomScreen(
    skills: List<Skill>,
    drill: Lesson,
    names: NoteNames,
    onSkill: (Skill) -> Unit,
    onChange: (Lesson) -> Unit,
    onStart: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Custom drill", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.headlineMedium)
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (skill in skills) {
                    CompositionLocalProvider(LocalAccent provides skill.accent) {
                        ChoiceChip(skill.label, skill == drill.skill, { onSkill(skill) }, single = true)
                    }
                }
            }
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OptionCard("What to ask") { ItemChips(drill.skill, drill.items, names) { onChange(drill.copy(items = it)) } }
                SoundOptions(drill, onChange)
                OptionCard("Questions") {
                    for (count in listOf(10, 20, 40)) {
                        ChoiceChip("$count", drill.questions == count, { onChange(drill.copy(questions = count)) }, single = true)
                    }
                }
            }
        }
        ChunkyButton(
            if (drill.items.size < 2) "Choose at least two" else "Start ${drill.questions} questions",
            onStart,
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            enabled = drill.items.size >= 2,
        )
    }
}

/** How the sounds are played. Each trainer has its own choices. */
@Composable
fun SoundOptions(lesson: Lesson, onChange: (Lesson) -> Unit) {
    when (lesson.skill) {
        Skill.NOTES -> OptionCard("Octave") {
            for (octave in Octave.entries) {
                ChoiceChip(octave.label, octave in lesson.octaves, { onChange(lesson.copy(octaves = lesson.octaves.toggled(octave))) })
            }
        }
        Skill.INTERVALS -> PlayOptions(lesson, listOf(Play.UP to "Up", Play.DOWN to "Down", Play.TOGETHER to "Together"), onChange)
        Skill.CHORDS -> {
            PlayOptions(lesson, listOf(Play.TOGETHER to "Together", Play.UP to "One by one"), onChange)
            OptionCard("Inversions") {
                listOf("Root position", "First", "Second").forEachIndexed { i, label ->
                    ChoiceChip(label, i in lesson.inversions, { onChange(lesson.copy(inversions = lesson.inversions.toggled(i))) })
                }
            }
            OptionCard("Voicing") {
                ChoiceChip("Close", !lesson.open, { onChange(lesson.copy(open = false)) }, single = true)
                ChoiceChip("Open", lesson.open, { onChange(lesson.copy(open = true)) }, single = true)
            }
        }
        Skill.SCALES -> PlayOptions(lesson, listOf(Play.UP to "Up", Play.DOWN to "Down"), onChange)
        Skill.PROGRESSIONS -> Unit
    }
}

@Composable
private fun PlayOptions(lesson: Lesson, options: List<Pair<Play, String>>, onChange: (Lesson) -> Unit) {
    OptionCard("How it’s played") {
        for ((play, label) in options) {
            ChoiceChip(label, play in lesson.play, { onChange(lesson.copy(play = lesson.play.toggled(play))) })
        }
    }
}

/** All items of a trainer, in teaching order. */
@Composable
fun ItemChips(skill: Skill, chosen: List<String>, names: NoteNames, onChange: (List<String>) -> Unit) {
    for (item in skill.items) {
        ChoiceChip(item.name(names), item.id in chosen, {
            val now = if (item.id in chosen) chosen - item.id else chosen + item.id
            onChange(skill.items.map { it.id }.filter { it in now })
        })
    }
}

/** Adds or removes, but never leaves the list empty. */
private fun <T> List<T>.toggled(value: T): List<T> = if (value in this) (this - value).ifEmpty { this } else this + value

@Composable
fun OptionCard(title: String, content: @Composable () -> Unit) {
    PeachCard {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}
