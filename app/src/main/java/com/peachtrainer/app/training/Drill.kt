package com.peachtrainer.app.training

import com.peachtrainer.app.lessons.Ask
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.music.BuiltItem
import com.peachtrainer.app.music.Item
import com.peachtrainer.app.music.Picture
import com.peachtrainer.app.music.Prompt
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.Written
import com.peachtrainer.app.music.keysAround
import com.peachtrainer.app.music.pitchClass
import com.peachtrainer.app.sound.NoteEvent
import kotlin.random.Random

/** What the next question is about. The lesson decides how it sounds or looks and what the choices are. */
data class Topic(val lesson: Lesson, val item: String, val yesNo: Boolean)

sealed interface Question {
    val lesson: Lesson

    /** The id of the item that plays or is shown: the right answer. */
    val sounding: String
    val prompt: Prompt
    val skill: Skill get() = lesson.skill

    /** The sound of any item in the way this question plays it. */
    fun soundOf(item: String): List<NoteEvent> = skill.item(item).sound(prompt)

    fun pictureOf(item: String): Picture? = skill.item(item).picture(prompt)

    /** The possible answers, for the questions that have a list of them. */
    val options: List<Item> get() = lesson.choices(sounding)

    /** "Which note is this?" */
    data class Choice(override val lesson: Lesson, override val sounding: String, override val prompt: Prompt) : Question

    /** "Which one is Am?" with a few [pictures] to choose from. On the fretboard there are none: any fret can be the answer. */
    data class Find(
        override val lesson: Lesson,
        override val sounding: String,
        override val prompt: Prompt,
        val pictures: List<String>,
    ) : Question {
        override val options: List<Item> get() = if (pictures.isEmpty()) skill.items else pictures.map(skill::item)
    }

    /** "Is this a major chord?", where [asked] is the item named in the question. */
    data class YesNo(
        override val lesson: Lesson,
        override val sounding: String,
        override val prompt: Prompt,
        val asked: String,
    ) : Question {
        val answerIsYes: Boolean get() = sounding == asked
    }

    /** "Which note is a minor 3rd above E♭?" or "Build Cm7", answered on the keys of a piano. */
    data class Build(override val lesson: Lesson, override val sounding: String, override val prompt: Prompt) : Question {
        val item: BuiltItem get() = skill.item(sounding) as BuiltItem

        /** The keys on screen, as MIDI numbers. */
        val keys: IntRange get() = keysAround(prompt.start, prompt.play)

        /** An interval is answered with one key, a chord with several. */
        val isOneKey: Boolean get() = skill == Skill.BUILD_INTERVALS

        /** The right keys, each with its note. What lies above the last key is taken an octave lower. */
        val wanted: Map<Int, Written> get() = wantedFor(item)

        private fun wantedFor(item: BuiltItem) = item.wanted(prompt).associateBy { if (it.midi > keys.last) it.midi - 12 else it.midi }

        /** The notes of a chord may be in any octave, and more than once. */
        fun isAnswer(pressed: Set<Int>, item: BuiltItem = this.item): Boolean =
            if (isOneKey) pressed == wantedFor(item).keys else pressed.map(::pitchClass).toSet() == wantedFor(item).keys.map(::pitchClass).toSet()

        /** What was built instead, if it has a name. One from the same lesson is more likely to be meant. */
        fun mistakenFor(pressed: Set<Int>): String? =
            skill.items.sortedByDescending { it.id in lesson.items }.firstOrNull { isAnswer(pressed, it as BuiltItem) }?.id
    }
}

/**
 * [item] is what the question was about, for mastery. [given] is the wrong item chosen, if one was.
 * [pressed] are the piano keys of a [Question.Build]. A [skipped] question counts as not known.
 */
data class Answer(
    val question: Question,
    val correct: Boolean,
    val item: String,
    val given: String?,
    val pressed: Set<Int> = emptySet(),
    val skipped: Boolean = false,
)

/** Decides what a run of questions is about. */
interface QuestionSource {
    /** The number of questions, or the most there can be if [topic] may end the run early. */
    val length: Int

    /** Whether a missed item should come back a few questions later. */
    val repeatsMistakes: Boolean get() = true

    /** The next topic, or null when the run is over. */
    fun topic(answers: List<Answer>): Topic?

