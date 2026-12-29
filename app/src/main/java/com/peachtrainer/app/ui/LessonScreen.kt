package com.peachtrainer.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.R
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.Tune
import com.peachtrainer.app.music.BuiltChordItem
import com.peachtrainer.app.music.BuiltItem
import com.peachtrainer.app.music.Item
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.keysAround
import com.peachtrainer.app.music.openString
import com.peachtrainer.app.music.pitchClass

@Composable
fun LessonScreen(
    lesson: Lesson,
    names: NoteNames,
    playing: Playing?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onPlayItem: (Item) -> Unit,
    onPlayTune: (Tune) -> Unit,
    onStart: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 8.dp), Arrangement.SpaceBetween) {
            IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), "Back", tint = Peach.Ink) }
            IconButton(onEdit) { Icon(painterResource(R.drawable.ic_edit), "Change this lesson", tint = Peach.Quiet) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text(lesson.displayTitle(names), style = MaterialTheme.typography.headlineMedium)
                if (lesson.mood.isNotEmpty()) {
                    Text(lesson.mood, style = MaterialTheme.typography.titleMedium, color = LocalAccent.current.deep)
                }
            }
            val items = lesson.skill.items.filter { it.id in lesson.newItems }
            if (lesson.skill.isSeen) SeenItems(lesson, items, names, onPlayItem)
            for (pair in if (lesson.skill.isSeen) emptyList() else items.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (item in pair) {
                        ChunkyButton(item.name(names), { onPlayItem(item) }, Modifier.weight(1f), icon = R.drawable.ic_sound, quiet = true)
                    }
                }
            }
            Text(lesson.explanation, style = MaterialTheme.typography.bodyLarge)
            for (tune in lesson.tunes) {
                TuneCard(tune, lesson.skill, names, playing?.takeIf { it.tune == tune }?.tuneIndex, { onPlayTune(tune) })
            }
            Spacer(Modifier.height(8.dp))
        }
        ChunkyButton("Start ${lesson.questions} questions", onStart, Modifier.fillMaxWidth().padding(20.dp))
    }
}

/** What the lesson introduces, drawn with its name. A tap plays it. */
@Composable
private fun SeenItems(lesson: Lesson, newItems: List<Item>, names: NoteNames, onPlay: (Item) -> Unit) {
    val frets = lesson.lowestFret..lesson.highestFret
    if (lesson.skill == Skill.FRETBOARD) {
        // The map to learn: every place of the notes in this part of the neck.
        val shown = newItems.ifEmpty { lesson.skill.items.filter { it.id in lesson.asked } }
        val dots = lesson.strings.flatMap { string ->
            frets.mapNotNull { fret ->
                val item = shown.find { it.id.toInt() == pitchClass(openString(string) + fret) }
                item?.let { Dot(string, fret, LocalAccent.current.main, it.name(names)) }
            }
        }
        Fretboard(frets, dots, Modifier.fillMaxWidth())
        return
    }
    // A lesson without new items shows a few examples, because the shape may still be new.
    val shown = newItems.ifEmpty { if (lesson.checkpoint) emptyList() else lesson.skill.items.filter { it.id in lesson.items }.take(4) }
    if (lesson.skill.isBuilt) {
        for (item in shown.take(MOST_KEYBOARDS)) BuiltExample(lesson, item as BuiltItem, names) { onPlay(item) }
        return
    }
    CardGrid(shown, columnsFor(shown.map { it.picture(lesson.prompt(null, it.id)) })) { item, modifier ->
        val picture = item.picture(lesson.prompt(null, item.id)) ?: return@CardGrid
        PictureCard(picture, names, { onPlay(item) }, modifier, caption = item.name(names), label = "Play")
    }
}

private const val MOST_KEYBOARDS = 4

/** An interval or a chord on the piano. A tap plays it. */
@Composable
private fun BuiltExample(lesson: Lesson, item: BuiltItem, names: NoteNames, onPlay: () -> Unit) {
    val prompt = lesson.prompt(null, item.id)
    PeachCard(Modifier.clickable(onClickLabel = "Play", role = Role.Button, onClick = onPlay)) {
        val symbol = (item as? BuiltChordItem)?.let { "${it.symbol(prompt.start, names)}: " }.orEmpty()
        Text(symbol + item.name(names), style = MaterialTheme.typography.titleLarge)
        val notes = item.notes(prompt)
        Text(notes.joinToString(" ") { names.spell(it) }, style = MaterialTheme.typography.titleMedium, color = Peach.Quiet)
        Spacer(Modifier.height(10.dp))
        val keys = keysAround(prompt.start, prompt.play)
        val labels = notes.associate { (if (it.midi > keys.last) it.midi - 12 else it.midi) to KeyLabel(LocalAccent.current.main, names.spell(it)) }
        KeyRange(keys, names, labels = labels, height = 110.dp)
    }
}

/** A tune drawn as bubbles that rise and fall with the melody. */
@Composable
private fun TuneCard(tune: Tune, skill: Skill, names: NoteNames, active: Int?, onPlay: () -> Unit) {
    PeachCard {
        Text(tune.name, style = MaterialTheme.typography.titleLarge)
        Text(
            "Listen for ${skill.item(tune.item).phrase(names)} in the coloured notes",
            style = MaterialTheme.typography.bodyMedium,
            color = Peach.Quiet,
        )
        Spacer(Modifier.height(14.dp))
        val notes = tune.notes()
        val marked = tune.markedNotes(skill)
        val accent = LocalAccent.current
        val low = notes.min()
        val span = (notes.max() - low).coerceAtLeast(1)
        BoxWithConstraints(Modifier.fillMaxWidth().height(132.dp)) {
            val slot = maxWidth / notes.size
            val bubble = minOf(slot * 0.96f, 40.dp)
            val x = { i: Int -> slot * i + (slot - bubble) / 2 }
            val y = { i: Int -> (maxHeight - bubble) * (1f - (notes[i] - low).toFloat() / span) }
            Canvas(Modifier.fillMaxSize()) {
                for (i in 0 until notes.lastIndex) {
                    val r = bubble / 2
                    drawLine(
                        Peach.Line,
                        Offset((x(i) + r).toPx(), (y(i) + r).toPx()),
                        Offset((x(i + 1) + r).toPx(), (y(i + 1) + r).toPx()),
                        strokeWidth = 5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            notes.forEachIndexed { i, midi ->
                val isTarget = i in marked
                val color = when {
                    i == active -> Peach.Ink
                    isTarget -> accent.main
                    else -> accent.soft
                }
                Box(
                    Modifier.offset(x(i), y(i)).size(bubble).background(color, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        names[midi],
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isTarget || i == active) Color.White else Peach.Ink,
                        softWrap = false,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        ChunkyButton("Play", onPlay, Modifier.fillMaxWidth(), icon = R.drawable.ic_play, quiet = true)
    }
}
