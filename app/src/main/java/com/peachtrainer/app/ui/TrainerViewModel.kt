package com.peachtrainer.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.peachtrainer.app.data.PathStep
import com.peachtrainer.app.data.Repository
import com.peachtrainer.app.data.Settings
import com.peachtrainer.app.data.Stats
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.Tune
import com.peachtrainer.app.lessons.introduce
import com.peachtrainer.app.music.Item
import com.peachtrainer.app.music.Octave
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.sound.NoteEvent
import com.peachtrainer.app.sound.SoundPlayer
import com.peachtrainer.app.sound.Timbre
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Drill
import com.peachtrainer.app.training.LessonSource
import com.peachtrainer.app.training.PlacementSource
import com.peachtrainer.app.training.PlannedSource
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.training.planSession
import com.peachtrainer.app.update.Release
import com.peachtrainer.app.update.UpdateState
import com.peachtrainer.app.update.Updater
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Welcome : Screen
    data object Path : Screen
    data object Custom : Screen
    data object Statistics : Screen
    data object SettingsScreen : Screen
    data class LessonIntro(val lesson: Lesson) : Screen
    data class LessonEditor(val lesson: Lesson) : Screen
    data class DrillRun(val state: DrillState) : Screen
    data class Results(val result: DrillResult) : Screen
    /** Where the placement test put each trainer. */
    data class Placed(val starts: List<Pair<Skill, Lesson?>>) : Screen
}

/** Why the questions are being asked. */
sealed interface Run {
    data class OfLesson(val lesson: Lesson) : Run
    /** A quick check that opens [target]. */
    data class Check(val tested: Lesson, val target: Lesson) : Run
    data object Session : Run
    data class Custom(val lesson: Lesson) : Run
    data object Placement : Run
}

data class DrillState(
    val run: Run,
    val question: Question,
    val number: Int,
    val total: Int,
    /** The instrument of this question. */
    val timbre: Timbre,
    /** False until the sound itself starts, so the reference can't be answered by mistake. */
    val canAnswer: Boolean = false,
    val answer: Answer? = null,
)

