package com.peachtrainer.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.border
import androidx.compose.foundation.background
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
import com.peachtrainer.app.music.Item
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Question
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun DrillScreen(
    state: DrillState,
    names: NoteNames,
    isPlaying: Boolean,
    onClose: () -> Unit,
    onReplay: () -> Unit,
    onChoose: (String) -> Unit,
    onYesNo: (Boolean) -> Unit,
    onHear: (String) -> Unit,
    onNext: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(painterResource(R.drawable.ic_close), "Stop", tint = Peach.Ink) }
            val answered = if (state.answer == null) state.number - 1 else state.number
            // The placement test ends early when it gets too hard, so its length isn't known.
            val isPlacement = state.run is Run.Placement
            LinearProgressIndicator(
                progress = { answered.toFloat() / state.total },
                modifier = Modifier.weight(1f).height(12.dp),
                color = LocalAccent.current.main,
                trackColor = Peach.Line,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Spacer(Modifier.width(12.dp))
            Text(if (isPlacement) state.question.skill.label else "${state.number}/${state.total}", style = MaterialTheme.typography.labelLarge, color = Peach.Quiet)
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val title = when (val question = state.question) {
                is Question.Choice -> question.skill.question
                is Question.YesNo -> "Is this ${question.skill.item(question.asked).phrase(names)}?"
            }
            Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            SoundWave(isPlaying, Modifier.fillMaxWidth().height(90.dp).clickable(onClickLabel = "Play again", onClick = onReplay))
            Text(
                when {
                    state.canHearOptions -> "Tap any answer to hear it"
                    state.canAnswer -> "Tap the wave to hear it again"
                    else -> "Listen…"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Peach.Quiet,
            )
        }

        Box(Modifier.fillMaxWidth().heightIn(min = 112.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            state.answer?.let { Feedback(it, names, state.waitsForNext, onNext) }
        }
        Spacer(Modifier.height(12.dp))

        val question = state.question
        if (question is Question.Choice || state.canHearOptions) {
            Options(question, state, names, onChoose = if (state.answer == null) onChoose else onHear)
        } else {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val enabled = state.canAnswer && state.answer == null
                ChunkyButton("No", { onYesNo(false) }, Modifier.weight(1f), quiet = true, enabled = enabled)
                ChunkyButton("Yes", { onYesNo(true) }, Modifier.weight(1f), enabled = enabled)
            }
        }
    }
}

/** A yes or no question shows the possible sounds only once it stops to wait for the user. */
private val DrillState.canHearOptions get() = answer != null && waitsForNext

/** The piano for notes, and buttons for every other trainer. Before the answer they choose, and after it they play. */
@Composable
private fun Options(question: Question, state: DrillState, names: NoteNames, onChoose: (String) -> Unit) {
    val items = question.skill.items.filter {
        it.id in question.lesson.items || state.answer != null && (it.id == question.sounding || it.id == state.answer.item)
    }
    if (question.skill == Skill.NOTES) {
        PianoKeyboard(
            enabled = items.map { it.id.toInt() },
            names = names,
            onKey = { onChoose(it.toString()) },
            modifier = Modifier.padding(horizontal = 12.dp),
            marks = marks(state.answer).mapKeys { it.key.toInt() },
            ringing = state.heard?.toInt(),
        )
    } else {
        AnswerButtons(items, names, marks(state.answer), state.heard, state.canAnswer, onChoose)
    }
}

private fun marks(answer: Answer?): Map<String, KeyMark> = buildMap {
    if (answer == null) return@buildMap
    answer.given?.let { put(it, KeyMark.WRONG) }
    put(answer.question.sounding, KeyMark.CORRECT)
}

@Composable
private fun Feedback(answer: Answer, names: NoteNames, waitsForNext: Boolean, onNext: () -> Unit) {
    val skill = answer.question.skill
    val played = skill.item(answer.question.sounding).phrase(names)
    val question = answer.question
    val text = when {
        !answer.correct -> "That was $played"
        question is Question.YesNo && !question.answerIsYes -> "Right, that was $played"
        else -> "Right, it’s $played"
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text,
            style = MaterialTheme.typography.headlineSmall,
            color = if (answer.correct) Peach.Good else Peach.Bad,
            textAlign = TextAlign.Center,
        )
        if (waitsForNext) ChunkyButton("Next", onNext, Modifier.fillMaxWidth())
    }
}

