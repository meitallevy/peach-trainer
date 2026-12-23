package com.peachtrainer.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.R
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.pitchClass
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Question
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun DrillScreen(
    state: DrillState,
    naming: NoteNaming,
    isPlaying: Boolean,
    onClose: () -> Unit,
    onReplay: () -> Unit,
    onNote: (Int) -> Unit,
    onYesNo: (Boolean) -> Unit,
    onReplayAnswer: () -> Unit,
    onNext: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(painterResource(R.drawable.ic_close), "Stop", tint = Peach.Ink) }
            val answered = if (state.answer == null) state.number - 1 else state.number
            LinearProgressIndicator(
                progress = { answered.toFloat() / state.total },
                modifier = Modifier.weight(1f).height(12.dp),
                color = Peach.Orange,
                trackColor = Peach.Line,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Spacer(Modifier.width(12.dp))
            Text("${state.number}/${state.total}", style = MaterialTheme.typography.labelLarge, color = Peach.Quiet)
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val title = when (val question = state.question) {
                is Question.Choice -> "Which note is this?"
                is Question.YesNo -> "Is this ${naming.name(question.asked)}?"
            }
            Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            SoundWave(isPlaying, Modifier.fillMaxWidth().height(110.dp).clickable(onClickLabel = "Play again", onClick = onReplay))
            Text(
                if (state.canAnswer) "Tap the wave to hear it again" else "Listen…",
                style = MaterialTheme.typography.bodyMedium,
                color = Peach.Quiet,
            )
        }

        Box(Modifier.fillMaxWidth().heightIn(min = 118.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            state.answer?.let { Feedback(it, naming, onReplayAnswer, onNext) }
        }
        Spacer(Modifier.height(12.dp))

        when (val question = state.question) {
            is Question.Choice -> PianoKeyboard(
                enabled = question.options,
                naming = naming,
                onKey = onNote,
                modifier = Modifier.padding(horizontal = 12.dp),
                marks = marks(state.answer),
            )
            is Question.YesNo -> Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val enabled = state.canAnswer && state.answer == null
                ChunkyButton("No", { onYesNo(false) }, Modifier.weight(1f), quiet = true, enabled = enabled)
                ChunkyButton("Yes", { onYesNo(true) }, Modifier.weight(1f), enabled = enabled)
            }
        }
    }
}

private fun marks(answer: Answer?): Map<Int, KeyMark> = buildMap {
    if (answer == null) return@buildMap
    answer.givenNote?.let { put(it, KeyMark.WRONG) }
    put(pitchClass(answer.question.midi), KeyMark.CORRECT)
}

@Composable
private fun Feedback(answer: Answer, naming: NoteNaming, onReplay: () -> Unit, onNext: () -> Unit) {
    val played = naming.name(answer.question.midi)
    if (answer.correct) {
        val text = when (val question = answer.question) {
            is Question.YesNo -> if (question.answerIsYes) "Right, it’s $played" else "Right, that was $played"
            is Question.Choice -> "Right, it’s $played"
        }
        Text(text, style = MaterialTheme.typography.headlineSmall, color = Peach.Good)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("That was $played", style = MaterialTheme.typography.headlineSmall, color = Peach.Bad)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val label = answer.givenNote?.let { "${naming.name(it)}, then $played" } ?: "Hear $played"
            ChunkyButton(label, onReplay, Modifier.weight(1f), icon = R.drawable.ic_sound, quiet = true)
            ChunkyButton("Next", onNext, Modifier.weight(0.7f))
        }
    }
}

@Composable
private fun SoundWave(moving: Boolean, modifier: Modifier = Modifier) {
    val phase = if (moving) {
        val transition = rememberInfiniteTransition(label = "wave")
        val value by transition.animateFloat(
            0f,
            (2 * PI).toFloat(),
            infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "phase",
        )
        value
    } else {
        0f
    }
    Canvas(modifier) {
        val bars = 25
        val gap = size.width / bars
        for (i in 0 until bars) {
            val middle = 1f - abs(i - bars / 2) / (bars / 2f)
            val swing = if (moving) 0.35f + 0.65f * abs(sin(phase + i * 0.7f)) else 0.18f
            val height = size.height * (0.1f + 0.85f * middle * swing)
            val x = gap * (i + 0.5f)
            drawLine(
                if (moving) Peach.Orange else Peach.Fruit,
                Offset(x, (size.height - height) / 2),
                Offset(x, (size.height + height) / 2),
                strokeWidth = gap * 0.5f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun ResultsScreen(
    result: DrillResult,
    naming: NoteNaming,
    onReplayPair: (Int, Int) -> Unit,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onPath: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        ) {
            if (!result.isSkipCheck) Stars(result.stars, 64)
            val title = when {
                result.isSkipCheck && result.passed -> "You’re ready to skip ahead"
                result.isSkipCheck -> "Not quite yet"
                result.stars == 3 -> "Perfect!"
                result.passed -> "Lesson done"
                else -> "Almost there"
            }
            Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text("${result.correct} of ${result.total} right", style = MaterialTheme.typography.titleLarge, color = Peach.Quiet)
            if (!result.passed) {
                Text(
                    "You need ${result.lesson.passPercent}% to pass. The notes you missed will come up more often next time.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            if (result.mixUps.isNotEmpty()) {
                PeachCard(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                    Text("Notes you mixed up", style = MaterialTheme.typography.titleLarge)
                    Text("Tap a pair to hear the difference", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
                    for ((played, chosen) in result.mixUps) {
                        Spacer(Modifier.height(10.dp))
                        ChunkyButton(
                            "${naming.name(chosen)} and ${naming.name(played)}",
                            { onReplayPair(chosen, played) },
                            Modifier.fillMaxWidth(),
                            icon = R.drawable.ic_sound,
                            quiet = true,
                        )
                    }
                }
            }
        }
        if (result.next != null) {
            ChunkyButton("Next: ${result.next.title}", onNext, Modifier.fillMaxWidth())
        }
        if (!result.passed || result.stars in 1..2) {
            ChunkyButton("Try again", onRetry, Modifier.fillMaxWidth(), quiet = result.passed)
        }
        ChunkyButton("Back to the path", onPath, Modifier.fillMaxWidth(), quiet = true)
    }
}
