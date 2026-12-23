package com.peachtrainer.app.lessons

import com.peachtrainer.app.music.Octave
import com.peachtrainer.app.sound.NoteEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class Skill { NOTES }

/**
 * One step on the path. Notes are pitch classes (0 is C, 11 is B).
 * The lessons themselves are in assets/lessons, so they can be changed without touching code.
 */
@Serializable
data class Lesson(
    val id: String,
    val skill: Skill,
    val title: String,
    /** One or two words for how the sound feels. */
    val mood: String = "",
    val explanation: String,
    val tunes: List<Tune> = emptyList(),
    /** The notes this lesson introduces. Empty for a checkpoint. */
    val newNotes: List<Int> = emptyList(),
    /** Every note that can be asked, new ones included. */
    val notes: List<Int>,
    val octaves: List<Octave> = listOf(Octave.MIDDLE),
    /** How many of the drill's first questions are "Is this C?". */
    val yesNoQuestions: Int = 6,
    val questions: Int = 20,
    val passPercent: Int = 80,
    /** Whether the reference C may play first, if it is on in settings. */
    val reference: Boolean = true,
) {
    val isCheckpoint: Boolean get() = newNotes.isEmpty()
}

/** A short public-domain melody containing [note], as "midi:beats" pairs. */
@Serializable
data class Tune(val name: String, val note: Int, val melody: List<String>, val beatMs: Int = 480) {
    fun notes(): List<Int> = melody.map { it.substringBefore(':').toInt() }

    fun events(): List<NoteEvent> {
        var at = 0
        return melody.map { entry ->
            val (midi, beats) = entry.split(':')
            val length = (beats.toDouble() * beatMs).toInt()
            NoteEvent(midi.toInt(), at, length).also { at += length }
        }
    }
}

private val json = Json { ignoreUnknownKeys = true }

fun parseLessons(text: String): List<Lesson> = json.decodeFromString(text)

fun Lesson.toJson(): String = json.encodeToString(Lesson.serializer(), this)

fun lessonFromJson(text: String): Lesson = json.decodeFromString(text)
