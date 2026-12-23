package com.peachtrainer.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.peachtrainer.app.data.PeachDatabase
import com.peachtrainer.app.data.Repository
import com.peachtrainer.app.data.Settings
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.Skill
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Question
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RepositoryTest {
    private lateinit var database: PeachDatabase
    private lateinit var repository: Repository
    private var time = 1_000L

    private val lessons = listOf("a", "b", "c", "d").map {
        Lesson(id = it, skill = Skill.NOTES, title = it, explanation = "", notes = listOf(0, 7))
    }

    @Before
    fun open() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), PeachDatabase::class.java).build()
        repository = Repository(database.dao()) { time }
        repository.installLessons("1") { lessons }
    }

    @After
    fun close() = database.close()

    private suspend fun unlocked() = repository.path.first().filter { it.unlocked }.map { it.lesson.id }

    @Test
    fun `passing a lesson opens the next and keeps the best result`() = runBlocking {
        assertEquals(listOf("a"), unlocked())
        assertEquals(0, repository.finishLesson(lessons[0], 75))
        assertEquals(listOf("a"), unlocked())
        assertEquals(3, repository.finishLesson(lessons[0], 100))
        assertEquals(1, repository.finishLesson(lessons[0], 80))
        assertEquals(listOf("a", "b"), unlocked())
        val first = repository.path.first().first()
        assertEquals(3, first.stars)
        assertEquals(100, first.bestPercent)
    }

    @Test
    fun `the quick check opens everything up to the chosen lesson`() = runBlocking {
        repository.finishLesson(lessons[0], 90)
        repository.skipTo(lessons[2])
        assertEquals(listOf("a", "b", "c"), unlocked())
        assertEquals(listOf(2, 0, 0, 0), repository.path.first().map { it.stars })
    }

    @Test
    fun `an app update replaces lessons but keeps progress`() = runBlocking {
        repository.finishLesson(lessons[0], 100)
        repository.installLessons("1") { error("Same version, nothing to load") }
        repository.installLessons("2") { listOf(lessons[0].copy(title = "New title")) + lessons.drop(1) }
        val first = repository.path.first().first()
        assertEquals("New title", first.lesson.title)
        assertEquals(3, first.stars)
    }

    @Test
    fun `answers build up mastery and statistics`() = runBlocking {
        val session = repository.startSession(lessons[0])
        repeat(4) {
            val right = it != 0
            val question = Question.Choice(67, listOf(0, 7))
            repository.saveAnswer(session, Skill.NOTES, Answer(question, right, 7, 0.takeUnless { right }), 900, 60_000L * (it + 1))
        }
        val stats = repository.stats.first()
        assertEquals(4, stats.answers)
        assertEquals(75, stats.accuracyPercent)
        assertEquals(240_000, stats.practiceMs)
        assertEquals(0.6, stats.noteMastery.getValue(7), 1e-9)
    }

    @Test
    fun `settings are remembered`() = runBlocking {
        assertEquals(Settings(), repository.settings.first())
        val changed = Settings(NoteNaming.SOLFEGE, referenceNote = false, resetChord = false)
        repository.saveSettings(changed)
        assertEquals(changed, repository.settings.first())
        time = 5_000
        repository.saveUpdateCheck()
        assertEquals(5_000, repository.lastUpdateCheck())
    }
}