/** The choices of every trainer but notes, two in a row. */
@Composable
private fun AnswerButtons(
    items: List<Item>,
    names: NoteNames,
    marks: Map<String, KeyMark>,
    ringing: String?,
    enabled: Boolean,
    onChoose: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (pair in items.chunked(2)) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (item in pair) {
                    AnswerButton(item.name(names), marks[item.id], item.id == ringing, enabled, { onChoose(item.id) }, Modifier.weight(1f).fillMaxHeight())
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AnswerButton(text: String, mark: KeyMark?, ringing: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val color = when (mark) {
        KeyMark.CORRECT -> Peach.Good
        KeyMark.WRONG -> Peach.Bad
        null -> Peach.Card
    }
    Box(
        modifier
            .clip(shape)
            .background(color)
            .border(1.5.dp, if (mark == null) LocalAccent.current.soft else color, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ink = when {
            mark != null -> Color.White
            enabled -> Peach.Ink
            else -> Peach.Quiet
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ringing) SoundIcon(ink)
            Text(text, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, color = ink, textAlign = TextAlign.Center)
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
    val accent = LocalAccent.current
    Canvas(modifier) {
        val bars = 25
        val gap = size.width / bars
        for (i in 0 until bars) {
            val middle = 1f - abs(i - bars / 2) / (bars / 2f)
            val swing = if (moving) 0.35f + 0.65f * abs(sin(phase + i * 0.7f)) else 0.18f
            val height = size.height * (0.1f + 0.85f * middle * swing)
            val x = gap * (i + 0.5f)
            drawLine(
                if (moving) accent.main else accent.light,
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
    names: NoteNames,
    onReplay: (Answer) -> Unit,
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
            val isCheck = result.run is Run.Check
            if (result.run is Run.OfLesson) Stars(result.stars, 64)
            val title = when {
                isCheck && result.passed -> "You’re ready to skip ahead"
                isCheck -> "Not quite yet"
                result.run is Run.Session -> "Session done"
                result.run is Run.Custom -> "Drill done"
                result.stars == 3 -> "Perfect!"
                result.passed -> "Lesson done"
                else -> "Almost there"
            }
            Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text("${result.correct} of ${result.total} right", style = MaterialTheme.typography.titleLarge, color = Peach.Quiet)
            if (!result.passed) {
                Text(
                    "The sounds you missed will come up more often next time.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            if (result.mixUps.isNotEmpty()) {
                PeachCard(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                    Text("Sounds you mixed up", style = MaterialTheme.typography.titleLarge)
                    Text("Tap a pair to hear the difference", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
                    for (answer in result.mixUps) {
                        val skill = answer.question.skill
                        val chosen = skill.item(checkNotNull(answer.given)).name(names)
                        val played = skill.item(answer.question.sounding).name(names)
                        Spacer(Modifier.height(10.dp))
                        ChunkyButton(
                            "$chosen, then $played",
                            { onReplay(answer) },
                            Modifier.fillMaxWidth(),
                            icon = R.drawable.ic_sound,
                            quiet = true,
                        )
                    }
                }
            }
        }
        if (result.next != null) {
            ChunkyButton("Next: ${result.next.displayTitle(names)}", onNext, Modifier.fillMaxWidth())
        }
        if (!result.passed || result.stars in 1..2 || result.run is Run.Custom) {
            ChunkyButton(if (result.run is Run.Custom) "Drill again" else "Try again", onRetry, Modifier.fillMaxWidth(), quiet = result.stars > 0)
        }
        ChunkyButton(if (result.run is Run.Custom) "Back to custom drills" else "Back to the path", onPath, Modifier.fillMaxWidth(), quiet = true)
    }
}
