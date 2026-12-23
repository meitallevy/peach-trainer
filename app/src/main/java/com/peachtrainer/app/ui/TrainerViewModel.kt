package com.peachtrainer.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.peachtrainer.app.data.PathStep
import com.peachtrainer.app.data.Repository
import com.peachtrainer.app.data.Settings
import com.peachtrainer.app.data.Stats
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.Tune
import com.peachtrainer.app.music.Octave
import com.peachtrainer.app.sound.NoteEvent
import com.peachtrainer.app.sound.SoundPlayer
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Drill
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.update.Release
import com.peachtrainer.app.update.UpdateState
import com.peachtrainer.app.update.Updater
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Path : Screen
    data object Statistics : Screen
    data object SettingsScreen : Screen
    data class LessonIntro(val lesson: Lesson) : Screen
    data class DrillRun(val state: DrillState) : Screen
    data class Results(val result: DrillResult) : Screen
}

data class DrillState(
    val lesson: Lesson,
    val isSkipCheck: Boolean,
    val question: Question,
    val number: Int,
    val total: Int,
    /** False until the note itself starts, so the reference can't be answered by mistake. */
    val canAnswer: Boolean = false,
    val answer: Answer? = null,
)

data class DrillResult(
    val lesson: Lesson,
    val isSkipCheck: Boolean,
    val percent: Int,
    val correct: Int,
    val total: Int,
    val stars: Int,
    val passed: Boolean,
    /** The notes that were mixed up, as (played, chosen) MIDI pairs, most frequent first. */
    val mixUps: List<Pair<Int, Int>>,
    val next: Lesson?,
)

/** What is sounding now, for highlighting. */
data class Playing(val tune: Tune? = null, val tuneIndex: Int = -1)

