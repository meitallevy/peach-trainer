package com.peachtrainer.app.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.peachtrainer.app.BuildConfig
import com.peachtrainer.app.R
import com.peachtrainer.app.update.Release

@Composable
fun PeachTrainer(model: TrainerViewModel, onInstall: (Release) -> Unit) {
    val screen by model.screen.collectAsStateWithLifecycle()
    val path by model.path.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val stats by model.stats.collectAsStateWithLifecycle()
    val update by model.update.collectAsStateWithLifecycle()
    val playing by model.playing.collectAsStateWithLifecycle()

    BackHandler(enabled = screen != Screen.Path) { model.back() }

    Scaffold(
        containerColor = Peach.Background,
        bottomBar = { if (screen.isTab) Tabs(screen, model::show) },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (val current = screen) {
                Screen.Path -> PathScreen(
                    steps = path,
                    update = update,
                    onOpen = { model.show(Screen.LessonIntro(it)) },
                    onSkipTo = model::startSkipCheck,
                    onContinue = model::continuePath,
                    onUpdate = { model.show(Screen.SettingsScreen) },
                )
                Screen.Statistics -> StatsScreen(stats, settings.naming)
                Screen.SettingsScreen -> SettingsScreen(
                    settings, update, BuildConfig.VERSION_NAME, model::saveSettings, model::checkForUpdateNow, onInstall,
                )
                is Screen.LessonIntro -> LessonScreen(
                    lesson = current.lesson,
                    naming = settings.naming,
                    playing = playing,
                    onBack = model::back,
                    onPlayNote = model::playNote,
                    onPlayTune = model::playTune,
                    onStart = { model.startDrill(current.lesson) },
                )
                is Screen.DrillRun -> DrillScreen(
                    state = current.state,
                    naming = settings.naming,
                    isPlaying = playing != null,
                    onClose = model::back,
                    onReplay = model::replayQuestion,
                    onNote = model::answerNote,
                    onYesNo = model::answerYesNo,
                    onReplayAnswer = model::replayAnswer,
                    onNext = model::nextQuestion,
                )
                is Screen.Results -> ResultsScreen(
                    result = current.result,
                    naming = settings.naming,
                    onReplayPair = model::playPair,
                    onNext = { current.result.next?.let { model.show(Screen.LessonIntro(it)) } },
                    onRetry = { model.startDrill(current.result.lesson, current.result.isSkipCheck) },
                    onPath = model::back,
                )
            }
        }
    }
}

private val Screen.isTab get() = this == Screen.Path || this == Screen.Statistics || this == Screen.SettingsScreen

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
    Triple(Screen.Statistics, R.drawable.ic_stats, "Statistics"),
    Triple(Screen.SettingsScreen, R.drawable.ic_settings, "Settings"),
)
