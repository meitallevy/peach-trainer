package com.peachtrainer.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.lessons.Ask
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.Writing
import com.peachtrainer.app.music.Clef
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
            SkillTabs(skills, drill.skill, onSkill)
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
        val isReady = drill.items.count(drill::reaches) >= 2
        ChunkyButton(
            if (!isReady) "Choose at least two" else "Start ${drill.questions} questions",
            onStart,
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            enabled = isReady,
        )
    }
}

/** How the questions sound or look. Each trainer has its own choices. */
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
            InversionOptions(lesson, onChange)
            OptionCard("Voicing") {
                ChoiceChip("Close", !lesson.open, { onChange(lesson.copy(open = false)) }, single = true)
                ChoiceChip("Open", lesson.open, { onChange(lesson.copy(open = true)) }, single = true)
            }
        }
        Skill.SCALES -> PlayOptions(lesson, listOf(Play.UP to "Up", Play.DOWN to "Down"), onChange)
        Skill.PROGRESSIONS -> Unit
        Skill.FRETBOARD -> {
            AskOptions(lesson, "Name the note", "Find it on the neck", onChange)
            StringOptions("Strings", lesson, 6 downTo 1, onChange)
            OptionCard("Frets") {
                for ((from, to) in listOf(0 to 4, 0 to 7, 5 to 9, 5 to 12, 0 to 12)) {
                    val isOn = lesson.lowestFret == from && lesson.highestFret == to
                    ChoiceChip("$from–$to", isOn, { onChange(lesson.copy(lowestFret = from, highestFret = to)) }, single = true)
                }
            }
        }
        Skill.SHAPES -> AskOptions(lesson, "Name the shape", "Find the shape", onChange)
        Skill.BARRE -> {
            AskOptions(lesson, "Name the chord", "Find the chord", onChange)
            StringOptions("String of the root", lesson, 6 downTo 5, onChange)
        }
        Skill.READING -> {
            AskOptions(lesson, "Name the note", "Find the note", onChange)
            ClefOptions(lesson, onChange)
            OptionCard("Extra lines") {
                for (lines in 0..2) ChoiceChip(if (lines == 0) "None" else "Up to $lines", lesson.extraLines == lines, { onChange(lesson.copy(extraLines = lines)) }, single = true)
            }
        }
        Skill.WRITTEN_INTERVALS -> {
            AskOptions(lesson, "Name it", "Find it", onChange)
            WritingOptions(lesson, onChange)
            PlayOptions(lesson, listOf(Play.UP to "Up", Play.DOWN to "Down", Play.TOGETHER to "Together"), onChange, "Direction")
            ClefOptions(lesson, onChange)
        }
        Skill.BUILD_INTERVALS -> {
            PlayOptions(lesson, listOf(Play.UP to "Up", Play.DOWN to "Down"), onChange, "Direction")
            StartOptions(lesson, onChange)
            KeyNameOptions(lesson, onChange)
        }
        Skill.BUILD_CHORDS -> {
            StartOptions(lesson, onChange)
            KeyNameOptions(lesson, onChange)
        }
        Skill.WRITTEN_CHORDS -> {
            AskOptions(lesson, "Name it", "Find it", onChange)
            WritingOptions(lesson, onChange)
            InversionOptions(lesson, onChange)
            ClefOptions(lesson, onChange)
        }
        Skill.WRITTEN_SCALES -> {
            AskOptions(lesson, "Name it", "Find it", onChange)
            WritingOptions(lesson, onChange)
            ClefOptions(lesson, onChange)
        }
        Skill.KEYS -> {
            AskOptions(lesson, "Name the key", "Find the signature", onChange)
            OptionCard("Shown as") {
                for ((writing, label) in listOf(Writing.STAFF to "Key signature", Writing.LETTERS to "Number of sharps or flats")) {
                    ChoiceChip(label, writing in lesson.writing, { onChange(lesson.copy(writing = lesson.writing.toggled(writing))) })
                }
            }
            ClefOptions(lesson, onChange)
        }
    }
}

@Composable
private fun InversionOptions(lesson: Lesson, onChange: (Lesson) -> Unit) = OptionCard("Inversions") {
    listOf("Root position", "First", "Second").forEachIndexed { i, label ->
        ChoiceChip(label, i in lesson.inversions, { onChange(lesson.copy(inversions = lesson.inversions.toggled(i))) })
    }
}

@Composable
private fun AskOptions(lesson: Lesson, name: String, find: String, onChange: (Lesson) -> Unit) = OptionCard("Questions about it") {
    for ((ask, label) in listOf(Ask.NAME to name, Ask.FIND to find)) {
        ChoiceChip(label, ask in lesson.ask, { onChange(lesson.copy(ask = lesson.ask.toggled(ask))) })
    }
}

@Composable
private fun StringOptions(title: String, lesson: Lesson, strings: IntProgression, onChange: (Lesson) -> Unit) = OptionCard(title) {
    for (string in strings) {
        ChoiceChip("$string", string in lesson.strings, { onChange(lesson.copy(strings = lesson.strings.toggled(string))) })
    }
}

@Composable
private fun ClefOptions(lesson: Lesson, onChange: (Lesson) -> Unit) = OptionCard("Clef") {
    for (clef in Clef.entries) {
        ChoiceChip(clef.label, clef in lesson.clefs, { onChange(lesson.copy(clefs = lesson.clefs.toggled(clef))) })
    }
}

@Composable
private fun WritingOptions(lesson: Lesson, onChange: (Lesson) -> Unit) {
    OptionCard("Written as") {
        for (writing in Writing.entries) {
            ChoiceChip(writing.label, writing in lesson.writing, { onChange(lesson.copy(writing = lesson.writing.toggled(writing))) })
        }
    }
    StartOptions(lesson, onChange)
}

@Composable
private fun StartOptions(lesson: Lesson, onChange: (Lesson) -> Unit) = OptionCard("Starts on") {
    ChoiceChip("White keys", !lesson.blackRoots, { onChange(lesson.copy(blackRoots = false)) }, single = true)
    ChoiceChip("Any key", lesson.blackRoots, { onChange(lesson.copy(blackRoots = true)) }, single = true)
}

@Composable
private fun KeyNameOptions(lesson: Lesson, onChange: (Lesson) -> Unit) = OptionCard("Names on the white keys") {
    ChoiceChip("Hidden", !lesson.keyNames, { onChange(lesson.copy(keyNames = false)) }, single = true)
    ChoiceChip("Shown", lesson.keyNames, { onChange(lesson.copy(keyNames = true)) }, single = true)
}

@Composable
private fun PlayOptions(lesson: Lesson, options: List<Pair<Play, String>>, onChange: (Lesson) -> Unit, title: String = "How it’s played") {
    OptionCard(title) {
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