class TrainerViewModel(
    private val repository: Repository,
    private val player: SoundPlayer,
    private val updater: Updater,
    installLessons: suspend () -> Unit,
) : ViewModel() {
    private val _screen = MutableStateFlow<Screen>(Screen.Path)
    val screen: StateFlow<Screen> = _screen
    private val _playing = MutableStateFlow<Playing?>(null)
    val playing: StateFlow<Playing?> = _playing

    val path: StateFlow<List<PathStep>> = repository.path.shared(emptyList())
    val settings: StateFlow<Settings> = repository.settings.shared(Settings())
    val stats: StateFlow<Stats?> = repository.stats.shared(null)
    val update: StateFlow<UpdateState> get() = updater.state

    private var sound: Job? = null
    private var autoAdvance: Job? = null
    private var drill: Drill? = null
    private var sessionId = 0L
    private var startedAt = 0L
    private var askedAt = 0L

    init {
        viewModelScope.launch { installLessons() }
    }

    fun show(screen: Screen) {
        stopSound()
        _screen.value = screen
    }

    /** The big play button: the first lesson that isn't done, or the last one again. */
    fun continuePath() {
        val steps = path.value
        val next = steps.firstOrNull { it.unlocked && !it.isDone } ?: steps.lastOrNull() ?: return
        show(Screen.LessonIntro(next.lesson))
    }

    fun back() {
        autoAdvance?.cancel()
        drill = null
        show(Screen.Path)
    }

    fun startDrill(lesson: Lesson, skipCheck: Boolean = false) {
        stopSound()
        viewModelScope.launch {
            val scores = repository.noteScores().first()
            val masteryOf = { note: Int -> scores[note] ?: 0.0 }
            val run = if (skipCheck) {
                Drill(lesson, masteryOf, length = Drill.SKIP_CHECK_QUESTIONS, yesNoQuestions = 0)
            } else {
                Drill(lesson, masteryOf)
            }
            drill = run
            sessionId = repository.startSession(lesson)
            startedAt = now()
            ask(run, DrillState(lesson, skipCheck, run.current, 1, run.length))
        }
    }

    /** The quick check for a locked lesson tests everything taught before it. */
    fun startSkipCheck(target: Lesson) {
        val index = path.value.indexOfFirst { it.lesson.id == target.id }
        val before = path.value.getOrNull(index - 1)?.lesson ?: return
        skipTarget = target
        // One note alone can't be tested with multiple choice, so the check then borrows the next lesson's notes.
        startDrill(if (before.notes.size > 1) before else target, skipCheck = true)
    }

    private var skipTarget: Lesson? = null

    fun answerNote(note: Int) = answer { it.answerNote(note) }

    fun answerYesNo(yes: Boolean) = answer { it.answerYesNo(yes) }

    private fun answer(give: (Drill) -> Answer) {
        val run = drill ?: return
        val state = (_screen.value as? Screen.DrillRun)?.state ?: return
        if (!state.canAnswer || state.answer != null) return
        val answer = give(run)
        val time = now()
        _screen.value = Screen.DrillRun(state.copy(answer = answer))
        viewModelScope.launch {
            repository.saveAnswer(sessionId, state.lesson.skill, answer, time - askedAt, time - startedAt)
        }
        if (answer.correct) {
            autoAdvance = viewModelScope.launch {
                delay(CORRECT_PAUSE_MS)
                nextQuestion()
            }
        } else {
            replayAnswer()
        }
    }

    /** After a mistake: the chosen note and then the one that really played. */
    fun replayAnswer() {
        val answer = (_screen.value as? Screen.DrillRun)?.state?.answer ?: return
        val correct = answer.question.midi
        val chosen = chosenMidi(answer)
        playPair(chosen, correct)
    }

    fun replayQuestion() {
        val state = (_screen.value as? Screen.DrillRun)?.state ?: return
        if (state.canAnswer) play { player.play(listOf(NoteEvent(state.question.midi, 0, NOTE_MS))) }
    }

    fun nextQuestion() {
        autoAdvance?.cancel()
        val run = drill ?: return
        val state = (_screen.value as? Screen.DrillRun)?.state ?: return
        if (state.answer == null) return
        if (run.isFinished) {
            finish(run, state)
        } else {
            run.advance()
            ask(run, state.copy(question = run.current, number = state.number + 1, canAnswer = false, answer = null))
        }
    }

    private fun ask(run: Drill, state: DrillState) {
        _screen.value = Screen.DrillRun(state)
        play {
            val options = settings.value
            val leadIn = buildList {
                var at = 0
                if (options.resetChord && run.answers.isNotEmpty()) {
                    val root = (RESET_LOWEST..RESET_HIGHEST).random()
                    // Whole tones belong to no key, so they wipe out the feeling of the last note.
                    for (step in 0..8 step 2) add(NoteEvent(root + step, at, RESET_MS, 0.35f))
                    at += RESET_MS + GAP_MS
                }
                if (options.referenceNote && state.lesson.reference) add(NoteEvent(Octave.MIDDLE.midi(0), at, REFERENCE_MS, 0.7f))
            }
            if (leadIn.isNotEmpty()) {
                player.play(leadIn)
                delay(GAP_MS.toLong())
            }
            askedAt = now()
            _screen.update { current ->
                if (current is Screen.DrillRun) Screen.DrillRun(current.state.copy(canAnswer = true)) else current
            }
            player.play(listOf(NoteEvent(state.question.midi, 0, NOTE_MS)))
        }
    }

    private fun finish(run: Drill, state: DrillState) {
        stopSound()
        drill = null
        viewModelScope.launch {
            val passed = run.percent >= state.lesson.passPercent
            val target = skipTarget
            val stars = if (state.isSkipCheck) 0 else repository.finishLesson(state.lesson, run.percent)
            if (state.isSkipCheck && passed && target != null) repository.skipTo(target)
            val steps = path.value
            val next = if (state.isSkipCheck) {
                target
            } else {
                steps.getOrNull(steps.indexOfFirst { it.lesson.id == state.lesson.id } + 1)?.lesson
            }
            _screen.value = Screen.Results(
                DrillResult(
                    lesson = state.lesson,
                    isSkipCheck = state.isSkipCheck,
                    percent = run.percent,
                    correct = run.correctCount,
                    total = run.length,
                    stars = stars,
                    passed = passed,
                    mixUps = mixUps(run.answers),
                    next = next.takeIf { passed },
                ),
            )
        }
    }

    fun playNote(note: Int) = play { player.play(listOf(NoteEvent(Octave.MIDDLE.midi(note), 0, NOTE_MS))) }

    fun playPair(first: Int, second: Int) = play {
        val events = if (first == second) {
            listOf(NoteEvent(second, 0, NOTE_MS))
        } else {
            listOf(NoteEvent(first, 0, PAIR_MS), NoteEvent(second, PAIR_MS + GAP_MS, NOTE_MS))
        }
        player.play(events)
    }

    fun playTune(tune: Tune) {
        val events = tune.events()
        play(Playing(tune, 0)) {
            val highlight = launch {
                events.forEachIndexed { i, event ->
                    _playing.value = Playing(tune, i)
                    delay(event.lengthMs.toLong())
                }
            }
            player.play(events)
            highlight.cancel()
        }
    }

    private fun play(what: Playing = Playing(), block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
        sound?.cancel()
        sound = viewModelScope.launch {
            val me = coroutineContext[Job]
            _playing.value = what
            try {
                block()
            } finally {
                // A newer sound may already have taken over.
                if (sound === me || sound == null) _playing.value = null
            }
        }
    }

    fun stopSound() {
        sound?.cancel()
        sound = null
        _playing.value = null
    }

    fun saveSettings(settings: Settings) {
        viewModelScope.launch { repository.saveSettings(settings) }
    }

    fun checkForUpdateDaily() {
        viewModelScope.launch {
            if (now() - repository.lastUpdateCheck() < TimeUnit.DAYS.toMillis(1)) return@launch
            checkForUpdate(quiet = true)
        }
    }

    fun checkForUpdateNow() {
        viewModelScope.launch { checkForUpdate(quiet = false) }
    }

    /** While an update is waiting, every start checks again, so the reminder doesn't disappear for a day. */
    private suspend fun checkForUpdate(quiet: Boolean) {
        if (updater.check(quiet) && update.value !is UpdateState.Available) repository.saveUpdateCheck()
    }

    fun install(release: Release) {
        viewModelScope.launch { updater.downloadAndInstall(release) }
    }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.shared(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    private fun now() = System.currentTimeMillis()

    companion object {
        private const val NOTE_MS = 1500
        private const val PAIR_MS = 900
        private const val REFERENCE_MS = 700
        private const val RESET_MS = 500
        private const val GAP_MS = 250
        private const val CORRECT_PAUSE_MS = 800L
        private const val RESET_LOWEST = 55
        private const val RESET_HIGHEST = 66
    }
}

/** The key the user believed they heard, in the octave that played. */
fun chosenMidi(answer: Answer): Int {
    val played = answer.question.midi
    val given = answer.givenNote ?: return played
    return played - Math.floorMod(played, 12) + given
}

private fun mixUps(answers: List<Answer>): List<Pair<Int, Int>> = answers
    .filter { it.givenNote != null }
    .groupBy { it.question.midi % 12 to it.givenNote }
    .values
    .sortedByDescending { it.size }
    .take(3)
    .map { it.first().question.midi to chosenMidi(it.first()) }
