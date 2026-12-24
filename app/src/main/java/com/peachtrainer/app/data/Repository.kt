package com.peachtrainer.app.data

import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.lessonFromJson
import com.peachtrainer.app.lessons.toJson
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.Transposition
import com.peachtrainer.app.sound.Timbre
import com.peachtrainer.app.training.Answer
import com.peachtrainer.app.training.Mastery
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.training.SkillProgress
import com.peachtrainer.app.training.starsFor
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.max
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

data class Settings(
    val names: NoteNames = NoteNames(),
    /** Null picks a different instrument for every question. */
    val timbre: Timbre? = Timbre.PIANO,
    /** Play C before each note question. */
    val referenceNote: Boolean = true,
    /** Play a chord between note questions that clears the last note from memory. */
    val resetChord: Boolean = true,
    /** Trainers the user has switched off. */
    val hidden: Set<Skill> = emptySet(),
) {
    val skills: List<Skill> get() = Skill.entries.filterNot { it in hidden }
}

data class PathStep(val lesson: Lesson, val stars: Int, val bestPercent: Int, val skipped: Boolean, val unlocked: Boolean) {
    val isDone: Boolean get() = stars > 0 || skipped
}

data class SkillStats(val answers: Int, val correct: Int, val scores: Map<String, Double>, val itemCount: Int) {
    val accuracyPercent: Int get() = if (answers == 0) 0 else correct * 100 / answers
    val masteryPercent: Int get() = (scores.values.sum() / itemCount * 100).toInt()
}

data class Stats(
    val skills: Map<Skill, SkillStats>,
    /** Practice time per day for the last seven days, today last. */
    val week: List<Pair<LocalDate, Long>>,
    val totalMs: Long,
    val bestDayMs: Long,
    val bestWeekMs: Long,
    /** Days in a row with practice, up to today or yesterday. */
    val streak: Int,
) {
    val answers: Int get() = skills.values.sumOf { it.answers }
    val accuracyPercent: Int get() = if (answers == 0) 0 else skills.values.sumOf { it.correct } * 100 / answers
    val masteryPercent: Int
        get() {
            // Trainers that were never opened don't pull it down.
            val practised = skills.values.filter { it.answers > 0 }
            return if (practised.isEmpty()) 0 else (practised.sumOf { it.scores.values.sum() } / practised.sumOf { it.itemCount } * 100).toInt()
        }
}

