package com.peachtrainer.app.training

import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.music.Skill
import kotlin.random.Random

/**
 * The placement test. Each trainer is tested checkpoint by checkpoint and stops at the first one
 * that is too hard, so a beginner only answers a few questions per trainer.
 */
class PlacementSource(
    checkpoints: Map<Skill, List<Lesson>>,
    private val random: Random = Random.Default,
) : QuestionSource {
    private val stages = checkpoints.filterValues { it.isNotEmpty() }.map { it.value }
    private var skill = 0
    private var stage = 0
    private var asked = 0
    private var right = 0
    private var items: List<String> = emptyList()
    private var seen = 0

    private val _passed = mutableMapOf<Skill, Lesson>()

    /** The hardest checkpoint passed in each trainer. */
    val passed: Map<Skill, Lesson> get() = _passed

    override val length: Int get() = stages.sumOf { it.size } * PER_STAGE
    override val repeatsMistakes get() = false

    override fun topic(answers: List<Answer>): Topic? {
        if (answers.size > seen) {
            seen = answers.size
            asked++
            if (answers.last().correct) right++
            if (asked - right > ALLOWED_MISTAKES) {
                nextSkill()
            } else if (asked == PER_STAGE) {
                val lesson = stages[skill][stage]
                _passed[lesson.skill] = lesson
                if (++stage == stages[skill].size) nextSkill() else nextStage()
            }
        }
        val lesson = stages.getOrNull(skill)?.get(stage) ?: return null
        if (items.isEmpty()) items = lesson.asked.shuffled(random)
        return Topic(lesson, items[asked % items.size], yesNo = false)
    }

    override fun otherTopic(answers: List<Answer>): Topic? =
        stages.getOrNull(skill)?.get(stage)?.let { Topic(it, items.random(random), yesNo = false) }

    private fun nextSkill() {
        skill++
        stage = 0
        nextStage()
    }

    private fun nextStage() {
        asked = 0
        right = 0
        items = emptyList()
    }

    private companion object {
        const val PER_STAGE = 5
        const val ALLOWED_MISTAKES = 1
    }
}