    /** A topic to ask instead, when [topic] would sound exactly like the question before it. */
    fun otherTopic(answers: List<Answer>): Topic? = topic(answers)
}

/** Questions from one lesson. New and weak items come up more often. */
class LessonSource(
    private val lesson: Lesson,
    private val scoreOf: (item: String) -> Double,
    override val length: Int = lesson.questions,
    private val yesNoQuestions: Int = lesson.yesNoQuestions,
    private val random: Random = Random.Default,
) : QuestionSource {
    override fun topic(answers: List<Answer>): Topic? {
        if (answers.size >= length) return null
        val lastTwo = answers.takeLast(2).map { it.item }
        // Never the same item three times in a row.
        val worn = lastTwo.lastOrNull()?.takeIf { lastTwo.size == 2 && lastTwo[0] == lastTwo[1] }
        val candidates = lesson.asked.filter { it != worn }.ifEmpty { lesson.asked }
        val item = candidates.pickWeighted(random) { item ->
            val weakness = 1.0 + 2.0 * (1.0 - scoreOf(item))
            if (item in lesson.newItems) weakness * 2 else weakness
        }
        return Topic(lesson, item, yesNo = answers.size < yesNoQuestions)
    }
}

private fun <T> List<T>.pickWeighted(random: Random, weight: (T) -> Double): T {
    val weights = map(weight)
    var roll = random.nextDouble() * weights.sum()
    forEachIndexed { i, item ->
        roll -= weights[i]
        if (roll < 0) return item
    }
    return last()
}

/** A list of topics fixed in advance. */
class PlannedSource(private val topics: List<Topic>, private val random: Random = Random.Default) : QuestionSource {
    override val length get() = topics.size

    override fun topic(answers: List<Answer>): Topic? = topics.getOrNull(answers.size)

    override fun otherTopic(answers: List<Answer>): Topic? = topics.randomOrNull(random)
}

/** Runs through a [QuestionSource], keeping score. */
class Drill(private val source: QuestionSource, private val random: Random = Random.Default) {
    private val _answers = mutableListOf<Answer>()
    val answers: List<Answer> get() = _answers

    private val retries = mutableMapOf<Topic, Int>()

    /** Null when the drill is over. */
    var current: Question? = null
        private set
    private var currentTopic: Topic? = null

    val length: Int get() = source.length
    val correctCount: Int get() = answers.count { it.correct }
    val percent: Int get() = if (answers.isEmpty()) 0 else correctCount * 100 / answers.size

    init {
        advance()
    }

    fun choose(item: String): Answer {
        val question = checkNotNull(current).also { check(it is Question.Choice || it is Question.Find) }
        val correct = item == question.sounding
        return record(Answer(question, correct, question.sounding, item.takeUnless { correct }))
    }

    fun answerYesNo(yes: Boolean): Answer {
        val question = current as Question.YesNo
        val correct = yes == question.answerIsYes
        // Saying "no" to a C is about C, and so is saying "yes" to something else.
        return record(Answer(question, correct, question.asked, question.asked.takeIf { !correct && yes }))
    }

    fun build(pressed: Set<Int>): Answer {
        val question = current as Question.Build
        val correct = question.isAnswer(pressed)
        return record(Answer(question, correct, question.sounding, if (correct) null else question.mistakenFor(pressed), pressed))
    }

    fun skip(): Answer {
        val question = checkNotNull(current)
        val item = if (question is Question.YesNo) question.asked else question.sounding
        return record(Answer(question, correct = false, item, given = null, skipped = true))
    }

    /** Moves on to the next question, or to null at the end. */
    fun advance() {
        val planned = source.topic(answers)
        if (planned == null) {
            currentTopic = null
            current = null
            return
        }
        val due = retries.entries.firstOrNull { it.value <= answers.size }?.key
        // A repeat that would sound like the last question waits for the one after.
        if (due != null && askFresh(due)) {
            retries.remove(due)
            return
        }
        if (askFresh(planned)) return
        repeat(MAX_TRIES) {
            if (askFresh(source.otherTopic(answers) ?: planned)) return
        }
        // Only one sound is possible, such as a custom drill with one note in one octave.
        currentTopic = planned
        current = ask(planned)
    }

