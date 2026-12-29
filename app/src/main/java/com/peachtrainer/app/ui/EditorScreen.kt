package com.peachtrainer.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.R
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.Tune
import com.peachtrainer.app.music.NoteNames

/** Changes one lesson. Nothing is saved until the user says so, except its place on the path. */
@Composable
fun EditorScreen(
    original: Lesson,
    names: NoteNames,
    isEdited: Boolean,
    position: Int,
    pathLength: Int,
    onBack: () -> Unit,
    onMove: (Int) -> Unit,
    onRestore: () -> Unit,
    onSave: (Lesson) -> Unit,
) {
    var lesson by remember(original) { mutableStateOf(original) }
    // Melodies are edited as text, which may be half finished.
    var melodies by remember(original) { mutableStateOf(original.tunes.map(Tune::melodyText)) }
    val tunes = lesson.tunes.zip(melodies) { tune, text -> Tune.parseMelody(text)?.let { tune.withMelody(it) } }

    Column(Modifier.fillMaxSize().imePadding()) {
        IconButton(onBack, Modifier.padding(start = 8.dp, top = 8.dp)) {
            Icon(painterResource(R.drawable.ic_back), "Back without saving", tint = Peach.Ink)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Change this lesson", style = MaterialTheme.typography.headlineMedium)
            PeachCard {
                Text("Texts", style = MaterialTheme.typography.titleLarge)
                Field("Title", lesson.title, placeholder = lesson.displayTitle(names)) { lesson = lesson.copy(title = it) }
                Field("Mood", lesson.mood) { lesson = lesson.copy(mood = it) }
                Field("Explanation", lesson.explanation, lines = 4) { lesson = lesson.copy(explanation = it) }
            }
            OptionCard("Asked in this lesson") {
                ItemChips(lesson.skill, lesson.items, names) { items ->
                    lesson = lesson.copy(items = items, newItems = lesson.newItems.filter { it in items })
                }
            }
            OptionCard("New in this lesson") {
                val taught = lesson.skill.items.filter { it.id in lesson.items }
                for (item in taught) {
                    val isNew = item.id in lesson.newItems
                    ChoiceChip(item.name(names), isNew, {
                        val now = if (isNew) lesson.newItems - item.id else lesson.newItems + item.id
                        lesson = lesson.copy(newItems = taught.map { it.id }.filter { it in now })
                    })
                }
            }
            SoundOptions(lesson) { lesson = it }
            PeachCard {
                Text("Drill", style = MaterialTheme.typography.titleLarge)
                Stepper("Questions", lesson.questions, 5..60, 5) {
                    lesson = lesson.copy(questions = it, yesNoQuestions = minOf(lesson.yesNoQuestions, it))
                }
                if (!lesson.skill.isBuilt) Stepper("Yes/no questions first", lesson.yesNoQuestions, 0..lesson.questions, 1) { lesson = lesson.copy(yesNoQuestions = it) }
                Stepper("Pass mark", lesson.passPercent, 50..100, 5, "%") { lesson = lesson.copy(passPercent = it) }
            }
            lesson.tunes.forEachIndexed { i, tune ->
                PeachCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tune", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        TextButton({
                            lesson = lesson.copy(tunes = lesson.tunes.filterIndexed { j, _ -> j != i })
                            melodies = melodies.filterIndexed { j, _ -> j != i }
                        }) { Text("Remove", style = MaterialTheme.typography.labelLarge, color = Peach.Bad) }
                    }
                    Field("Name", tune.name) { name ->
                        lesson = lesson.copy(tunes = lesson.tunes.mapIndexed { j, t -> if (j == i) t.copy(name = name) else t })
                    }
                    Field("Melody", melodies[i], lines = 2, isError = tunes[i] == null) { text ->
                        melodies = melodies.mapIndexed { j, m -> if (j == i) text else m }
                    }
                    Text(
                        "Each note with its octave and its length in beats, such as C4:1 F#4:0.5",
                        Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (tunes[i] == null) Peach.Bad else Peach.Quiet,
                    )
                }
            }
            PeachCard {
                Text("Place on the path", style = MaterialTheme.typography.titleLarge)
                Text("Lesson ${position + 1} of $pathLength", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChunkyButton("Earlier", { onMove(-1) }, Modifier.weight(1f), quiet = true, enabled = position > 0)
                    ChunkyButton("Later", { onMove(1) }, Modifier.weight(1f), quiet = true, enabled = position < pathLength - 1)
                }
            }
            if (isEdited) ChunkyButton("Restore the original lesson", onRestore, Modifier.fillMaxWidth(), quiet = true)
            Spacer(Modifier.height(8.dp))
        }
        val problem = when {
            lesson.items.none(lesson::reaches) -> "Choose what to ask"
            tunes.any { it == null } -> "Check the melody"
            lesson.displayTitle(names).isBlank() -> "Give it a title"
            else -> null
        }
        ChunkyButton(
            problem ?: "Save",
            {
                // One item alone can only be asked with yes or no.
                val yesNo = if (lesson.asked.size == 1) lesson.questions else lesson.yesNoQuestions
                onSave(lesson.copy(tunes = tunes.filterNotNull(), yesNoQuestions = yesNo))
            },
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            enabled = problem == null,
        )
    }
}

/** Marks point at places in the melody, so ones past a shorter melody's end are dropped. */
private fun Tune.withMelody(melody: List<String>) = copy(melody = melody, marked = marked.filter { it < melody.size })

@Composable
private fun Field(
    label: String,
    value: String,
    placeholder: String = "",
    lines: Int = 1,
    isError: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        minLines = lines,
        singleLine = lines == 1,
        isError = isError,
        textStyle = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, step: Int, unit: String = "", onChange: (Int) -> Unit) {
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        StepButton("−", "$label down", value > range.first) { onChange((value - step).coerceIn(range)) }
        Text("$value$unit", Modifier.width(60.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        StepButton("+", "$label up", value < range.last) { onChange((value + step).coerceIn(range)) }
    }
}
