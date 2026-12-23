package com.peachtrainer.app

import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.Skill
import com.peachtrainer.app.music.pitchClass
import com.peachtrainer.app.training.Drill
import com.peachtrainer.app.training.Mastery
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.training.starsFor
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrillTest {
    private val lesson = Lesson(
        id = "test", skill = Skill.NOTES, title = "", explanation = "",
        newNotes = listOf(4), notes = listOf(0, 4, 7), yesNoQuestions = 6,
    )

    private fun drill(lesson: Lesson = this.lesson, seed: Int = 1, mastery: (Int) -> Double = { 0.0 }) =
        Drill(lesson, mastery, random = Random(seed))

    private fun Drill.answerCorrectly() = when (val question = current) {
        is Question.Choice -> answerNote(pitchClass(question.midi))
        is Question.YesNo -> answerYesNo(question.answerIsYes)
    }

    private fun Drill.runAll(answer: Drill.() -> Unit = { answerCorrectly() }): Drill {
        while (true) {
            answer()
            if (isFinished) return this
            advance()
        }
    }

    @Test
    fun `yes or no questions come first, then choices`() {
        val questions = drill().runAll().answers.map { it.question }
        assertEquals(20, questions.size)
        assertTrue(questions.take(6).all { it is Question.YesNo })
        assertTrue(questions.drop(6).all { it is Question.Choice })
    }

    @Test
    fun `only the lesson's notes are asked, never three times in a row`() {
        repeat(50) { seed ->
            val asked = drill(seed = seed).runAll().answers.map { it.note }
            assertTrue(asked.all { it in lesson.notes })
            assertFalse(asked.windowed(3).any { it.toSet().size == 1 })
        }
    }

    @Test
    fun `new and weak notes come up more often`() {
        val counts = IntArray(12)
        repeat(200) { seed ->
            drill(seed = seed, mastery = { if (it == 0) 0.0 else 1.0 }).runAll().answers.forEach { counts[it.note]++ }
        }
        assertTrue("new note 4 beats the mastered 7", counts[4] > counts[7])
        assertTrue("weak note 0 beats the mastered 7", counts[0] > counts[7])
    }

    @Test
    fun `a missed note comes back after two other questions`() {
        repeat(30) { seed ->
            val run = drill(lesson.copy(yesNoQuestions = 0), seed)
            val missed = pitchClass(run.current.midi)
            val answer = run.answerNote(lesson.notes.first { it != missed })
            assertFalse(answer.correct)
            assertEquals(missed, answer.note)
            repeat(3) {
                run.advance()
                if (it < 2) run.answerCorrectly()
            }
            assertEquals(missed, pitchClass(run.current.midi))
        }
    }

    @Test
    fun `a one-note lesson has both yes and no answers`() {
        val questions = drill(lesson.copy(newNotes = listOf(0), notes = listOf(0), yesNoQuestions = 20)).runAll()
            .answers.map { it.question as Question.YesNo }
        assertTrue(questions.any { it.answerIsYes })
        assertTrue(questions.any { !it.answerIsYes })
        assertTrue(questions.all { it.asked == 0 })
    }

    @Test
    fun `score counts every answer`() {
        val run = drill()
        run.runAll { if (answers.size % 2 == 0) answerCorrectly() else answerWrongly() }
        assertEquals(10, run.correctCount)
        assertEquals(50, run.percent)
    }

    private fun Drill.answerWrongly() = when (val question = current) {
        is Question.Choice -> answerNote(question.options.first { it != pitchClass(question.midi) })
        is Question.YesNo -> answerYesNo(!question.answerIsYes)
    }

    @Test
    fun `stars follow the pass mark`() {
        assertEquals(listOf(0, 1, 1, 2, 2, 3), listOf(79, 80, 89, 90, 99, 100).map { starsFor(it, 80) })
    }

    @Test
    fun `mastery needs evidence, forgets old mistakes and fades`() {
        val day = TimeUnit.DAYS.toMillis(1)
        val once = Mastery().after(true, now = 0)
        assertEquals(0.2, once.score(0), 1e-9)
        val recovered = (1..20).fold(Mastery().after(false, 0)) { m, _ -> m.after(true, 0) }
        assertEquals(1.0, recovered.score(0), 1e-9)
        assertEquals(1.0, recovered.score(3 * day), 1e-9)
        assertEquals(0.9, recovered.score(8 * day), 1e-9)
        assertEquals(0.5, recovered.score(400 * day), 1e-9)
    }
}
