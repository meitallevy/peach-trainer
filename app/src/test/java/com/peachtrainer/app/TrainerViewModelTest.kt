package com.peachtrainer.app

import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.peachtrainer.app.data.PeachDatabase
import com.peachtrainer.app.data.Repository
import com.peachtrainer.app.lessons.parseLessons
import com.peachtrainer.app.music.pitchClass
import com.peachtrainer.app.sound.NoteEvent
import com.peachtrainer.app.sound.SoundPlayer
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.ui.DrillState
import com.peachtrainer.app.ui.Screen
import com.peachtrainer.app.ui.TrainerViewModel
import com.peachtrainer.app.update.Updater
import com.peachtrainer.app.update.Version
import java.io.File
import java.time.Duration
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
@Config(sdk = [35], application = android.app.Application::class)
class TrainerViewModelTest {
    private val played = mutableListOf<List<NoteEvent>>()
    private lateinit var database: PeachDatabase
    private lateinit var repository: Repository
    private lateinit var model: TrainerViewModel
    private val lessons = parseLessons(File("src/main/assets/lessons/notes.json").readText())

    @Before
    fun open() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        database = Room.inMemoryDatabaseBuilder(context, PeachDatabase::class.java).build()
        repository = Repository(database.dao())
        val player = object : SoundPlayer {
            override suspend fun play(events: List<NoteEvent>) {
                played += events
            }
        }
        model = TrainerViewModel(repository, player, Updater(context, "none/none", Version(0, 1, 0))) {
            repository.installLessons("1") { lessons }
        }
        waitFor("lessons") { model.path.value.isNotEmpty() }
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
        error("Never happened: $what")
    }

    private val drill: DrillState? get() = (model.screen.value as? Screen.DrillRun)?.state

    private fun answer(correctly: Boolean) {
        when (val question = drill!!.question) {
            is Question.YesNo -> model.answerYesNo(question.answerIsYes == correctly)
            is Question.Choice -> {
                val right = pitchClass(question.midi)
                model.answerNote(if (correctly) right else question.options.first { it != right })
            }
        }
    }

    private fun runDrill(correctly: (number: Int) -> Boolean): Screen.Results {
        while (true) {
            waitFor("a question") { drill?.canAnswer == true && drill?.answer == null || model.screen.value is Screen.Results }
            (model.screen.value as? Screen.Results)?.let { return it }
            val number = drill!!.number
            answer(correctly(number))
            if (drill?.answer?.correct == false) model.nextQuestion()
            waitFor("the next step") { drill?.number != number }
        }
    }

    @Test
    fun `a perfect first lesson earns three stars and opens the second`() {
        model.continuePath()
        val intro = model.screen.value as Screen.LessonIntro
        assertEquals("notes-c", intro.lesson.id)
        model.startDrill(intro.lesson)
        val result = runDrill { true }.result
        assertEquals(3, result.stars)
        assertEquals("notes-g", result.next?.id)
        waitFor("lesson two") { model.path.value[1].unlocked }
        assertEquals(20, runBlocking { repository.stats.first() }.answers)
    }

    @Test
    fun `a failed lesson shows mix-ups and stays locked`() {
        model.startDrill(lessons[1])
        val result = runDrill { it % 2 == 0 }.result
        assertFalse(result.passed)
        assertNull(result.next)
        assertTrue(result.mixUps.isNotEmpty())
        assertTrue(result.mixUps.all { (heard, chosen) -> heard != chosen })
        assertFalse(model.path.value[2].unlocked)
    }

    @Test
    fun `passing the quick check opens a locked lesson`() {
        val target = lessons[5]
        model.startSkipCheck(target)
        val result = runDrill { true }.result
        assertTrue(result.isSkipCheck && result.passed)
        assertEquals(10, result.total)
        assertEquals(target.id, result.next?.id)
        waitFor("the target to open") { model.path.value[5].unlocked }
        assertFalse(model.path.value[6].unlocked)
    }

    @Test
    fun `a failed quick check opens nothing`() {
        model.startSkipCheck(lessons[5])
        assertFalse(runDrill { false }.result.passed)
        assertEquals(1, model.path.value.count { it.unlocked })
    }

    @Test
    fun `answers before the note plays are ignored`() {
        model.startDrill(lessons[0])
        waitFor("the drill") { drill != null }
        if (drill?.canAnswer == false) {
            model.answerYesNo(true)
            assertNull(drill?.answer)
        }
        waitFor("the note") { drill?.canAnswer == true }
        assertEquals(drill!!.question.midi, played.last().single().midi)
    }

    @Test
    fun `leaving a drill stops it`() {
        model.startDrill(lessons[0])
        waitFor("the note") { drill?.canAnswer == true }
        answer(correctly = true)
        model.back()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertEquals(Screen.Path, model.screen.value)
    }
}
