package com.peachtrainer.app.data

import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.Skill
import com.peachtrainer.app.lessons.lessonFromJson
import com.peachtrainer.app.lessons.toJson
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Mastery
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.training.starsFor
import kotlin.math.max
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class Settings(
    val naming: NoteNaming = NoteNaming.FLATS,
    /** Play C before each question. */
    val referenceNote: Boolean = true,
    /** Play a chord between questions that clears the last note from memory. */
    val resetChord: Boolean = true,
)

data class PathStep(val lesson: Lesson, val stars: Int, val bestPercent: Int, val skipped: Boolean, val unlocked: Boolean) {
    val isDone: Boolean get() = stars > 0 || skipped
}

data class Stats(val answers: Int, val correct: Int, val practiceMs: Long, val noteMastery: Map<Int, Double>) {
    val accuracyPercent: Int get() = if (answers == 0) 0 else correct * 100 / answers
    val masteryPercent: Int get() = (noteMastery.values.sum() / NOTES_IN_OCTAVE * 100).toInt()

    private companion object {
        const val NOTES_IN_OCTAVE = 12
    }
}

class Repository(private val dao: PeachDao, private val now: () -> Long = System::currentTimeMillis) {

    /** Copies the shipped lessons into the database, once per app version. */
    suspend fun installLessons(appVersion: String, load: () -> List<Lesson>) {
        if (dao.setting(LESSONS_VERSION) == appVersion) return
        dao.replaceLessons(load().mapIndexed { i, lesson -> LessonRow(lesson.id, i, lesson.toJson()) })
        dao.saveSetting(SettingRow(LESSONS_VERSION, appVersion))
    }

    /** The path, with each lesson open once the one before it is done. */
    val path: Flow<List<PathStep>> = combine(dao.lessons(), dao.progress()) { lessons, progress ->
        val byId = progress.associateBy { it.lessonId }
        var previousDone = true
        lessons.map { row ->
            val saved = byId[row.id] ?: ProgressRow(row.id)
            val step = PathStep(lessonFromJson(row.json), saved.stars, saved.bestPercent, saved.skipped, unlocked = false)
            step.copy(unlocked = previousDone || step.isDone).also { previousDone = step.isDone }
        }
    }

    suspend fun startSession(lesson: Lesson): Long =
        dao.startSession(SessionRow(lessonId = lesson.id, startedAt = now()))

    suspend fun saveAnswer(sessionId: Long, skill: Skill, answer: Answer, responseMs: Long, sessionMs: Long) {
        val time = now()
        val item = answer.note.toString()
        val before = masteryRows(skill).first()[answer.note] ?: Mastery()
        val after = before.after(answer.correct, time)
        dao.saveAnswer(
            AnswerRow(
                sessionId = sessionId,
                skill = skill.name,
                item = item,
                midi = answer.question.midi,
                yesNo = answer.question is Question.YesNo,
                given = answer.givenNote?.toString(),
                correct = answer.correct,
                responseMs = responseMs,
                answeredAt = time,
            ),
            MasteryRow(skill.name, item, after.history, after.answers, after.lastPracticedAt),
            sessionMs,
        )
    }

    /** Records a finished lesson, keeping the best result so far. Returns the stars of this run. */
    suspend fun finishLesson(lesson: Lesson, percent: Int): Int {
        val stars = starsFor(percent, lesson.passPercent)
        val saved = dao.progressOf(lesson.id) ?: ProgressRow(lesson.id)
        dao.saveProgress(
            saved.copy(stars = max(saved.stars, stars), bestPercent = max(saved.bestPercent, percent)),
        )
        return stars
    }

    /** Opens [target] by marking every unfinished lesson before it as skipped. */
    suspend fun skipTo(target: Lesson) {
        for (step in path.first().takeWhile { it.lesson.id != target.id }.filterNot { it.isDone }) {
            val saved = dao.progressOf(step.lesson.id) ?: ProgressRow(step.lesson.id)
            dao.saveProgress(saved.copy(skipped = true))
        }
    }

    /** Current score from 0 to 1 per note. */
    fun noteScores(): Flow<Map<Int, Double>> =
        masteryRows(Skill.NOTES).map { all -> all.mapValues { it.value.score(now()) } }

    val stats: Flow<Stats> = combine(dao.totals(), dao.practiceMs(), noteScores()) { totals, ms, scores ->
        Stats(totals.answers, totals.correct, ms, scores)
    }

    val settings: Flow<Settings> = dao.settings().map { rows ->
        val saved = rows.associate { it.name to it.value }
        val defaults = Settings()
        Settings(
            naming = NoteNaming.entries.find { it.name == saved[NAMING] } ?: defaults.naming,
            referenceNote = saved[REFERENCE]?.toBoolean() ?: defaults.referenceNote,
            resetChord = saved[RESET_CHORD]?.toBoolean() ?: defaults.resetChord,
        )
    }

    suspend fun saveSettings(settings: Settings) {
        dao.saveSetting(SettingRow(NAMING, settings.naming.name))
        dao.saveSetting(SettingRow(REFERENCE, settings.referenceNote.toString()))
        dao.saveSetting(SettingRow(RESET_CHORD, settings.resetChord.toString()))
    }

    suspend fun lastUpdateCheck(): Long = dao.setting(LAST_UPDATE_CHECK)?.toLong() ?: 0

    suspend fun saveUpdateCheck() = dao.saveSetting(SettingRow(LAST_UPDATE_CHECK, now().toString()))

    private fun masteryRows(skill: Skill): Flow<Map<Int, Mastery>> = dao.mastery(skill.name).map { rows ->
        rows.associate { it.item.toInt() to Mastery(it.history, it.answers, it.lastPracticedAt) }
    }

    private companion object {
        const val LESSONS_VERSION = "lessons_version"
        const val NAMING = "note_naming"
        const val REFERENCE = "reference_note"
        const val RESET_CHORD = "reset_chord"
        const val LAST_UPDATE_CHECK = "last_update_check"
    }
}
