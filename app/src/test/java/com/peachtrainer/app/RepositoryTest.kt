package com.peachtrainer.app

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.peachtrainer.app.data.Backup
import com.peachtrainer.app.data.PeachDatabase
import com.peachtrainer.app.data.Repository
import com.peachtrainer.app.data.Settings
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.Prompt
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.Transposition
import com.peachtrainer.app.sound.Timbre
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Question
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val zone = ZoneId.of("Asia/Jerusalem")
    private lateinit var database: PeachDatabase
    private lateinit var repository: Repository
    private var time = LocalDate.of(2026, 12, 23).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()

    private val lessons = listOf("a", "b", "c", "d").map { Lesson(it, Skill.NOTES, title = it, items = listOf("0", "7")) }
    private val chords = listOf(Lesson("x", Skill.CHORDS, title = "x", items = listOf("major", "minor")))

    private fun openDatabase() = Room.databaseBuilder(context, PeachDatabase::class.java, PeachDatabase.FILE_NAME).build()

    @Before
    fun open() = runBlocking {
        database = openDatabase()
        repository = Repository(database.dao(), zone) { time }
        repository.installLessons("1") { lessons + chords }
    }

    @After
    fun close() = database.close()

    private suspend fun notes() = repository.paths.first().getValue(Skill.NOTES)

    private suspend fun unlocked() = notes().filter { it.unlocked }.map { it.lesson.id }

    @Test
    fun `passing a lesson opens the next one of that trainer only`() = runBlocking {
        assertEquals(listOf("a"), unlocked())
        assertTrue(repository.paths.first().getValue(Skill.CHORDS).single().unlocked)
        assertEquals(0, repository.finishLesson(lessons[0], 75))
        assertEquals(listOf("a"), unlocked())
        assertEquals(3, repository.finishLesson(lessons[0], 100))
        assertEquals(1, repository.finishLesson(lessons[0], 80))
        assertEquals(listOf("a", "b"), unlocked())
        assertEquals(3, notes().first().stars)
    }

    @Test
    fun `checks and placement open lessons`() = runBlocking {
        repository.skipTo(lessons[2])
        assertEquals(listOf("a", "b", "c"), unlocked())
        repository.skipThrough(lessons[2])
        assertEquals(listOf("a", "b", "c", "d"), unlocked())
        assertTrue(notes().all { it.stars == 0 })
    }

    @Test
    fun `an app update replaces lessons but keeps progress and the user's changes`() = runBlocking {
        repository.finishLesson(lessons[0], 100)
        repository.saveLesson(lessons[1].copy(title = "Mine"))
        repository.installLessons("1") { error("Same version, nothing to load") }
        repository.installLessons("2") { lessons.map { it.copy(title = "New") } }
        assertEquals(listOf("New", "Mine", "New", "New"), notes().map { it.lesson.title })
        assertEquals(3, notes().first().stars)
        assertEquals(setOf("b"), repository.editedLessons.first())
        repository.restoreLesson("b")
        assertEquals("New", notes()[1].lesson.title)
    }

    @Test
    fun `new levels between finished ones are open, and moved lessons keep their place`() = runBlocking {
        repository.finishLesson(lessons[0], 100)
        repository.finishLesson(lessons[1], 100)
        repository.moveLesson(lessons[3], -1)
        val (a, b, c, d) = lessons
        val extra = listOf("new1", "new2").map { a.copy(id = it) }
        repository.installLessons("2") { listOf(a, extra[0], b, extra[1], c, d) }
        assertEquals(listOf("a", "new1", "b", "new2", "d", "c"), notes().map { it.lesson.id })
        assertEquals(listOf("a", "new1", "b", "new2"), unlocked())
        assertEquals(listOf("a", "b"), notes().filter { it.isDone }.map { it.lesson.id })
    }

    @Test
    fun `lessons move on their own path`() = runBlocking {
        repository.moveLesson(lessons[2], -1)
        assertEquals(listOf("a", "c", "b", "d"), notes().map { it.lesson.id })
        repository.moveLesson(lessons[2], -1)
        repository.moveLesson(lessons[2], -1)
        assertEquals(listOf("c", "a", "b", "d"), notes().map { it.lesson.id })
        repository.moveLesson(lessons[3], 1)
        assertEquals(listOf("c", "a", "b", "d"), notes().map { it.lesson.id })
    }

    private suspend fun practise(correct: Int, wrong: Int, ms: Long, lesson: Lesson = lessons[0], item: String = "7") {
        val session = repository.startSession(lesson.id)
        repeat(correct + wrong) {
            val right = it >= wrong
            val question = Question.Choice(lesson, item, Prompt(60))
            repository.saveAnswer(session, Answer(question, right, item, lesson.items.first().takeUnless { right }), 900, ms)
        }
    }

    @Test
    fun `answers build up mastery, statistics and records`() = runBlocking {
        val day = TimeUnit.DAYS.toMillis(1)
        time -= 9 * day
        practise(1, 0, 600_000)
        time += 8 * day
        practise(1, 1, 60_000)
        time += day
        practise(2, 0, 120_000)
        practise(1, 0, 30_000, chords[0], "major")
        val stats = repository.stats.first()
        assertEquals(6, stats.answers)
        assertEquals(83, stats.accuracyPercent)
        assertEquals(80, stats.skills.getValue(Skill.NOTES).accuracyPercent)
        assertEquals(0.8, stats.skills.getValue(Skill.NOTES).scores.getValue("7"), 1e-9)
        assertEquals(listOf(0L, 0L, 0L, 0L, 0L, 60_000L, 150_000L), stats.week.map { it.second })
        assertEquals(2, stats.streak)
        assertEquals(810_000, stats.totalMs)
        assertEquals(600_000, stats.bestDayMs)
        assertEquals(600_000, stats.bestWeekMs)
    }

    @Test
    fun `settings are remembered`() = runBlocking {
        assertEquals(Settings(), repository.settings.first())
        val changed = Settings(NoteNames(NoteNaming.SOLFEGE, Transposition.F), null, false, false, setOf(Skill.CHORDS, Skill.SCALES))
        repository.saveSettings(changed)
        assertEquals(changed, repository.settings.first())
        repository.saveSettings(changed.copy(timbre = Timbre.CELLO, hidden = emptySet()))
        assertEquals(Timbre.CELLO, repository.settings.first().timbre)
        assertTrue(repository.needsWelcome())
        repository.saveCustomDrill(chords[0])
        assertEquals(chords[0], repository.customDrill(Skill.CHORDS))
        repository.saveWelcomed()
        assertFalse(repository.needsWelcome())
    }

    @Test
    fun `a backup brings everything back`() = runBlocking {
        val backup = Backup(context)
        repository.finishLesson(lessons[0], 100)
        val saved = ByteArrayOutputStream().also { backup.export(database, it) }.toByteArray()
        repository.finishLesson(lessons[1], 100)

        for (bad in listOf("hello".toByteArray(), ByteArray(0), saved.copyOf(5000))) {
            assertThrows(IOException::class.java) { backup.import(ByteArrayInputStream(bad)) }
        }
        backup.useImported()
        assertEquals("a bad file changes nothing", listOf("a", "b", "c"), unlocked())

        backup.import(ByteArrayInputStream(saved))
        database.close()
        backup.useImported()
        database = openDatabase()
        repository = Repository(database.dao(), zone) { time }
        repository.installLessons("1") { error("Lessons came with the backup") }
        assertEquals(listOf("a", "b"), unlocked())
    }

    @Test
    fun `progress from version 0_1 survives, with a copy of the old file`() = runBlocking {
        database.close()
        context.deleteDatabase(PeachDatabase.FILE_NAME)
        val file = context.getDatabasePath(PeachDatabase.FILE_NAME)
        createVersion1(file)
        val backup = Backup(context)
        backup.beforeUpgrade()
        assertTrue(File(file.parentFile, "peach-v1.db").exists())

        database = openDatabase()
        repository = Repository(database.dao(), zone) { time }
        repository.installLessons("2") { lessons }
        assertEquals(listOf("a", "b"), unlocked())
        assertEquals(2, notes().first().stars)
        assertFalse(repository.needsWelcome())
        assertArrayEquals(arrayOf("0"), repository.scores(Skill.NOTES).keys.toTypedArray())
    }

    /** Builds the database exactly as version 0.1 of the app did, from its exported structure. */
    private fun createVersion1(file: File) {
        val schema = JSONObject(File("schemas/com.peachtrainer.app.data.PeachDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                old.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL("INSERT INTO lessons VALUES ('a', 0, '{\"id\":\"a\",\"skill\":\"NOTES\",\"title\":\"a\",\"notes\":[0]}')")
            old.execSQL("INSERT INTO lesson_progress VALUES ('a', 2, 95, 0)")
            old.execSQL("INSERT INTO sessions VALUES (1, 'a', 1000, 60000)")
            old.execSQL("INSERT INTO answers VALUES (1, 1, 'NOTES', '0', 60, 1, NULL, 1, 900, 1000)")
            old.execSQL("INSERT INTO mastery VALUES ('NOTES', '0', 1, 1, 1000)")
            old.execSQL("INSERT INTO settings VALUES ('lessons_version', '0.1.0')")
            old.version = 1
        }
    }
}
