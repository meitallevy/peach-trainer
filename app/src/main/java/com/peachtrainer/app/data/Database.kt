package com.peachtrainer.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A lesson as shipped with the app, refreshed when the app is updated. */
@Entity(tableName = "lessons")
data class LessonRow(@PrimaryKey val id: String, val position: Int, val json: String)

@Entity(tableName = "lesson_progress")
data class ProgressRow(
    @PrimaryKey val lessonId: String,
    val stars: Int = 0,
    val bestPercent: Int = 0,
    /** Opened by passing the quick check instead of the lesson. */
    val skipped: Boolean = false,
)

@Entity(tableName = "sessions")
data class SessionRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lessonId: String,
    val startedAt: Long,
    val durationMs: Long = 0,
)

@Entity(tableName = "answers")
data class AnswerRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val skill: String,
    /** The sound the question was about, such as "0" for C. */
    val item: String,
    val midi: Int,
    val yesNo: Boolean,
    val given: String?,
    val correct: Boolean,
    val responseMs: Long,
    val answeredAt: Long,
)

@Entity(tableName = "mastery", primaryKeys = ["skill", "item"])
data class MasteryRow(
    val skill: String,
    val item: String,
    val history: Int,
    val answers: Int,
    val lastPracticedAt: Long,
)

@Entity(tableName = "settings")
data class SettingRow(@PrimaryKey val name: String, val value: String)

data class Totals(val answers: Int, val correct: Int)

@Dao
abstract class PeachDao {
    @Query("SELECT * FROM lessons ORDER BY position")
    abstract fun lessons(): Flow<List<LessonRow>>

    @Query("DELETE FROM lessons")
    protected abstract suspend fun clearLessons()

    @Insert
    protected abstract suspend fun insertLessons(rows: List<LessonRow>)

    @Transaction
    open suspend fun replaceLessons(rows: List<LessonRow>) {
        clearLessons()
        insertLessons(rows)
    }

    @Query("SELECT * FROM lesson_progress")
    abstract fun progress(): Flow<List<ProgressRow>>

    @Query("SELECT * FROM lesson_progress WHERE lessonId = :lessonId")
    abstract suspend fun progressOf(lessonId: String): ProgressRow?

    @Upsert
    abstract suspend fun saveProgress(row: ProgressRow)

    @Insert
    abstract suspend fun startSession(row: SessionRow): Long

    @Query("UPDATE sessions SET durationMs = :durationMs WHERE id = :id")
    abstract suspend fun setSessionDuration(id: Long, durationMs: Long)

    @Insert
    protected abstract suspend fun insertAnswer(row: AnswerRow)

    @Upsert
    protected abstract suspend fun saveMastery(row: MasteryRow)

    @Transaction
    open suspend fun saveAnswer(answer: AnswerRow, mastery: MasteryRow, durationMs: Long) {
        insertAnswer(answer)
        saveMastery(mastery)
        setSessionDuration(answer.sessionId, durationMs)
    }

    @Query("SELECT * FROM mastery WHERE skill = :skill")
    abstract fun mastery(skill: String): Flow<List<MasteryRow>>

    @Query("SELECT COUNT(*) AS answers, COALESCE(SUM(correct), 0) AS correct FROM answers")
    abstract fun totals(): Flow<Totals>

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM sessions")
    abstract fun practiceMs(): Flow<Long>

    @Query("SELECT * FROM settings")
    abstract fun settings(): Flow<List<SettingRow>>

    @Query("SELECT value FROM settings WHERE name = :name")
    abstract suspend fun setting(name: String): String?

    @Upsert
    abstract suspend fun saveSetting(row: SettingRow)
}

@Database(
    entities = [
        LessonRow::class, ProgressRow::class, SessionRow::class,
        AnswerRow::class, MasteryRow::class, SettingRow::class,
    ],
    version = 1,
)
abstract class PeachDatabase : RoomDatabase() {
    abstract fun dao(): PeachDao

    companion object {
        /** Lives in /data/data/com.peachtrainer.app/databases/. */
        const val FILE_NAME = "peach.db"
    }
}
