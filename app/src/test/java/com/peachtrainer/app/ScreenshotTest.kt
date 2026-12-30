package com.peachtrainer.app

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.graphics.createBitmap
import com.github.takahirom.roborazzi.captureRoboImage
import com.peachtrainer.app.data.PathStep
import com.peachtrainer.app.data.Settings
import com.peachtrainer.app.data.SkillStats
import com.peachtrainer.app.data.Stats
import com.peachtrainer.app.feedback.Mark
import com.peachtrainer.app.feedback.Obstacle
import com.peachtrainer.app.feedback.Outbox
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.Prompt
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.Written
import com.peachtrainer.app.sound.Timbre
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.ui.CustomScreen
import com.peachtrainer.app.ui.DonePage
import com.peachtrainer.app.ui.DrawPage
import com.peachtrainer.app.ui.DrillResult
import com.peachtrainer.app.ui.DrillScreen
import com.peachtrainer.app.ui.DrillState
import com.peachtrainer.app.ui.EditorScreen
import com.peachtrainer.app.ui.FeedbackEverywhere
import com.peachtrainer.app.ui.FeedbackState
import com.peachtrainer.app.ui.FeedbackStep
import com.peachtrainer.app.ui.FeedbackViewModel
import com.peachtrainer.app.ui.LessonScreen
import com.peachtrainer.app.ui.LocalAccent
import com.peachtrainer.app.ui.PathScreen
import com.peachtrainer.app.ui.Peach
import com.peachtrainer.app.ui.PeachTheme
import com.peachtrainer.app.ui.PlacedScreen
import com.peachtrainer.app.ui.ResultsScreen
import com.peachtrainer.app.ui.Run
import com.peachtrainer.app.ui.SettingsScreen
import com.peachtrainer.app.ui.StatsScreen
import com.peachtrainer.app.ui.WelcomeScreen
import com.peachtrainer.app.ui.WritePage
import com.peachtrainer.app.ui.accent
import com.peachtrainer.app.ui.defaultCustomDrill
import java.io.File
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws every screen. `./gradlew recordRoborazziDebug` saves the pictures in app/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h820dp-420dpi", application = Application::class)
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val names = NoteNames()

    private fun lesson(id: String): Lesson = shippedLessons.values.flatten().first { it.id == id }

    private fun show(skill: Skill = Skill.NOTES, content: @Composable () -> Unit) = compose.setContent {
        PeachTheme {
            CompositionLocalProvider(LocalAccent provides skill.accent) {
                Box(Modifier.fillMaxSize().background(Peach.Background)) { content() }
            }
        }
    }

    private fun save(name: String) {
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun path(skill: Skill, done: Int) = show(skill) {
        val steps = shippedLessons.getValue(skill).mapIndexed { i, lesson ->
            PathStep(lesson, stars = if (i < done) 3 - i % 3 else 0, bestPercent = 0, skipped = false, unlocked = i <= done)
        }
        PathScreen(Skill.entries, skill, steps, names, {}, {}, {}, {})
    }

    @Test
    fun pathOfNotes() {
        path(Skill.NOTES, 2)
        save("path-notes")
    }

    @Test
    fun pathOfChords() {
        path(Skill.CHORDS, 5)
        save("path-chords")
    }

    @Test
    fun welcome() {
        show { WelcomeScreen({}, {}) }
        save("welcome")
    }

    @Test
    fun placed() {
        show { PlacedScreen(Skill.entries.map { it to shippedLessons.getValue(it).getOrNull(6).takeIf { l -> l?.skill != Skill.CHORDS } }, names, {}) }
        save("placed")
    }

    @Test
    fun intervalLesson() {
        show(Skill.INTERVALS) { LessonScreen(lesson("intervals-sixths"), names, null, {}, {}, {}, {}, {}) }
        save("lesson-intervals")
    }

    @Test
    fun scaleLesson() {
        show(Skill.SCALES) { LessonScreen(lesson("scales-dorian-mixolydian"), names, null, {}, {}, {}, {}, {}) }
        save("lesson-scales")
    }

    private fun drill(question: Question, answer: Answer? = null, names: NoteNames = this.names, playing: Boolean = false) = show(question.skill) {
        DrillScreen(
            DrillState(Run.OfLesson(question.lesson), question, 8, 20, Timbre.PIANO, canAnswer = true, answer = answer, heard = answer?.given, waitsForNext = answer?.correct == false),
            names, playing, {}, {}, {}, {}, {}, {},
        )
    }

    @Test
    fun noteMistake() {
        val question = Question.Choice(lesson("notes-check-all"), "3", Prompt(60))
        drill(question, Answer(question, false, "3", "4"), NoteNames(NoteNaming.SOLFEGE))
        save("drill-notes")
    }

    @Test
    fun allScales() {
        drill(Question.Choice(lesson("chords-master"), "major", Prompt(60)))
        save("drill-scales")
    }

    @Test
    fun allProgressions() {
        val question = Question.Choice(lesson("progressions-master"), "2-5-1", Prompt(60))
        drill(question, Answer(question, false, "2-5-1", "1-6-2-5"))
        save("drill-progressions")
    }

    @Test
    fun chordYesNo() {
        val question = Question.YesNo(lesson("chords-augmented"), "dim", Prompt(60), "aug")
        drill(question, Answer(question, false, "aug", "aug"))
        save("drill-chords")
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-320dpi", fontScale = 1.3f)
    fun smallPhoneWithLargeText() {
        val question = Question.Choice(lesson("scales-check-all"), "melodic", Prompt(60))
        drill(question, Answer(question, false, "melodic", "harmonic"))
        save("drill-small")
    }

    private fun seen(name: String, id: String, item: String, given: String? = null, pictures: List<String>? = null, index: Int = 0) {
        val lesson = lesson(id)
        // The first place that shows something interesting.
        val prompt = lesson.prompt(Random(index), item)
        val question = if (pictures == null) Question.Choice(lesson, item, prompt) else Question.Find(lesson, item, prompt, pictures)
        drill(question, given?.let { Answer(question, false, item, it) })
        save(name)
    }

    @Test
    fun fretName() = seen("seen-fret-name", "fretboard-all-name", "6")

    @Test
    fun fretFind() = seen("seen-fret-find", "fretboard-check-first", "7", pictures = emptyList())

    @Test
    fun fretFindWrong() = seen("seen-fret-wrong", "fretboard-all-find", "3", given = "4", pictures = emptyList())

    @Test
    fun shapeName() = seen("seen-shape-name", "shapes-master", "Cadd9", given = "Cmaj7")

    @Test
    fun shapeFind() = seen("seen-shape-find", "shapes-check-open", "G", pictures = listOf("C", "G", "Am", "F"))

    @Test
    fun barreFind() = seen("seen-barre-find", "barre-master", "C#m", given = "Bm", pictures = listOf("C#m", "Bm", "G7", "F#7"))

    @Test
    fun noteWritten() = seen("seen-reading", "reading-master", "Bb", index = 3)

    @Test
    fun intervalLetters() = seen("seen-interval-letters", "written-intervals-check-names", "A4")

    @Test
    fun intervalStaff() = seen("seen-interval-staff", "written-intervals-check-staff", "m6", given = "M6")

    @Test
    fun intervalFind() = seen("seen-interval-find", "written-intervals-together", "m2", pictures = listOf("m2", "M3", "P5", "M2"))

    @Test
    fun chordStaff() = seen("seen-chord", "written-chords-sevenths-inverted", "7", index = 2)

    @Test
    fun scaleStaff() = seen("seen-scale", "written-scales-staff", "harmonic")

    @Test
    fun scaleFind() = seen("seen-scale-find", "written-scales-master", "dorian", given = "blues", pictures = listOf("dorian", "blues", "major", "locrian"), index = 4)

    @Test
    fun keyName() = seen("seen-key", "keys-master", "Ab", index = 1)

    @Test
    fun keyFind() = seen("seen-key-find", "keys-minor-find", "F#m", pictures = listOf("Am", "F#m", "Cm", "Bm"))

    @Test
    @Config(qualifiers = "w320dp-h568dp-320dpi", fontScale = 1.3f)
    fun smallPhoneWithPictures() = seen("seen-small", "shapes-check-open", "G", given = "C", pictures = listOf("C", "G", "Am", "F"))

    private fun build(name: String, id: String, item: String, index: Int = 0, pressed: Set<Int> = emptySet(), checked: Boolean = false, names: NoteNames = this.names) {
        val lesson = lesson(id)
        val question = Question.Build(lesson, item, lesson.prompt(Random(index), item))
        val answer = if (checked) Answer(question, question.isAnswer(pressed), item, question.mistakenFor(pressed).takeIf { it != item }, pressed) else null
        show(question.skill) {
            DrillScreen(
                DrillState(Run.OfLesson(lesson), question, 8, 20, Timbre.PIANO, canAnswer = true, answer = answer, pressed = pressed, waitsForNext = answer?.correct == false),
                names, false, {}, {}, {}, {}, {}, {},
            )
        }
        save(name)
    }

    private fun skipped(name: String, question: Question) {
        drill(question, Answer(question, false, question.sounding, null, skipped = true))
        save(name)
    }

    @Test
    fun skippedFind() {
        val lesson = lesson("written-intervals-together")
        skipped("skipped-find", Question.Find(lesson, "m2", lesson.prompt(Random(0), "m2"), listOf("m2", "M3", "P5", "M2")))
    }

    @Test
    fun skippedKey() {
        val lesson = lesson("build-intervals-master")
        skipped("skipped-key", Question.Build(lesson, "M6", lesson.prompt(Random(4), "M6")))
    }

    /** As much room as is left on Meital's phone, between the camera and the navigation bar. */
    @Test
    @Config(qualifiers = "w411dp-h800dp-420dpi")
    fun theWholeStaffIsVisible() {
        val lesson = lesson("written-intervals-check-staff")
        val question = Question.Choice(lesson, "A4", Prompt(57, start = Written(33)))
        drill(question)
        val staff = compose.onNodeWithContentDescription("Staff", substring = true)
        val full = staff.fetchSemanticsNode()
        assertEquals("nothing is cut off", full.size.height.toFloat(), full.boundsInRoot.height, 1f)
        assertTrue("and it can still be read", full.size.height > 90 * 2.6f)
        save("staff-fits")
    }

    @Test
    fun buildInterval() = build("build-interval", "build-intervals-thirds", "m3")

    @Test
    fun buildIntervalWrong() = build("build-interval-wrong", "build-intervals-master", "d7", index = 5, pressed = setOf(66), checked = true)

    @Test
    fun buildChord() = build("build-chord", "build-chords-black-sevenths", "m7b5", index = 3, pressed = setOf(61, 64))

    @Test
    fun buildChordWrong() = build("build-chord-wrong", "build-chords-master", "9", index = 1, pressed = setOf(60, 64, 67), checked = true)

    @Test
    @Config(qualifiers = "w320dp-h568dp-320dpi", fontScale = 1.3f)
    fun buildOnSmallPhone() = build("build-small", "build-chords-master", "mM7", index = 2, pressed = setOf(60, 61, 67), checked = true, names = NoteNames(NoteNaming.SOLFEGE))

    @Test
    fun seenLessons() {
        val ids = listOf("fretboard-string-5", "shapes-first", "barre-a-seven", "barre-black-major", "reading-g-a-b", "written-intervals-seconds", "written-chords-dim", "written-scales-harmonic", "keys-minor-sharps", "build-intervals-down-seconds", "build-intervals-fourth-fifth", "build-chords-ninths")
        var shown by mutableStateOf(lesson(ids.first()))
        compose.setContent {
            PeachTheme {
                CompositionLocalProvider(LocalAccent provides shown.skill.accent) {
                    Box(Modifier.fillMaxSize().background(Peach.Background)) { LessonScreen(shown, names, null, {}, {}, {}, {}, {}) }
                }
            }
        }
        for (id in ids) {
            shown = lesson(id)
            compose.waitForIdle()
            save("lesson-$id")
        }
    }

    @Test
    fun aFretCanBeTappedAnywhereAlongIt() {
        val lesson = lesson("fretboard-check-first")
        val question = Question.Find(lesson, "7", lesson.prompt(null, "7"), emptyList())
        val chosen = mutableListOf<String>()
        show(Skill.FRETBOARD) {
            DrillScreen(DrillState(Run.OfLesson(lesson), question, 1, 20, Timbre.GUITAR, canAnswer = true), names, false, {}, {}, { chosen += it }, {}, {}, {})
        }
        for (fret in 0..4) compose.onNodeWithContentDescription("Fret $fret").performClick()
        assertEquals("the notes of the thickest string", listOf("4", "5", "6", "7", "8"), chosen)
    }

    @Test
    fun findSpelledNotes() = seen("seen-letters-find", "written-intervals-find-small", "m3", pictures = listOf("m2", "m3", "M3", "P4"))

    @Test
    fun findSpelledChords() = seen("seen-letters-chords", "written-chords-find-triads", "dim", pictures = listOf("dim", "major", "aug", "minor"))

    @Test
    @Config(qualifiers = "w320dp-h640dp-320dpi", fontScale = 1.3f)
    fun smallPhoneWithSpelledScale() {
        val lesson = lesson("written-scales-check-letters")
        drill(Question.Choice(lesson, "harmonic", lesson.prompt(Random(5), "harmonic")), names = NoteNames(NoteNaming.SOLFEGE))
        save("seen-small-scale")
    }

    @Test
    fun pathOfFretboard() {
        path(Skill.FRETBOARD, 3)
        save("path-fretboard")
    }

    @Test
    fun customOfWrittenIntervals() {
        show(Skill.WRITTEN_INTERVALS) { CustomScreen(Skill.entries, defaultCustomDrill(Skill.WRITTEN_INTERVALS), names, {}, {}, {}) }
        save("custom-written")
    }

    @Test
    fun writtenResults() {
        val lesson = lesson("shapes-check-open")
        val question = Question.Choice(lesson, "Am", lesson.prompt(null, "Am"))
        show(Skill.SHAPES) {
            ResultsScreen(DrillResult(Run.OfLesson(lesson), 70, 14, 20, 0, false, listOf(Answer(question, false, "Am", "E")), null), names, {}, {}, {}, {})
        }
        save("results-written")
    }

    @Test
    fun results() {
        val lesson = lesson("intervals-check-1")
        fun mistake(sounding: String, given: String) = Answer(Question.Choice(lesson, sounding, Prompt(60)), false, sounding, given)
        show(Skill.INTERVALS) {
            ResultsScreen(
                DrillResult(Run.OfLesson(lesson), 85, 17, 20, 1, true, listOf(mistake("4", "3"), mistake("7", "5")), lesson("intervals-seconds")),
                names, {}, {}, {}, {},
            )
        }
        save("results")
    }

    @Test
    fun custom() {
        show(Skill.CHORDS) { CustomScreen(Skill.entries, defaultCustomDrill(Skill.CHORDS), names, {}, {}, {}) }
        save("custom")
    }

    @Test
    fun editor() {
        show(Skill.INTERVALS) { EditorScreen(lesson("intervals-fifth"), names, true, 1, 19, {}, {}, {}, {}) }
        save("editor-1")
        compose.onAllNodesWithText("Melody").onFirst().performScrollTo()
        save("editor-2")
    }

    @Test
    fun statistics() {
        val today = LocalDate.of(2026, 12, 23)
        val stats = Stats(
            skills = Skill.entries.associateWith { skill ->
                if (skill == Skill.PROGRESSIONS) return@associateWith SkillStats(0, 0, emptyMap(), skill.items.size)
                SkillStats(240, 197, skill.items.take(6).mapIndexed { i, item -> item.id to 1.0 - i * 0.12 }.toMap(), skill.items.size)
            },
            week = listOf(6L, 0L, 12L, 5L, 0L, 15L, 8L).mapIndexed { i, m -> today.minusDays(6L - i) to m * 60_000 },
            totalMs = 5_400_000, bestDayMs = 900_000, bestWeekMs = 3_000_000, streak = 2,
        )
        show { StatsScreen(stats, Skill.entries, names) }
        save("statistics-1")
        compose.onAllNodesWithText("Intervals").onFirst().performScrollTo().performClick()
        compose.onAllNodesWithText("Major 2nd").onFirst().performScrollTo()
        save("statistics-2")
    }

    @Test
    fun settings() {
        show { SettingsScreen(Settings(hidden = setOf(Skill.SCALES)), "1.0.0", {}, {}, {}, {}) }
        save("settings-1")
        compose.onAllNodesWithText("Version 1.0.0").onFirst().performScrollTo()
        save("settings-2")
    }

    private fun feedback(step: FeedbackStep) = FeedbackState(
        step,
        picture = createBitmap(1080, 2254).apply { eraseColor(0xFFFFE0CC.toInt()) },
        lines = listOf(List(40) { Mark(0.5f + 0.3f * cos(it / 6f), 0.4f + 0.1f * sin(it / 6f)) }),
        title = "The chord sounds wrong",
        details = "It said diminished but played augmented.",
    )

    @Test
    fun feedbackDrawing() {
        show { DrawPage(feedback(FeedbackStep.DRAW), {}, {}, {}) }
        save("feedback-draw")
    }

    @Test
    fun feedbackWriting() {
        show { WritePage(feedback(FeedbackStep.WRITE), {}, {}, {}, {}) }
        save("feedback-write")
    }

    @Test
    fun feedbackSaved() {
        show { DonePage(feedback(FeedbackStep.DONE).copy(obstacle = Obstacle.OFFLINE), {}) }
        save("feedback-saved")
    }

    @Test
    fun feedbackTab() {
        val question = Question.Choice(lesson("notes-check-all"), "3", Prompt(60))
        show {
            val outbox = Outbox(File("none"), null)
            FeedbackEverywhere(remember { FeedbackViewModel(outbox) }, { null }, { "" }) {
                DrillScreen(
                    DrillState(Run.OfLesson(question.lesson), question, 8, 20, Timbre.PIANO, true, Answer(question, false, "3", "4")),
                    names, false, {}, {}, {}, {}, {}, {},
                )
            }
        }
        save("feedback-tab")
    }
}
