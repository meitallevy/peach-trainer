package com.peachtrainer.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.peachtrainer.app.data.PathStep
import com.peachtrainer.app.data.Settings
import com.peachtrainer.app.data.Stats
import com.peachtrainer.app.lessons.parseLessons
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.ui.DrillResult
import com.peachtrainer.app.ui.DrillScreen
import com.peachtrainer.app.ui.DrillState
import com.peachtrainer.app.ui.LessonScreen
import com.peachtrainer.app.ui.PathScreen
import com.peachtrainer.app.ui.Peach
import com.peachtrainer.app.ui.PeachTheme
import com.peachtrainer.app.ui.ResultsScreen
import com.peachtrainer.app.ui.SettingsScreen
import com.peachtrainer.app.ui.StatsScreen
import com.peachtrainer.app.update.Release
import com.peachtrainer.app.update.UpdateState
import com.peachtrainer.app.update.Version
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws every screen. `./gradlew recordRoborazziDebug` saves the pictures in app/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h820dp-420dpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val lessons = parseLessons(File("src/main/assets/lessons/notes.json").readText())
    private val update = UpdateState.Available(
        Release(Version(0, 2, 0), "Intervals and chords", "https://example.com/a.apk", "", 0),
    )

    private fun shoot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            PeachTheme { Box(Modifier.fillMaxSize().background(Peach.Background)) { content() } }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun path() = shoot("path") {
        val steps = lessons.mapIndexed { i, lesson ->
            PathStep(lesson, stars = listOf(3, 2, 1).getOrElse(i) { 0 }, bestPercent = 0, skipped = false, unlocked = i <= 3)
        }
        PathScreen(steps, update, {}, {}, {}, {})
    }

    @Test
    fun lesson() = shoot("lesson") {
        LessonScreen(lessons.first { it.id == "notes-f-b" }, NoteNaming.FLATS, null, {}, {}, {}, {})
    }

    @Test
    fun lessonWithOneTune() = shoot("lesson-one-tune") {
        LessonScreen(lessons.first { it.id == "notes-f-sharp" }, NoteNaming.SOLFEGE, null, {}, {}, {}, {})
    }

    private val drill = DrillState(lessons[9], false, Question.Choice(63, lessons[9].notes), 8, 20, canAnswer = true)

    @Test
    fun drillQuestion() = shoot("drill-question") {
        DrillScreen(
            drill.copy(lesson = lessons[4], question = Question.Choice(64, listOf(0, 2, 4, 5, 7, 9, 11))),
            NoteNaming.FLATS, false, {}, {}, {}, {}, {}, {},
        )
    }

    @Test
    fun drillMistake() = shoot("drill-mistake") {
        val answer = Answer(drill.question, false, 3, 4)
        DrillScreen(drill.copy(answer = answer), NoteNaming.SOLFEGE, false, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun drillYesNo() = shoot("drill-yes-no") {
        val question = Question.YesNo(60, 0)
        DrillScreen(drill.copy(question = question, answer = Answer(question, true, 0, null)), NoteNaming.FLATS, false, {}, {}, {}, {}, {}, {})
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-320dpi", fontScale = 1.3f)
    fun drillOnSmallPhoneWithLargeText() = shoot("drill-small") {
        DrillScreen(drill.copy(answer = Answer(drill.question, false, 3, 4)), NoteNaming.SOLFEGE, false, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun results() = shoot("results") {
        ResultsScreen(
            DrillResult(lessons[4], false, 85, 17, 20, 1, true, listOf(65 to 64, 71 to 72), lessons[5]),
            NoteNaming.FLATS, { _, _ -> }, {}, {}, {},
        )
    }

    @Test
    fun statistics() = shoot("statistics") {
        StatsScreen(Stats(240, 197, 41 * 60_000L, mapOf(0 to 0.95, 7 to 0.9, 4 to 0.7, 2 to 0.55, 9 to 0.4)), NoteNaming.FLATS)
    }

    @Test
    fun settings() = shoot("settings") { SettingsScreen(Settings(), update, "0.1.0", {}, {}, {}) }
}
