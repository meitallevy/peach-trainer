package com.peachtrainer.app.ui

import android.graphics.Bitmap
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.peachtrainer.app.BuildConfig
import com.peachtrainer.app.R
import com.peachtrainer.app.music.Skill

/** Things only the Android side of the app can do. */
class DeviceActions(
    val exportBackup: () -> Unit,
    val importBackup: () -> Unit,
    /** Of the app, with the dialog window that is open over it, if any. */
    val takeScreenshot: suspend (Window?) -> Bitmap?,
)

@Composable
fun PeachTrainer(model: TrainerViewModel, feedback: FeedbackViewModel, actions: DeviceActions) {
    val screen by model.screen.collectAsStateWithLifecycle()
    BackHandler(enabled = screen != Screen.Path && screen != Screen.Welcome) { model.back() }

    FeedbackEverywhere(feedback, actions.takeScreenshot, place = { placeOf(screen, model) }) {
        Scaffold(
            containerColor = Peach.Background,
            bottomBar = { if (screen in TABS.map { it.first }) Tabs(screen, model::show) },
        ) { padding ->
            Box(Modifier.padding(padding)) {
                CompositionLocalProvider(LocalAccent provides accentOf(screen, model)) { Content(screen, model, feedback, actions) }
            }
        }
    }
}

@Composable
private fun accentOf(screen: Screen, model: TrainerViewModel): Accent {
    val selected by model.skill.collectAsStateWithLifecycle()
    val custom by model.customDrill.collectAsStateWithLifecycle()
    val skill = when (screen) {
        Screen.Path -> selected
        Screen.Custom -> custom?.skill
        is Screen.LessonIntro -> screen.lesson.skill
        is Screen.LessonEditor -> screen.lesson.skill
        is Screen.DrillRun -> screen.state.question.skill
        is Screen.Results -> when (val run = screen.result.run) {
            is Run.OfLesson -> run.lesson.skill
            is Run.Check -> run.target.skill
            is Run.Custom -> run.lesson.skill
            Run.Session, Run.Placement -> null
        }
        is Screen.Placed, Screen.Welcome, Screen.Statistics, Screen.SettingsScreen -> null
    }
    return (skill ?: Skill.NOTES).accent
}

@Composable
private fun Content(screen: Screen, model: TrainerViewModel, feedback: FeedbackViewModel, actions: DeviceActions) {
    val paths by model.paths.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val playing by model.playing.collectAsStateWithLifecycle()
    val names = settings.names

    when (screen) {
        Screen.Welcome -> WelcomeScreen({ model.finishWelcome(true) }, { model.finishWelcome(false) })
        Screen.Path -> {
            val skill by model.skill.collectAsStateWithLifecycle()
            PathScreen(
                skills = settings.skills,
                skill = skill,
                steps = paths[skill].orEmpty(),
                names = names,
                onSkill = model::selectSkill,
                onOpen = model::open,
                onSkipTo = model::startCheck,
                onSession = { model.start(Run.Session) },
            )
        }
        Screen.Custom -> {
            val drill by model.customDrill.collectAsStateWithLifecycle()
            drill?.let {
                CustomScreen(settings.skills, it, names, model::loadCustomDrill, model::changeCustomDrill) { model.start(Run.Custom(it)) }
            }
        }
        Screen.Statistics -> {
            val stats by model.stats.collectAsStateWithLifecycle()
            StatsScreen(stats, settings.skills, names)
        }
        Screen.SettingsScreen -> {
            val connected by feedback.connected.collectAsStateWithLifecycle()
            val waiting by feedback.waiting.collectAsStateWithLifecycle()
            SettingsScreen(
                settings = settings,
                version = BuildConfig.VERSION_NAME,
                onChange = model::saveSettings,
                onPlacement = { model.start(Run.Placement) },
                onExport = actions.exportBackup,
                onImport = actions.importBackup,
                feedbackConnected = connected,
                feedbackWaiting = waiting,
                onConnectFeedback = feedback::openConnection,
            )
        }
        is Screen.LessonIntro -> LessonScreen(
            lesson = screen.lesson,
            names = names,
            playing = playing,
            onBack = model::back,
            onEdit = { model.show(Screen.LessonEditor(screen.lesson)) },
            onPlayItem = { model.introduce(screen.lesson, it) },
            onPlayTune = model::playTune,
            onStart = { model.start(Run.OfLesson(screen.lesson)) },
        )
        is Screen.LessonEditor -> {
            val edited by model.editedLessons.collectAsStateWithLifecycle()
            val path = paths[screen.lesson.skill].orEmpty()
            EditorScreen(
                original = screen.lesson,
                names = names,
                isEdited = screen.lesson.id in edited,
                position = path.indexOfFirst { it.lesson.id == screen.lesson.id },
                pathLength = path.size,
                onBack = model::back,
                onMove = { model.moveLesson(screen.lesson, it) },
                onRestore = { model.restoreLesson(screen.lesson) },
                onSave = model::saveLesson,
            )
        }
        is Screen.DrillRun -> DrillScreen(
            state = screen.state,
            names = names,
            isPlaying = playing != null,
            onClose = model::back,
            onReplay = model::replayQuestion,
            onChoose = model::choose,
            onYesNo = model::answerYesNo,
            onHear = model::hear,
            onNext = model::nextQuestion,
        )
        is Screen.Results -> ResultsScreen(
            result = screen.result,
            names = names,
            onReplay = { model.playAnswer(it) },
            onNext = { screen.result.next?.let(model::open) },
            onRetry = { model.start(screen.result.run) },
            onPath = model::back,
        )
        is Screen.Placed -> PlacedScreen(screen.starts, names, model::back)
    }
}

@Composable
private fun Tabs(current: Screen, onSelect: (Screen) -> Unit) {
    NavigationBar(containerColor = Peach.Card) {
        for ((screen, icon, label) in TABS) {
            NavigationBarItem(
                selected = current == screen,
                onClick = { onSelect(screen) },
                icon = { Icon(painterResource(icon), contentDescription = null) },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
            )
        }
    }
}

private val TABS = listOf(
    Triple(Screen.Path, R.drawable.ic_path, "Path"),
    Triple(Screen.Custom, R.drawable.ic_drill, "Drills"),
    Triple(Screen.Statistics, R.drawable.ic_stats, "Statistics"),
    Triple(Screen.SettingsScreen, R.drawable.ic_settings, "Settings"),
)
