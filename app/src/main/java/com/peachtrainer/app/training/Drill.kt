package com.peachtrainer.app.training

import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.music.pitchClass
import kotlin.random.Random

sealed interface Question {
    /** The MIDI note that plays. */
    val midi: Int

    /** "Which note is this?" */
    data class Choice(override val midi: Int, val options: List<Int>) : Question

    /** "Is this C?", where [asked] is the note named in the question. */
    data class YesNo(override val midi: Int, val asked: Int) : Question {
        val answerIsYes: Boolean get() = pitchClass(midi) == asked
    }
}

/** [note] is what the question was about, for mastery. [givenNote] is the wrong note chosen, if one was. */
data class Answer(val question: Question, val correct: Boolean, val note: Int, val givenNote: Int?)

/**
 * One run of questions for a lesson. New and weak notes come up more often, and a missed note
 * comes back a few questions later.
 */
class Drill(
    private val lesson: Lesson,
    private val masteryOf: (note: Int) -> Double,
    val length: Int = lesson.questions,
    private val yesNoQuestions: Int = lesson.yesNoQuestions,
    private val random: Random = Random.Default,
) {
    private val _answers = mutableListOf<Answer>()
    val answers: List<Answer> get() = _answers

    private val retries = mutableMapOf<Int, Int>()
    private val recentNotes = ArrayDeque<Int>()

    var current: Question = makeQuestion(0)
        private set

    val isFinished: Boolean get() = answers.size >= length
    val correctCount: Int get() = answers.count { it.correct }
    val percent: Int get() = if (answers.isEmpty()) 0 else correctCount * 100 / answers.size

    fun answerNote(note: Int): Answer {
        val question = current as Question.Choice
        val correct = pitchClass(question.midi) == note
        return record(Answer(question, correct, pitchClass(question.midi), note.takeUnless { correct }))
    }

    fun answerYesNo(yes: Boolean): Answer {
        val question = current as Question.YesNo
        val correct = yes == question.answerIsYes
        // Saying "no" to a C is about C, and so is saying "yes" to something else.
        return record(Answer(question, correct, question.asked, question.asked.takeIf { !correct && yes }))
    }

    /** Moves on to the next question. Call only while the drill is not finished. */
    fun advance() {
        check(!isFinished)
        current = makeQuestion(answers.size)
    }

    private fun record(answer: Answer): Answer {
        check(answers.lastOrNull()?.question !== answer.question) { "Already answered" }
        _answers += answer
        if (!answer.correct) retries[answer.note] = answers.size + RETRY_AFTER
        return answer
    }

    private fun makeQuestion(index: Int): Question {
        val due = retries.entries.firstOrNull { it.value <= index }?.key?.also { retries.remove(it) }
        val note = due ?: pickNote()
        recentNotes.addLast(note)
        if (recentNotes.size > 2) recentNotes.removeFirst()
        if (index >= yesNoQuestions) return Question.Choice(midiFor(note), lesson.notes)
        val sounding = if (random.nextBoolean()) note else otherNote(note)
        return Question.YesNo(midiFor(sounding), asked = note)
    }

    private fun pickNote(): Int {
        val justRepeated = recentNotes.size == 2 && recentNotes[0] == recentNotes[1]
        val candidates = lesson.notes.filterNot { justRepeated && lesson.notes.size > 1 && it == recentNotes.last() }
        val weights = candidates.map { note ->
            val weakness = 1.0 + 2.0 * (1.0 - masteryOf(note))
            if (note in lesson.newNotes) weakness * 2 else weakness
        }
        var roll = random.nextDouble() * weights.sum()
        candidates.forEachIndexed { i, note ->
            roll -= weights[i]
            if (roll < 0) return note
        }
        return candidates.last()
    }

    /** A different note for a "no" answer. A one-note lesson borrows from the rest of the scale. */
    private fun otherNote(note: Int): Int {
        val pool = lesson.notes.filter { it != note }.ifEmpty { WHITE_KEYS.filter { it != note } }
        return pool.random(random)
    }

    private fun midiFor(note: Int): Int = lesson.octaves.random(random).midi(note)

    companion object {
        /** How many other questions come between a mistake and its repeat. */
        const val RETRY_AFTER = 2
        const val SKIP_CHECK_QUESTIONS = 10
        private val WHITE_KEYS = listOf(0, 2, 4, 5, 7, 9, 11)
    }
}

/** No stars below the pass mark, one at it, two halfway to perfect, three for a perfect run. */
fun starsFor(percent: Int, passPercent: Int): Int = when {
    percent < passPercent -> 0
    percent >= 100 -> 3
    percent >= (passPercent + 100) / 2 -> 2
    else -> 1
}
