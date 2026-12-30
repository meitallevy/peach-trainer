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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.R
import com.peachtrainer.app.music.BuiltChordItem
import com.peachtrainer.app.music.Item
import com.peachtrainer.app.music.KeyItem
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.Picture
import com.peachtrainer.app.music.Play
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.openString
import com.peachtrainer.app.music.pitchClass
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
    onKey: (Int) -> Unit = {},
    onCheck: () -> Unit = {},
    onSkip: () -> Unit = {},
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

        QuestionArea(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            val title = when (val question = state.question) {
                is Question.Choice -> when ((question.skill.item(question.sounding) as? KeyItem)?.minor) {
                    true -> "Which minor key is this?"
                    false -> "Which major key is this?"
                    null -> question.skill.question
                }
                is Question.Find -> {
                    val wanted = question.skill.item(question.sounding).phrase(names)
                    if (question.pictures.isEmpty()) "Find $wanted on ${stringName(question.prompt.string, names)}" else "Which one is $wanted?"
                }
                is Question.Build -> buildTitle(question, names)
                is Question.YesNo -> "Is this ${question.skill.item(question.asked).phrase(names)}?"
            }
            Text(title, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Box(contentAlignment = Alignment.Center) {
                if (state.question is Question.Build) {
                    BuiltNotes(state, names, onReplay)
                } else if (state.question.skill.isSeen) {
                    ShownPicture(state, names)
                } else {
                    SoundWave(isPlaying, Modifier.fillMaxWidth().height(90.dp).clickable(onClickLabel = "Play again", onClick = onReplay))
                }
            }
            Text(
                when {
                    state.question is Question.Build -> buildHint(state)
                    state.canHearOptions && state.question.let { it is Question.Find && it.pictures.isEmpty() } -> "Tap any fret to hear it"
                    state.canHearOptions -> "Tap any answer to hear it"
                    state.question.skill.isSeen -> ""
                    state.canAnswer -> "Tap the wave to hear it again"
                    else -> "Listen…"
                },
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Peach.Quiet,
            )
        }

        Box(Modifier.fillMaxWidth().heightIn(min = 112.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            val answer = state.answer
            if (answer != null) {
                Feedback(answer, names, state.waitsForNext, onNext)
            } else if ((state.question as? Question.Build)?.isOneKey == false) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ChunkyButton("Skip", onSkip, Modifier.weight(1f), quiet = true)
                    ChunkyButton("Check", onCheck, Modifier.weight(2f), enabled = state.pressed.isNotEmpty())
                }
            } else {
                ChunkyButton("Skip", onSkip, Modifier.width(140.dp), quiet = true, enabled = state.canAnswer)
            }
        }
        Spacer(Modifier.height(12.dp))

        val question = state.question
        if (question is Question.Build) {
            BuildKeys(question, state, names, onKey)
        } else if (question !is Question.YesNo || state.canHearOptions) {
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

/**
 * The title, what the question shows and a hint, in the middle of the free space. The picture shrinks
 * until all of it can be seen. Only where it would get too small to read, the area scrolls.
 */
@Composable
private fun QuestionArea(modifier: Modifier, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val free = constraints.maxHeight
        Layout(content, Modifier.verticalScroll(rememberScrollState())) { (title, picture, hint), constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val above = title.measure(loose)
            val below = hint.measure(loose)
            val room = maxOf(free - above.height - below.height, SMALLEST_PICTURE.roundToPx())
            val shown = picture.measure(loose.copy(maxHeight = room))
            val used = above.height + shown.height + below.height
            layout(constraints.maxWidth, maxOf(free, used)) {
                var y = (maxOf(free, used) - used) / 2
                for (part in listOf(above, shown, below)) {
                    part.placeRelative((constraints.maxWidth - part.width) / 2, y)
                    y += part.height
                }
            }
        }
    }
}

private val SMALLEST_PICTURE = 110.dp

/** A yes or no question shows the possible sounds only once it stops to wait for the user. */
private val DrillState.canHearOptions get() = answer != null && waitsForNext

/** What the question is about, unless finding it is the question. Its name appears with the answer. */
@Composable
private fun ShownPicture(state: DrillState, names: NoteNames) {
    val question = state.question
    val picture = question.pictureOf(question.sounding).takeIf { question !is Question.Find } ?: return
    val frets = question.lesson.lowestFret..question.lesson.highestFret
    when (picture) {
        is Picture.Fret -> {
            val name = if (state.answer == null) "" else question.skill.item(question.sounding).name(names)
            Fretboard(frets, listOf(Dot(picture.string, picture.fret, LocalAccent.current.main, name)), Modifier.fillMaxWidth())
        }
        is Picture.Shape -> PeachCard(Modifier.widthIn(max = 230.dp)) { PictureView(picture, names, frets, Modifier.align(Alignment.CenterHorizontally)) }
        is Picture.Staff -> PeachCard { StaffView(picture, Modifier.align(Alignment.CenterHorizontally), minGaps = 17f) }
        else -> PeachCard { PictureView(picture, names, frets, Modifier.align(Alignment.CenterHorizontally)) }
    }
}