    /** Asks about [topic] with a sound that differs from the last question's. False if none was found. */
    private fun askFresh(topic: Topic): Boolean {
        val last = answers.lastOrNull()?.question?.heard()
        repeat(MAX_TRIES) {
            val question = ask(topic)
            if (question.heard() != last) {
                currentTopic = topic
                current = question
                return true
            }
        }
        return false
    }

    private fun Question.heard(): Any = pictureOf(sounding) ?: soundOf(sounding)

    private fun record(answer: Answer): Answer {
        check(answers.lastOrNull()?.question !== answer.question) { "Already answered" }
        _answers += answer
        val topic = checkNotNull(currentTopic)
        if (!answer.correct && source.repeatsMistakes) retries[topic] = answers.size + RETRY_AFTER
        return answer
    }

    private fun ask(topic: Topic): Question {
        val lesson = topic.lesson
        if (lesson.skill.isBuilt) return Question.Build(lesson, topic.item, lesson.prompt(random, topic.item))
        if (topic.yesNo) {
            val sounding = if (random.nextBoolean()) topic.item else otherItem(topic)
            return Question.YesNo(lesson, sounding, lesson.prompt(random, sounding), asked = topic.item)
        }
        val prompt = lesson.prompt(random, topic.item)
        if (lesson.skill.isSeen && lesson.ask.random(random) == Ask.FIND) {
            if (lesson.skill == Skill.FRETBOARD) return Question.Find(lesson, topic.item, prompt, emptyList())
            return find(topic)
        }
        return Question.Choice(lesson, topic.item, prompt)
    }

    /** Not everything can be written from every note, so this looks for a start that leaves enough to choose from. */
    private fun find(topic: Topic): Question {
        val lesson = topic.lesson
        val look = lesson.skill.item(topic.item).look
        val others = lesson.choices(topic.item, alike = PICTURES).filter { it.id != topic.item }
        val (prompt, drawable) = List(PROMPTS_TO_COMPARE) { lesson.prompt(random, topic.item) }
            .map { prompt -> prompt to others.filter { it.picture(prompt) != null } }
            .maxWith(compareBy({ (_, items) -> items.count { it.look == look }.coerceAtMost(2) }, { it.second.size.coerceAtMost(PICTURES - 1) }))
        if (drawable.isEmpty()) return Question.Choice(lesson, topic.item, prompt)
        // Those that look alike come first, so that the right one doesn't stand out.
        val pictures = drawable.shuffled(random).sortedByDescending { it.look == look }.take(PICTURES - 1).map { it.id } + topic.item
        return Question.Find(lesson, topic.item, prompt, pictures.shuffled(random))
    }

    /** A different item for a "no" answer. A one-item lesson borrows from the start of the trainer. */
    private fun otherItem(topic: Topic): String {
        val others = topic.lesson.choices(topic.item).filter { it.id != topic.item }
        val look = topic.lesson.skill.item(topic.item).look
        val pool = others.filter { it.look == look }.ifEmpty { others }.map { it.id }
            .ifEmpty { BEGINNER_CONTRASTS[topic.lesson.skill].orEmpty().filter { it != topic.item } }
            .ifEmpty { topic.lesson.copy(items = topic.lesson.skill.items.map { it.id }).choices(topic.item).map { it.id }.filter { it != topic.item } }
        return pool.random(random)
    }

    companion object {
        /** How many other questions come between a mistake and its repeat. */
        const val RETRY_AFTER = 2
        private const val MAX_TRIES = 30

        /** How many pictures there are to choose from. */
        const val PICTURES = 4
        private const val PROMPTS_TO_COMPARE = 12
        const val SKIP_CHECK_QUESTIONS = 10

        private val BEGINNER_CONTRASTS = mapOf(
            Skill.NOTES to listOf("0", "2", "4", "5", "7", "9", "11"),
            Skill.INTERVALS to listOf("3", "4", "5", "7", "12"),
            Skill.CHORDS to listOf("major", "minor", "dim"),
            Skill.SCALES to listOf("major", "minor", "harmonic"),
            Skill.PROGRESSIONS to listOf("authentic", "half", "plagal"),
        )
    }
}

/** No stars below the pass mark, one at it, two halfway to perfect, three for a perfect run. */
fun starsFor(percent: Int, passPercent: Int): Int = when {
    percent < passPercent -> 0
    percent >= 100 -> 3
    percent >= (passPercent + 100) / 2 -> 2
    else -> 1
}
