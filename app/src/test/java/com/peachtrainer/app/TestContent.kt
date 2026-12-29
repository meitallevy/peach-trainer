package com.peachtrainer.app

import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.parseLessons
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Drill
import com.peachtrainer.app.training.Question
import java.io.File

val earLessons: Map<Skill, List<Lesson>> get() = shippedLessons.filterKeys { !it.isSeen }

val shippedLessons: Map<Skill, List<Lesson>> = Skill.entries.associateWith { skill ->
    parseLessons(File("src/main/assets/lessons/${skill.name.lowercase()}.json").readText())
}

fun Drill.answer(correctly: Boolean): Answer = when (val question = checkNotNull(current)) {
    is Question.YesNo -> answerYesNo(question.answerIsYes == correctly)
    is Question.Build -> build(if (correctly) question.wanted.keys else setOf(question.prompt.start.midi))
    is Question.Choice, is Question.Find ->
        choose(if (correctly) question.sounding else question.options.first { it.id != question.sounding }.id)
}

fun Drill.runAll(correctly: (Question) -> Boolean = { true }): Drill {
    while (true) {
        answer(correctly(current ?: return this))
        advance()
    }
}