class Repository(
    private val dao: PeachDao,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lessonsReady = CompletableDeferred<Unit>()

    /** Copies the shipped lessons into the database, once per app version. */
    suspend fun installLessons(appVersion: String, load: () -> List<Lesson>) {
        if (dao.setting(LESSONS_VERSION) != appVersion) {
            val rows = load().mapIndexed { i, lesson -> LessonRow(lesson.id, i, lesson.toJson()) }
            keepMovedLessons(dao.lessons().first(), rows)
            dao.replaceLessons(rows)
            save(LESSONS_VERSION to appVersion)
        }
        lessonsReady.complete(Unit)
    }

    /** A moved lesson has the position of the lesson whose place it took, so it follows that lesson. */
    private suspend fun keepMovedLessons(old: List<LessonRow>, new: List<LessonRow>) {
        val idAt = old.associate { it.position to it.id }
        val positionOf = new.associate { it.id to it.position }
        dao.saveLessonEdits(
            dao.lessonEdits().first().filter { it.position != null }.map { it.copy(position = positionOf[idAt[it.position]]) },
        )
    }

    /**
     * Each trainer's path, with a lesson open once the one before it is done.
     * Lessons that an app update adds before the furthest finished one are open too.
     */
    val paths: Flow<Map<Skill, List<PathStep>>> = flow {
        // Lessons from an older app version may not be readable, so wait for the new ones.
        lessonsReady.await()
        emitAll(combine(dao.lessons(), dao.lessonEdits(), dao.progress(), ::buildPaths))
    }

    private fun buildPaths(lessons: List<LessonRow>, edits: List<LessonEditRow>, progress: List<ProgressRow>): Map<Skill, List<PathStep>> {
        val editOf = edits.associateBy { it.lessonId }
        val progressOf = progress.associateBy { it.lessonId }
        return lessons
            .sortedBy { editOf[it.id]?.position ?: it.position }
            .map { lessonFromJson(editOf[it.id]?.json ?: it.json) }
            .groupBy { it.skill }
            .mapValues { (_, path) ->
                val furthest = path.indexOfLast { progressOf[it.id]?.let { saved -> saved.stars > 0 || saved.skipped } == true }
                path.mapIndexed { i, lesson ->
                    val saved = progressOf[lesson.id] ?: ProgressRow(lesson.id)
                    val step = PathStep(lesson, saved.stars, saved.bestPercent, saved.skipped, unlocked = false)
                    step.copy(unlocked = i <= furthest + 1)
                }
            }
    }

    suspend fun saveLesson(lesson: Lesson) {
        val edit = dao.lessonEdit(lesson.id) ?: LessonEditRow(lesson.id)
        dao.saveLessonEdits(listOf(edit.copy(json = lesson.toJson())))
    }

    /** Brings back the shipped lesson, but leaves it where the user moved it. */
    suspend fun restoreLesson(lessonId: String) {
        val edit = dao.lessonEdit(lessonId) ?: return
        dao.saveLessonEdits(listOf(edit.copy(json = null)))
    }

    val editedLessons: Flow<Set<String>> = dao.lessonEdits().map { rows -> rows.filter { it.json != null }.map { it.lessonId }.toSet() }

    /** Swaps a lesson with its neighbour on the path. */
    suspend fun moveLesson(lesson: Lesson, by: Int) {
        val path = paths.first().getValue(lesson.skill).map { it.lesson.id }
        val from = path.indexOf(lesson.id)
        val other = path.getOrNull(from + by) ?: return
        val shipped = dao.lessons().first().associate { it.id to it.position }
        val mine = dao.lessonEdit(lesson.id) ?: LessonEditRow(lesson.id)
        val theirs = dao.lessonEdit(other) ?: LessonEditRow(other)
        dao.saveLessonEdits(
            listOf(
                mine.copy(position = theirs.position ?: shipped[other]),
                theirs.copy(position = mine.position ?: shipped[lesson.id]),
            ),
        )
    }

    suspend fun startSession(name: String): Long = dao.startSession(SessionRow(lessonId = name, startedAt = now()))

    suspend fun saveAnswer(sessionId: Long, answer: Answer, responseMs: Long, sessionMs: Long) {
        val time = now()
        val skill = answer.question.skill.name
        val before = dao.masteryOf(skill, answer.item)?.toMastery() ?: Mastery()
        val after = before.after(answer.correct, time)
        dao.saveAnswer(
            AnswerRow(
                sessionId = sessionId,
                skill = skill,
                item = answer.item,
                midi = answer.question.prompt.root,
                yesNo = answer.question is Question.YesNo,
                given = answer.given,
                correct = answer.correct,
                responseMs = responseMs,
                answeredAt = time,
            ),
            MasteryRow(skill, answer.item, after.history, after.answers, after.lastPracticedAt),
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
    suspend fun skipTo(target: Lesson) = skip(target) { path, at -> path.take(at) }

    /** Marks everything up to and including [last] as skipped. */
    suspend fun skipThrough(last: Lesson) = skip(last) { path, at -> path.take(at + 1) }

    private suspend fun skip(lesson: Lesson, part: (List<PathStep>, Int) -> List<PathStep>) {
        val path = paths.first().getValue(lesson.skill)
        for (step in part(path, path.indexOfFirst { it.lesson.id == lesson.id }).filterNot { it.isDone }) {
            val saved = dao.progressOf(step.lesson.id) ?: ProgressRow(step.lesson.id)
            dao.saveProgress(saved.copy(skipped = true))
        }
    }

    private val mastery: Flow<Map<Skill, Map<String, Mastery>>> = dao.mastery().map { rows ->
        rows.groupBy { Skill.valueOf(it.skill) }
            .mapValues { (_, items) -> items.associate { it.item to it.toMastery() } }
    }

    /** Current score from 0 to 1 per item. */
    suspend fun scores(skill: Skill): Map<String, Double> {
        val time = now()
        return mastery.first()[skill].orEmpty().mapValues { it.value.score(time) }
    }

    suspend fun sessionProgress(): Map<Skill, SkillProgress> {
        val known = mastery.first()
        val skills = settings.first().skills
        return paths.first().filterKeys { it in skills }.mapValues { (skill, path) ->
            SkillProgress(
                done = path.filter { it.isDone }.map { it.lesson },
                next = path.firstOrNull { !it.isDone }?.lesson,
                mastery = known[skill].orEmpty(),
            )
        }
    }

    val stats: Flow<Stats> = combine(dao.totals(), dao.sessions(), mastery) { totals, sessions, known ->
        val time = now()
        val totalOf = totals.associateBy { it.skill }
        val today = dateOf(time)
        val perDay = sessions.groupBy { dateOf(it.startedAt) }.mapValues { (_, day) -> day.sumOf { it.durationMs } }
        val perWeek = perDay.entries.groupBy { it.key.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)) }
            .mapValues { (_, days) -> days.sumOf { it.value } }
        val lastDay = if (today in perDay) today else today.minusDays(1)
        Stats(
            skills = Skill.entries.associateWith { skill ->
                val total = totalOf[skill.name]
                SkillStats(
                    answers = total?.answers ?: 0,
                    correct = total?.correct ?: 0,
                    scores = known[skill].orEmpty().mapValues { it.value.score(time) },
                    itemCount = skill.items.size,
                )
            },
            week = (6L downTo 0L).map { today.minusDays(it) }.map { it to (perDay[it] ?: 0) },
            totalMs = perDay.values.sum(),
            bestDayMs = perDay.values.maxOrNull() ?: 0,
            bestWeekMs = perWeek.values.maxOrNull() ?: 0,
            streak = generateSequence(lastDay) { it.minusDays(1) }.takeWhile { it in perDay }.count(),
        )
    }

    private fun dateOf(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

    val settings: Flow<Settings> = dao.settings().map { rows ->
        val saved = rows.associate { it.name to it.value }
        val defaults = Settings()
        Settings(
            names = NoteNames(
                NoteNaming.entries.find { it.name == saved[NAMING] } ?: defaults.names.naming,
                Transposition.entries.find { it.name == saved[TRANSPOSITION] } ?: defaults.names.transposition,
            ),
            timbre = if (saved[INSTRUMENT] == RANDOM) null else Timbre.entries.find { it.name == saved[INSTRUMENT] } ?: defaults.timbre,
            referenceNote = saved[REFERENCE]?.toBoolean() ?: defaults.referenceNote,
            resetChord = saved[RESET_CHORD]?.toBoolean() ?: defaults.resetChord,
            hidden = saved[HIDDEN].orEmpty().split(',').mapNotNull { name -> Skill.entries.find { it.name == name } }.toSet(),
        )
    }

    suspend fun saveSettings(settings: Settings) = save(
        NAMING to settings.names.naming.name,
        TRANSPOSITION to settings.names.transposition.name,
        INSTRUMENT to (settings.timbre?.name ?: RANDOM),
        REFERENCE to settings.referenceNote.toString(),
        RESET_CHORD to settings.resetChord.toString(),
        HIDDEN to settings.hidden.joinToString(",") { it.name },
    )

    /** The last custom drill of a trainer. */
    suspend fun customDrill(skill: Skill): Lesson? = dao.setting(CUSTOM + skill.name)?.let(::lessonFromJson)

    suspend fun saveCustomDrill(lesson: Lesson) = save(CUSTOM + lesson.skill.name to lesson.toJson())

    /** Someone with saved progress has seen the app before, whatever version it was. */
    suspend fun needsWelcome(): Boolean = dao.setting(WELCOMED) == null && dao.totals().first().isEmpty()

    suspend fun saveWelcomed() = save(WELCOMED to "true")

    private suspend fun save(vararg values: Pair<String, String>) =
        dao.saveSettings(values.map { (name, value) -> SettingRow(name, value) })

    private fun MasteryRow.toMastery() = Mastery(history, answers, lastPracticedAt)

    private companion object {
        const val LESSONS_VERSION = "lessons_version"
        const val NAMING = "note_naming"
        const val TRANSPOSITION = "transposition"
        const val INSTRUMENT = "instrument"
        const val RANDOM = "RANDOM"
        const val REFERENCE = "reference_note"
        const val RESET_CHORD = "reset_chord"
        const val HIDDEN = "hidden_skills"
        const val CUSTOM = "custom_drill_"
        const val WELCOMED = "welcomed"
    }
}
