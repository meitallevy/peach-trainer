package com.peachtrainer.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.R
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.Tune
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.pitchClass

@Composable
fun LessonScreen(
    lesson: Lesson,
    naming: NoteNaming,
    playing: Playing?,
    onBack: () -> Unit,
    onPlayNote: (Int) -> Unit,
    onPlayTune: (Tune) -> Unit,
    onStart: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        IconButton(onBack, Modifier.padding(start = 8.dp, top = 8.dp)) {
            Icon(painterResource(R.drawable.ic_back), "Back", tint = Peach.Ink)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text(lesson.title, style = MaterialTheme.typography.headlineMedium)
                if (lesson.mood.isNotEmpty()) {
                    Text(lesson.mood, style = MaterialTheme.typography.titleMedium, color = Peach.OrangeDeep)
                }
            }
            if (lesson.newNotes.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (note in lesson.newNotes) {
                        ChunkyButton("Hear ${naming.name(note)}", { onPlayNote(note) }, Modifier.weight(1f), icon = R.drawable.ic_sound, quiet = true)
                    }
                }
            }
            Text(lesson.explanation, style = MaterialTheme.typography.bodyLarge)
            for (tune in lesson.tunes) {
                TuneCard(tune, naming, playing?.takeIf { it.tune == tune }?.tuneIndex, { onPlayTune(tune) })
            }
            Spacer(Modifier.height(8.dp))
        }
        ChunkyButton("Start ${lesson.questions} questions", onStart, Modifier.fillMaxWidth().padding(20.dp))
    }
}

/** A tune drawn as bubbles that rise and fall with the melody. */
@Composable
private fun TuneCard(tune: Tune, naming: NoteNaming, active: Int?, onPlay: () -> Unit) {
    PeachCard {
        Text(tune.name, style = MaterialTheme.typography.titleLarge)
        Text(
            "Listen for ${naming.name(tune.note)}, shown in orange",
            style = MaterialTheme.typography.bodyMedium,
            color = Peach.Quiet,
        )
        Spacer(Modifier.height(14.dp))
        val notes = tune.notes()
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
                val isTarget = pitchClass(midi) == tune.note
                val color = when {
                    i == active -> Peach.Ink
                    isTarget -> Peach.Orange
                    else -> Peach.Soft
                }
                Box(
                    Modifier.offset(x(i), y(i)).size(bubble).background(color, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        naming.name(midi),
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