private fun buildTitle(question: Question.Build, names: NoteNames): String {
    val item = question.item
    val start = question.prompt.start
    if (item is BuiltChordItem) return "Build ${item.symbol(start, names)}"
    return "Find the note ${item.phrase(names)} ${if (question.prompt.play == Play.DOWN) "below" else "above"} ${names.spell(start)}"
}

private fun buildHint(state: DrillState): String {
    val isOneKey = (state.question as Question.Build).isOneKey
    return when {
        state.canHearOptions -> "Tap the notes or any key to hear them"
        state.answer != null || isOneKey -> ""
        else -> "Choose every note, in any octave"
    }
}

/** Once it is answered: the notes as they are written. A tap plays them. */
@Composable
private fun BuiltNotes(state: DrillState, names: NoteNames, onHear: () -> Unit) {
    if (state.answer == null) return
    val picture = state.question.pictureOf(state.question.sounding) ?: return
    PeachCard(Modifier.clickable(onClickLabel = "Play", role = Role.Button, onClick = onHear)) {
        PictureView(picture, names, 0..0, Modifier.align(Alignment.CenterHorizontally))
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun BuildKeys(question: Question.Build, state: DrillState, names: NoteNames, onKey: (Int) -> Unit) {
    val accent = LocalAccent.current
    val answer = state.answer
    val labels = buildMap {
        if (question.isOneKey) put(question.prompt.start.midi, KeyLabel(accent.main, names.spell(question.prompt.start)))
        if (answer == null) {
            for (midi in state.pressed) put(midi, KeyLabel(accent.main, ""))
        } else {
            val wanted = question.wanted
            for (midi in answer.pressed) {
                // The right note in another octave is right too.
                val right = wanted.entries.find { !question.isOneKey && pitchClass(it.key) == pitchClass(midi) }?.value
                put(midi, if (right == null) KeyLabel(Peach.Bad, names.concert[midi]) else KeyLabel(Peach.Good, names.spell(right)))
            }
            val found = answer.pressed.map(::pitchClass)
            for ((midi, note) in wanted) {
                if (question.isOneKey || pitchClass(midi) !in found) put(midi, KeyLabel(Peach.Good, names.spell(note)))
            }
        }
    }
    KeyRange(question.keys, names, Modifier.padding(horizontal = 12.dp), labels, question.lesson.keyNames, onKey = onKey)
}

/** Such as "string 5 (A)". */
private fun stringName(string: Int, names: NoteNames) = "string $string (${names.concert[openString(string)]})"

/** Any fret of the question's string can be the answer. Afterwards every fret can be heard. */
@Composable
private fun FretAnswers(question: Question.Find, state: DrillState, names: NoteNames, onChoose: (String) -> Unit) {
    val string = question.prompt.string
    val frets = question.lesson.lowestFret..question.lesson.highestFret
    val dots = marks(state.answer).flatMap { (item, mark) ->
        frets.filter { pitchClass(openString(string) + it) == item.toInt() }
            .map { Dot(string, it, if (mark == KeyMark.CORRECT) Peach.Good else Peach.Bad, question.skill.item(item).name(names)) }
    }
    Fretboard(frets, dots, Modifier.fillMaxWidth().padding(horizontal = 12.dp), string) { fret ->
        onChoose(pitchClass(openString(string) + fret).toString())
    }
}

/** The piano for notes, pictures to choose from, or buttons with names. Before the answer they choose, and after it they play. */
@Composable
private fun Options(question: Question, state: DrillState, names: NoteNames, onChoose: (String) -> Unit) {
    if (question is Question.Find) {
        if (question.pictures.isEmpty()) return FretAnswers(question, state, names, onChoose)
        val marks = marks(state.answer)
        val columns = columnsFor(question.pictures.map(question::pictureOf))
        CardGrid(question.options, columns, Modifier.padding(horizontal = 16.dp)) { item, modifier ->
            PictureCard(
                picture = checkNotNull(question.pictureOf(item.id)),
                names = names,
                onClick = { onChoose(item.id) },
                modifier = modifier,
                caption = if (state.answer == null) null else item.name(names),
                mark = marks[item.id],
                ringing = item.id == state.heard,
            )
        }
        return
    }
    val choices = question.options.map { it.id }
    val items = question.skill.items.filter {
        it.id in choices || state.answer != null && (it.id == question.sounding || it.id == state.answer.item)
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
        val columns = when (question.skill) {
            Skill.FRETBOARD, Skill.READING -> 4
            Skill.SHAPES, Skill.BARRE -> 3
            else -> 2
        }
        AnswerButtons(items, columns, names, marks(state.answer), state.heard, state.canAnswer, onChoose)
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
    if (question is Question.Build) return BuildFeedback(question, answer, names, waitsForNext, onNext)
    val given = answer.given?.takeIf { question is Question.Find }?.let { skill.item(it).phrase(names) }
    val text = when {
        answer.skipped && question is Question.Find -> SKIPPED
        // What it should have been is marked in green.
        given != null -> "That’s $given"
        question is Question.Find -> "Right!"
        !answer.correct -> "That was $played"
        question is Question.YesNo && !question.answerIsYes -> "Right, that was $played"
        else -> "Right, it’s $played"
    }
    FeedbackText(text, answer, waitsForNext, onNext)
}

private const val SKIPPED = "It’s the one in green"

@Composable
private fun BuildFeedback(question: Question.Build, answer: Answer, names: NoteNames, waitsForNext: Boolean, onNext: () -> Unit) {
    val given = answer.given?.let { question.skill.item(it).phrase(names) }
    val isDown = question.prompt.play == Play.DOWN
    val text = when {
        answer.correct -> if (question.isOneKey) "Right!" else "Right, it’s ${question.item.phrase(names)}"
        given != null -> "That’s $given"
        answer.skipped -> if (question.isOneKey) SKIPPED else "It’s ${question.item.phrase(names)}"
        !question.isOneKey -> "Not quite. It’s ${question.item.phrase(names)}"
        answer.pressed.single() == question.prompt.start.midi -> "That’s the same note"
        else -> if (isDown) "That’s above it, not below" else "That’s below it, not above"
    }
    FeedbackText(text, answer, waitsForNext, onNext)
}

@Composable
private fun FeedbackText(text: String, answer: Answer, waitsForNext: Boolean, onNext: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text,
            style = MaterialTheme.typography.headlineSmall,
            color = if (answer.correct) Peach.Good else if (answer.skipped) Peach.Ink else Peach.Bad,
            textAlign = TextAlign.Center,
        )
        if (waitsForNext) ChunkyButton("Next", onNext, Modifier.fillMaxWidth())
    }
}

/** The names to choose from, [columns] in a row. */
@Composable
private fun AnswerButtons(
    items: List<Item>,
    columns: Int,
    names: NoteNames,
    marks: Map<String, KeyMark>,
    ringing: String?,
    enabled: Boolean,
    onChoose: (String) -> Unit,
) {
    CardGrid(items, columns, Modifier.padding(horizontal = 16.dp)) { item, modifier ->
        AnswerButton(item.name(names), marks[item.id], item.id == ringing, enabled, { onChoose(item.id) }, modifier)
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
                    "What you missed will come up more often next time.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            if (result.mixUps.isNotEmpty()) {
                PeachCard(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                    val isSeen = result.mixUps.any { it.question.skill.isSeen }
                    Text(if (isSeen) "What you mixed up" else "Sounds you mixed up", style = MaterialTheme.typography.titleLarge)
                    Text("Tap a pair to hear the difference", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
                    for (answer in result.mixUps) {
                        val skill = answer.question.skill
                        val chosen = skill.item(checkNotNull(answer.given)).name(names)
                        val played = skill.item(answer.question.sounding).name(names)
                        Spacer(Modifier.height(10.dp))
                        val picture = answer.question.pictureOf(answer.question.sounding)
                        if (picture != null) {
                            MixUp(picture, chosen, played, answer, names, onReplay)
                            continue
                        }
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

/** What was shown, with both names. A tap plays the two one after the other. */
@Composable
private fun MixUp(picture: Picture, chosen: String, right: String, answer: Answer, names: NoteNames, onReplay: (Answer) -> Unit) {
    val lesson = answer.question.lesson
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).border(1.5.dp, Peach.Line, shape).clickable(role = Role.Button) { onReplay(answer) }.padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PictureView(picture, names, lesson.lowestFret..lesson.highestFret, if (picture is Picture.Shape) Modifier.widthIn(max = 150.dp) else Modifier.widthIn(max = 280.dp))
        Text("This is $right, not $chosen", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}
