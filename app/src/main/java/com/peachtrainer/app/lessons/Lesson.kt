package com.peachtrainer.app.lessons

import com.peachtrainer.app.music.Item
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.Octave
import com.peachtrainer.app.music.Play
import com.peachtrainer.app.music.Prompt
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.pitchClass
import com.peachtrainer.app.sound.NoteEvent
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One step on a path. The lessons themselves are in assets/lessons, so they can be changed
 * without touching code. Items are named by the ids in Items.kt; a note's id is its number, 0 for C.
 */
@Serializable
data class Lesson(
    val id: String,
    val skill: Skill,
    /** Empty means "the names of the new items", which follows the user's note naming. */
    val title: String = "",
    /** A few words for how the sound feels. */
    val mood: String = "",
    val explanation: String = "",
    val tunes: List<Tune> = emptyList(),
    /** What this lesson introduces. Empty when it only practises. */
    val newItems: List<String> = emptyList(),
    /** Everything that can be asked, new items included. */
    val items: List<String>,
    /** For notes: where they are played. */
    val octaves: List<Octave> = listOf(Octave.MIDDLE),
    /** For everything else: upwards, downwards or together. */
    val play: List<Play> = listOf(Play.UP),
    /** For chords: 0 is root position. */
    val inversions: List<Int> = listOf(0),
    /** For chords: spread over more than an octave. */
    val open: Boolean = false,
    /** How many of the drill's first questions are "Is this …?". */
    val yesNoQuestions: Int = 6,
    val questions: Int = 20,
    val passPercent: Int = 80,
    /** For notes: whether the reference C may play first, if it is on in settings. */
    val reference: Boolean = true,
    /** Closes a part of the path. The placement test asks questions from the checkpoints. */
    val checkpoint: Boolean = false,
) {
    fun displayTitle(names: NoteNames): String =
        title.ifEmpty { newItems.joinToString(" and ") { skill.item(it).name(names) } }

    fun prompt(random: Random): Prompt {
        val play = play.random(random)
        val root = when (skill) {
            Skill.NOTES -> octaves.random(random).lowestMidi
            Skill.INTERVALS -> if (play == Play.DOWN) (64..79).random(random) else (52..67).random(random)
            Skill.CHORDS -> (52..63).random(random)
            Skill.SCALES -> (55..66).random(random)
            Skill.PROGRESSIONS -> (48..59).random(random)
        }
        return Prompt(root, play, inversions.random(random), open)
    }
}

/** A short public-domain melody in which [item] can be heard, as "midi:beats" pairs. */
@Serializable
data class Tune(
    val name: String,
    val item: String,
    val melody: List<String>,
    val beatMs: Int = 480,
    /** Which melody notes form the interval, counted from 0. Notes are found by themselves. */
    val marked: List<Int> = emptyList(),
) {
    fun notes(): List<Int> = melody.map { it.substringBefore(':').toInt() }

    fun markedNotes(skill: Skill): Set<Int> = when (skill) {
        Skill.NOTES -> notes().indices.filter { pitchClass(notes()[it]).toString() == item }.toSet()
        else -> marked.toSet()
    }

    fun events(): List<NoteEvent> {
        var at = 0
        return melody.map { entry ->
            val (midi, beats) = entry.split(':')
            val length = (beats.toDouble() * beatMs).toInt()
            NoteEvent(midi.toInt(), at, length).also { at += length }
        }
    }

    /** The melody as people write it, such as "C4:1 D#4:0.5". */
    fun melodyText(): String = melody.joinToString(" ") { entry ->
        val (midi, beats) = entry.split(':')
        "${KEY_NAMES[pitchClass(midi.toInt())]}${midi.toInt() / 12 - 1}:$beats"
    }

    companion object {
        private val KEY_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        private val ENTRY = Regex("""([A-Ga-g])([#b]?)(\d):(\d+(?:\.\d+)?)""")

        /** Reads what [melodyText] writes. Null if any part can't be understood or played. */
        fun parseMelody(text: String): List<String>? = text.trim().split(Regex("""\s+""")).map { part ->
            val (key, accidental, octave, beats) = ENTRY.matchEntire(part)?.destructured ?: return null
            val shift = when (accidental) {
                "#" -> 1
                "b" -> -1
                else -> 0
            }
            val midi = 12 * (octave.toInt() + 1) + KEY_NAMES.indexOf(key.uppercase()) + shift
            if (midi !in 36..96 || beats.toDouble() !in 0.1..16.0) return null
            "$midi:$beats"
        }
    }
}

/** What to play in a lesson so the user can meet [item]. */
fun Lesson.introduce(item: Item): List<NoteEvent> {
    if (skill == Skill.NOTES) {
        // The same note in each of the lesson's octaves, from low to high.
        return octaves.sorted().flatMapIndexed { i, octave ->
            item.sound(Prompt(octave.lowestMidi)).map { it.copy(startMs = i * 900, lengthMs = if (i == octaves.lastIndex) 1500 else 900) }
        }
    }
    val root = when (skill) {
        Skill.INTERVALS -> if (play.first() == Play.DOWN) 72 else 60
        else -> 60
    }
    return item.sound(Prompt(root, play.first(), inversions.first(), open))
}

private val json = Json { ignoreUnknownKeys = true }

fun parseLessons(text: String): List<Lesson> = json.decodeFromString(text)

fun Lesson.toJson(): String = json.encodeToString(Lesson.serializer(), this)

fun lessonFromJson(text: String): Lesson = json.decodeFromString(text)
