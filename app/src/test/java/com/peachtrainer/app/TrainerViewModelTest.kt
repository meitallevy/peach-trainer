package com.peachtrainer.app

import android.app.Application
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.peachtrainer.app.data.PeachDatabase
import com.peachtrainer.app.data.Repository
import com.peachtrainer.app.data.Settings
import com.peachtrainer.app.music.Family
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.sound.NoteEvent
import com.peachtrainer.app.sound.SoundPlayer
import com.peachtrainer.app.sound.Timbre
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.ui.DrillState
import com.peachtrainer.app.ui.Run
import com.peachtrainer.app.ui.Screen
import com.peachtrainer.app.ui.TrainerViewModel
import java.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TrainerViewModelTest {
    private val played = mutableListOf<Pair<List<NoteEvent>, Timbre>>()
    private lateinit var database: PeachDatabase
    private lateinit var repository: Repository
    private lateinit var model: TrainerViewModel
    private val notes = shippedLessons.getValue(Skill.NOTES)

    @Before
    fun open() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, PeachDatabase::class.java).build()
        repository = Repository(database.dao())
        val player = object : SoundPlayer {
            override suspend fun play(events: List<NoteEvent>, timbre: Timbre) {
                played += events to timbre
                delay(50)
            }
        }
        model = TrainerViewModel(repository, player) {
            repository.installLessons("1") { shippedLessons.values.flatten() }
        }
        waitFor("the welcome") { model.screen.value == Screen.Welcome && model.paths.value.size == Skill.entries.size }
    }

    @After
    fun close() = database.close()

    /** Lets the app's clock and database run until [condition] holds. */
    private fun waitFor(what: String, condition: () -> Boolean) {
        repeat(500) {
            if (condition()) return
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(2)
        }
        error("Never happened: $what, on ${model.screen.value}")
    }

    private fun path(skill: Skill) = model.paths.value.getValue(skill)

    private val drill: DrillState? get() = (model.screen.value as? Screen.DrillRun)?.state

    private fun answer(correctly: Boolean) {
        when (val question = drill!!.question) {
            is Question.YesNo -> model.answerYesNo(question.answerIsYes == correctly)
            is Question.Build -> {
                for (midi in if (correctly) question.wanted.keys else setOf(question.prompt.start.midi)) model.pressKey(midi)
                model.checkKeys()
            }
            is Question.Choice, is Question.Find ->
                model.choose(if (correctly) question.sounding else question.options.first { it.id != question.sounding }.id)
        }
    }

    /** Answers until the drill is over, and returns the questions that came up. */
    private fun runDrill(correctly: (DrillState) -> Boolean): List<Question> {
        waitFor("the drill") { drill != null }
        val questions = mutableListOf<Question>()
        while (true) {
            waitFor("a question") { drill == null || drill?.canAnswer == true && drill?.answer == null }
            val state = drill ?: return questions
            questions += state.question
            answer(correctly(state))
            if (drill?.answer?.correct == false) model.nextQuestion()
            waitFor("the next step") { drill?.number != state.number }
        }
    }

    private val result get() = (model.screen.value as Screen.Results).result

    @Test
    fun `a perfect first lesson earns three stars and opens the second`() {
        model.finishWelcome(takePlacement = false)
        assertEquals(Screen.Path, model.screen.value)
        model.start(Run.OfLesson(notes[0]))
        runDrill { true }
        assertEquals(3, result.stars)
        assertEquals("notes-g", result.next?.id)
        waitFor("lesson two") { path(Skill.NOTES)[1].unlocked }
        assertEquals(20, runBlocking { repository.stats.first() }.answers)
    }

    @Test
    fun `a failed lesson shows mix-ups and opens nothing`() {
        model.start(Run.OfLesson(notes[1]))
        runDrill { it.number % 2 == 0 }
        assertFalse(result.passed)
        assertNull(result.next)
        assertTrue(result.mixUps.isNotEmpty())
        assertFalse(path(Skill.NOTES)[2].unlocked)
        played.clear()
        model.playAnswer(result.mixUps.first())
        waitFor("both sounds") { played.size == 2 }
        assertTrue(played[0].first != played[1].first)
    }

    @Test
    fun `the quick check opens a locked lesson only when passed`() {
        val target = shippedLessons.getValue(Skill.INTERVALS)[5]
        model.startCheck(target)
        assertEquals(10, runDrill { false }.size)
        assertEquals(1, path(Skill.INTERVALS).count { it.unlocked })
        model.startCheck(target)
        runDrill { true }
        assertEquals(target.id, result.next?.id)
        waitFor("the target to open") { path(Skill.INTERVALS)[5].unlocked }
        assertFalse(path(Skill.INTERVALS)[6].unlocked)
        assertEquals(1, path(Skill.NOTES).count { it.unlocked })
    }

    @Test
    fun `the placement test opens lessons up to the first hard checkpoint`() {
        model.finishWelcome(takePlacement = true)
        val asked = runDrill { it.question.skill == Skill.CHORDS }
        assertEquals(Family.EAR.skills.toSet(), asked.map { it.skill }.toSet())
        val starts = (model.screen.value as Screen.Placed).starts.toMap()
        assertNull("every chord lesson is done", starts[Skill.CHORDS])
        assertEquals("notes-c", starts[Skill.NOTES]?.id)
        waitFor("open chords") { path(Skill.CHORDS).all { it.unlocked } }
    }

    @Test
    fun `today's session covers every trainer that is on`() {
        model.saveSettings(Settings(hidden = setOf(Skill.SCALES), timbre = null))
        waitFor("the setting") { Skill.SCALES in model.settings.value.hidden }
        model.start(Run.Session(Family.EAR))
        val asked = runDrill { it.number % 4 != 0 }
        assertEquals(20, asked.size)
        assertEquals(Family.EAR.skills.toSet() - Skill.SCALES, asked.map { it.skill }.toSet())
        assertTrue("random instruments", played.map { it.second }.toSet().size > 1)
        assertTrue(result.passed)
    }

    @Test
    fun `a custom drill asks what was chosen and is remembered`() {
        model.loadCustomDrill(Skill.CHORDS)
        waitFor("the drill form") { model.customDrill.value?.skill == Skill.CHORDS }
        val chosen = model.customDrill.value!!.copy(items = listOf("dim", "aug"), questions = 10)
        model.start(Run.Custom(chosen))
        val asked = runDrill { true }
        assertEquals(10, asked.size)
        assertEquals(setOf("dim", "aug"), asked.map { it.sounding }.toSet())
        assertEquals(chosen, runBlocking { repository.customDrill(Skill.CHORDS) })
        model.back()
        assertEquals(Screen.Custom, model.screen.value)
    }

    @Test
    fun `after a mistake the right sound plays, and then any option can be heard`() {
        val chords = shippedLessons.getValue(Skill.CHORDS).first { it.id == "chords-check-triads" }
        model.start(Run.OfLesson(chords))
        waitFor("a question") { drill?.canAnswer == true }
        val question = drill!!.question
        model.hear("dim")
        assertNull("nothing to hear before the answer", drill!!.heard)
        played.clear()
        answer(correctly = false)
        waitFor("the right sound") { played.size == 1 && drill?.heard == null }
        assertEquals("only the right one", question.soundOf(question.sounding), played.single().first)
        for (item in chords.items) {
            model.hear(item)
            assertEquals(item, drill!!.heard)
            waitFor("the sound of $item") { drill?.heard == null }
            assertEquals(question.soundOf(item), played.last().first)
        }
        assertEquals(1, drill!!.number)
        assertEquals("listening isn't answering", 1, runBlocking { repository.stats.first() }.answers)
        model.nextQuestion()
        assertEquals(2, drill!!.number)
    }

    @Test
    fun `listening after a right answer stops it from moving on`() {
        val chords = shippedLessons.getValue(Skill.CHORDS).first { it.id == "chords-check-triads" }
        model.start(Run.OfLesson(chords))
        waitFor("a question") { drill?.canAnswer == true }
        answer(correctly = true)
        assertFalse(drill!!.waitsForNext)
        model.hear("aug")
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10))
        assertEquals(1, drill!!.number)
        assertTrue(drill!!.waitsForNext)
    }

    @Test
    fun `written questions stay silent until something is tapped`() {
        for (skill in listOf(Skill.FRETBOARD, Skill.SHAPES, Skill.WRITTEN_INTERVALS)) {
            val lesson = shippedLessons.getValue(skill).last()
            model.start(Run.OfLesson(lesson))
            waitFor("a question") { drill?.canAnswer == true && drill?.question?.skill == skill }
            played.clear()
            val question = drill!!.question
            answer(correctly = false)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
            assertTrue("$skill", played.isEmpty())
            assertEquals(1, drill!!.number)
            model.hear(question.sounding)
            waitFor("the sound") { played.size == 1 }
            assertEquals(question.soundOf(question.sounding), played.single().first)
            if (skill.family == Family.GUITAR) assertEquals(Timbre.GUITAR, played.single().second)
            model.back()
        }
    }

    private fun buildQuestion(skill: Skill): Question.Build {
        model.start(Run.OfLesson(shippedLessons.getValue(skill).last()))
        waitFor("a question") { drill?.canAnswer == true && drill?.question?.skill == skill }
        return drill!!.question as Question.Build
    }

    @Test
    fun `a skipped question shows the answer and comes back`() {
        for (skill in Skill.entries) {
            model.start(Run.OfLesson(shippedLessons.getValue(skill).last()))
            waitFor("a question") { drill?.canAnswer == true && drill?.question?.skill == skill }
            val missed = drill!!.question.sounding
            model.skip()
            assertTrue(drill!!.answer!!.skipped && !drill!!.answer!!.correct && drill!!.waitsForNext)
            repeat(2) {
                val number = drill!!.number
                model.nextQuestion()
                waitFor("a question") { drill?.number == number + 1 && drill?.canAnswer == true }
                answer(correctly = true)
            }
            val number = drill!!.number
            model.nextQuestion()
            waitFor("the missed one") { drill?.number == number + 1 }
            assertEquals("$skill", missed, drill!!.question.sounding)
            model.back()
        }
    }

    @Test
    fun `skipping in the placement test goes straight on`() {
        model.start(Run.Placement(Family.THEORY))
        waitFor("a question") { drill?.canAnswer == true }
        assertEquals(Skill.READING, drill!!.question.skill)
        model.skip()
        assertEquals(2, drill!!.number)
        assertNull(drill!!.answer)
        model.skip()
        assertEquals("two are enough to know", Skill.WRITTEN_INTERVALS, drill!!.question.skill)
        repeat(100) { model.skip() }
        waitFor("the starting points") { model.screen.value is Screen.Placed }
    }

    @Test
    fun `one key answers an interval`() {
        val question = buildQuestion(Skill.BUILD_INTERVALS)
        model.pressKey(question.wanted.keys.single())
        assertTrue(drill!!.answer!!.correct)
        assertTrue(played.isEmpty())
        model.pressKey(60)
        waitFor("the key") { played.size == 1 }
        assertEquals(listOf(60), played.single().first.map { it.midi })
        assertTrue("listening stops it from moving on", drill!!.waitsForNext)
    }

    @Test
    fun `chord keys can be taken back until they are checked`() {
        val question = buildQuestion(Skill.BUILD_CHORDS)
        model.checkKeys()
        assertNull("nothing chosen yet", drill!!.answer)
        val wrong = question.keys.first { midi -> question.wanted.keys.none { (it - midi) % 12 == 0 } }
        for (midi in question.wanted.keys.toList() + wrong + wrong) model.pressKey(midi)
        assertEquals(question.wanted.keys, drill!!.pressed)
        assertNull(drill!!.answer)
        model.checkKeys()
        assertTrue(drill!!.answer!!.correct)
        model.replayQuestion()
        waitFor("the chord") { played.size == 1 }
        assertEquals(question.soundOf(question.sounding), played.single().first)
    }

    @Test
    fun `guitar and theory have their own session and placement test`() {
        for (family in listOf(Family.GUITAR, Family.THEORY)) {
            model.start(Run.Session(family))
            assertEquals(family.skills.toSet(), runDrill { true }.map { it.skill }.toSet())
            model.start(Run.Placement(family))
            runDrill { it.question.skill == family.skills.first() }
            waitFor("the starting points") { model.screen.value is Screen.Placed }
            assertEquals(family.skills, (model.screen.value as Screen.Placed).starts.map { it.first })
            waitFor("open lessons") { path(family.skills.first()).all { it.unlocked } }
        }
        assertEquals(1, path(Skill.NOTES).count { it.unlocked })
    }

    @Test
    fun `answers before the sound plays are ignored`() {
        model.start(Run.OfLesson(notes[0]))
        waitFor("the drill") { drill != null }
        if (drill?.canAnswer == false) {
            model.answerYesNo(true)
            assertNull(drill?.answer)
        }
        waitFor("the note") { drill?.canAnswer == true }
        assertEquals(drill!!.question.soundOf(drill!!.question.sounding), played.last().first)
    }

    @Test
    fun `leaving a drill stops it`() {
        model.start(Run.OfLesson(notes[0]))
        waitFor("the note") { drill?.canAnswer == true }
        answer(correctly = true)
        model.back()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertEquals(Screen.Path, model.screen.value)
    }

    @Test
    fun `a changed lesson is saved and can be restored`() {
        model.saveLesson(notes[0].copy(mood = "Mine"))
        waitFor("the change") { (model.screen.value as? Screen.LessonIntro)?.lesson?.mood == "Mine" }
        waitFor("the path") { path(Skill.NOTES)[0].lesson.mood == "Mine" }
        model.restoreLesson(notes[0])
        waitFor("the original") { path(Skill.NOTES)[0].lesson == notes[0] }
    }
}