data class DrillResult(
    val run: Run,
    val percent: Int,
    val correct: Int,
    val total: Int,
    val stars: Int,
    val passed: Boolean,
    /** Wrong answers worth hearing again, most frequent first. */
    val mixUps: List<Answer>,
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
    private val _skill = MutableStateFlow(Skill.NOTES)
    val skill: StateFlow<Skill> = _skill
    private val _playing = MutableStateFlow<Playing?>(null)
    val playing: StateFlow<Playing?> = _playing
    private val _customDrill = MutableStateFlow<Lesson?>(null)
    val customDrill: StateFlow<Lesson?> = _customDrill

    val paths: StateFlow<Map<Skill, List<PathStep>>> = repository.paths.shared(emptyMap())
    val editedLessons: StateFlow<Set<String>> = repository.editedLessons.shared(emptySet())
    val settings: StateFlow<Settings> = repository.settings.shared(Settings())
    val stats: StateFlow<Stats?> = repository.stats.shared(null)
    val update: StateFlow<UpdateState> get() = updater.state

    private var sound: Job? = null
    private var autoAdvance: Job? = null
    private var drill: Drill? = null
    private var placement: PlacementSource? = null
    private var sessionId = 0L
    private var startedAt = 0L
    private var askedAt = 0L

    init {
        viewModelScope.launch {
            installLessons()
            if (repository.needsWelcome()) _screen.value = Screen.Welcome
        }
    }

    fun show(screen: Screen) {
        stopSound()
        if (screen == Screen.Custom) loadCustomDrill(_customDrill.value?.skill ?: skill.value)
        _screen.value = screen
    }

    fun selectSkill(skill: Skill) {
        _skill.value = skill
    }

    /** Opens a lesson and makes its trainer the selected one. */
    fun open(lesson: Lesson) {
        _skill.value = lesson.skill
        show(Screen.LessonIntro(lesson))
    }

    fun back() {
        autoAdvance?.cancel()
        drill = null
        val current = _screen.value
        when {
            current is Screen.LessonEditor -> show(Screen.LessonIntro(current.lesson))
            current is Screen.DrillRun && current.state.run is Run.Custom -> show(Screen.Custom)
            current is Screen.Results && current.result.run is Run.Custom -> show(Screen.Custom)
            else -> show(Screen.Path)
        }
    }

    fun finishWelcome(takePlacement: Boolean) {
        viewModelScope.launch { repository.saveWelcomed() }
        if (takePlacement) start(Run.Placement) else show(Screen.Path)
    }

    /** The quick check for a locked lesson tests what the lesson before it teaches. */
    fun startCheck(target: Lesson) {
        val path = paths.value[target.skill].orEmpty()
        val before = path.getOrNull(path.indexOfFirst { it.lesson.id == target.id } - 1)?.lesson ?: return
        // One item alone can't be tested with multiple choice, so the check then borrows the next lesson's.
        start(Run.Check(if (before.items.size > 1) before else target, target))
    }

    fun start(run: Run) {
        stopSound()
        viewModelScope.launch {
            placement = null
            val source = when (run) {
                is Run.OfLesson -> LessonSource(run.lesson, scoresOf(run.lesson.skill))
                is Run.Check -> LessonSource(run.tested, scoresOf(run.tested.skill), Drill.SKIP_CHECK_QUESTIONS, yesNoQuestions = 0)
                is Run.Custom -> {
                    repository.saveCustomDrill(run.lesson)
                    LessonSource(run.lesson, scoresOf(run.lesson.skill))
                }
                Run.Session -> PlannedSource(planSession(repository.sessionProgress(), now()))
                Run.Placement -> PlacementSource(
                    repository.paths.first().filterKeys { it in settings.value.skills }
                        .mapValues { (_, path) -> path.map { it.lesson }.filter { it.isCheckpoint } },
                ).also { placement = it }
            }
            val newDrill = Drill(source)
            val question = newDrill.current ?: return@launch
            drill = newDrill
            sessionId = repository.startSession(
                when (run) {
                    is Run.OfLesson -> run.lesson.id
                    is Run.Check -> "check:${run.target.id}"
                    is Run.Custom -> "custom"
                    Run.Session -> "session"
                    Run.Placement -> "placement"
                },
            )
            startedAt = now()
            ask(DrillState(run, question, 1, newDrill.length, pickTimbre()), isFirst = true)
        }
    }

    private suspend fun scoresOf(skill: Skill): (String) -> Double {
        val scores = repository.scores(skill)
        return { scores[it] ?: 0.0 }
    }

    private fun pickTimbre() = settings.value.timbre ?: Timbre.entries.random()

    fun choose(item: String) = answer { if (it.current is Question.Choice) it.choose(item) else null }

    fun answerYesNo(yes: Boolean) = answer { if (it.current is Question.YesNo) it.answerYesNo(yes) else null }

    private fun answer(give: (Drill) -> Answer?) {
        val run = drill ?: return
        val state = (_screen.value as? Screen.DrillRun)?.state ?: return
        if (!state.canAnswer || state.answer != null) return
        val answer = give(run) ?: return
        val time = now()
        val session = sessionId
        val sessionMs = time - startedAt
        val responseMs = time - askedAt
        _screen.value = Screen.DrillRun(state.copy(answer = answer))
        viewModelScope.launch { repository.saveAnswer(session, answer, responseMs, sessionMs) }
        if (answer.correct) {
            autoAdvance = viewModelScope.launch {
                delay(CORRECT_PAUSE_MS)
                nextQuestion()
            }
        } else {
            playAnswer(answer, state.timbre)
        }
    }

    /** After a mistake: the chosen sound and then the one that really played. */
    fun replayAnswer() {
        val state = (_screen.value as? Screen.DrillRun)?.state ?: return
        playAnswer(state.answer ?: return, state.timbre)
    }

    fun playAnswer(answer: Answer, timbre: Timbre = pickTimbre()) = play {
        val question = answer.question
        if (answer.given != null && answer.given != question.sounding) {
            player.play(question.soundOf(answer.given), timbre)
            delay(COMPARE_GAP_MS)
        }
        player.play(question.soundOf(question.sounding), timbre)
    }

    fun replayQuestion() {
        val state = (_screen.value as? Screen.DrillRun)?.state ?: return
        if (state.canAnswer) play { player.play(state.question.soundOf(state.question.sounding), state.timbre) }
    }

    fun nextQuestion() {
        autoAdvance?.cancel()
        val run = drill ?: return
        val state = (_screen.value as? Screen.DrillRun)?.state ?: return
        if (state.answer == null) return
        run.advance()
        val question = run.current
        if (question == null) {
            finish(run, state.run)
        } else {
            ask(DrillState(state.run, question, state.number + 1, state.total, pickTimbre()), isFirst = false)
        }
    }

    private fun ask(state: DrillState, isFirst: Boolean) {
        _screen.value = Screen.DrillRun(state)
        play {
            val leadIn = if (state.question.skill == Skill.NOTES) noteLeadIn(state.question.lesson, isFirst) else emptyList()
            if (leadIn.isNotEmpty()) player.play(leadIn, state.timbre)
            delay(GAP_MS.toLong())
            askedAt = now()
            _screen.update { current ->
                if (current is Screen.DrillRun) Screen.DrillRun(current.state.copy(canAnswer = true)) else current
            }
            player.play(state.question.soundOf(state.question.sounding), state.timbre)
        }
    }

    private fun noteLeadIn(lesson: Lesson, isFirst: Boolean): List<NoteEvent> = buildList {
        var at = 0
        if (settings.value.resetChord && !isFirst) {
            val root = (RESET_LOWEST..RESET_HIGHEST).random()
            // Whole tones belong to no key, so they wipe out the feeling of the last note.
            for (step in 0..8 step 2) add(NoteEvent(root + step, at, RESET_MS, 0.35f))
            at += RESET_MS + GAP_MS
        }
        if (settings.value.referenceNote && lesson.reference) add(NoteEvent(Octave.MIDDLE.lowestMidi, at, REFERENCE_MS, 0.7f))
    }

    private fun finish(finished: Drill, run: Run) {
        stopSound()
        drill = null
        viewModelScope.launch {
            if (run is Run.Placement) return@launch finishPlacement()
            val lesson = when (run) {
                is Run.OfLesson -> run.lesson
                is Run.Check -> run.tested
                else -> null
            }
            val passed = lesson == null || finished.percent >= lesson.passPercent
            val stars = if (run is Run.OfLesson) repository.finishLesson(run.lesson, finished.percent) else 0
            if (run is Run.Check && passed) repository.skipTo(run.target)
            val next = when (run) {
                is Run.OfLesson -> {
                    val path = paths.value[run.lesson.skill].orEmpty().map { it.lesson }
                    path.getOrNull(path.indexOfFirst { it.id == run.lesson.id } + 1)
                }
                is Run.Check -> run.target
                else -> null
            }
            _screen.value = Screen.Results(
                DrillResult(
                    run = run,
                    percent = finished.percent,
                    correct = finished.correctCount,
                    total = finished.answers.size,
                    stars = stars,
                    passed = passed,
                    mixUps = mixUps(finished.answers),
                    next = next.takeIf { passed },
                ),
            )
        }
    }

    private suspend fun finishPlacement() {
        val passed = placement?.passed.orEmpty()
        for (lesson in passed.values) repository.skipThrough(lesson)
        val paths = repository.paths.first()
        _screen.value = Screen.Placed(
            settings.value.skills.map { skill -> skill to paths[skill].orEmpty().firstOrNull { !it.isDone }?.lesson },
        )
    }

    fun introduce(lesson: Lesson, item: Item) = play { player.play(lesson.introduce(item), pickTimbre()) }

    fun playTune(tune: Tune) {
        val events = tune.events()
        play(Playing(tune, 0)) {
            val highlight = launch {
                events.forEachIndexed { i, event ->
                    _playing.value = Playing(tune, i)
                    delay(event.lengthMs.toLong())
                }
            }
            player.play(events, pickTimbre())
            highlight.cancel()
        }
    }

    private fun play(what: Playing = Playing(), block: suspend CoroutineScope.() -> Unit) {
        sound?.cancel()
        sound = viewModelScope.launch {
            val me = coroutineContext[Job]
            _playing.value = what
            try {
                block()
            } finally {
                // A newer sound may already have taken over.
                if (sound === me) _playing.value = null
            }
        }
    }

    fun stopSound() {
        sound?.cancel()
        sound = null
        _playing.value = null
    }

    fun loadCustomDrill(skill: Skill) {
        viewModelScope.launch {
            _customDrill.value = repository.customDrill(skill) ?: defaultCustomDrill(skill)
        }
    }

    fun changeCustomDrill(lesson: Lesson) {
        _customDrill.value = lesson
    }

    fun saveLesson(lesson: Lesson) {
        viewModelScope.launch {
            repository.saveLesson(lesson)
            show(Screen.LessonIntro(lesson))
        }
    }

    fun restoreLesson(lesson: Lesson) {
        viewModelScope.launch {
            repository.restoreLesson(lesson.id)
            val shipped = repository.paths.first().getValue(lesson.skill).first { it.lesson.id == lesson.id }.lesson
            show(Screen.LessonIntro(shipped))
        }
    }

    fun moveLesson(lesson: Lesson, by: Int) {
        viewModelScope.launch { repository.moveLesson(lesson, by) }
    }

    fun saveSettings(settings: Settings) {
        if (skill.value in settings.hidden) settings.skills.firstOrNull()?.let { _skill.value = it }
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

    private fun <T> Flow<T>.shared(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    private fun now() = System.currentTimeMillis()

    companion object {
        private const val REFERENCE_MS = 700
        private const val RESET_MS = 500
        private const val GAP_MS = 250
        private const val COMPARE_GAP_MS = 350L
        private const val CORRECT_PAUSE_MS = 800L
        private const val RESET_LOWEST = 55
        private const val RESET_HIGHEST = 66
    }
}

fun defaultCustomDrill(skill: Skill) = Lesson(
    id = "custom",
    skill = skill,
    title = "Custom drill",
    items = skill.items.take(4).map { it.id },
    yesNoQuestions = 0,
)

private fun mixUps(answers: List<Answer>): List<Answer> = answers
    .filter { it.given != null }
    .groupBy { Triple(it.question.skill, it.question.sounding, it.given) }
    .values
    .sortedByDescending { it.size }
    .take(3)
    .map { it.first() }
