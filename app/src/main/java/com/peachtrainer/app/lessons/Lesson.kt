package com.peachtrainer.app.lessons

import com.peachtrainer.app.music.BarreItem
import com.peachtrainer.app.music.BuiltItem
import com.peachtrainer.app.music.Clef
import com.peachtrainer.app.music.Item
import com.peachtrainer.app.music.KeyItem
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.Octave
import com.peachtrainer.app.music.Play
import com.peachtrainer.app.music.Prompt
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.Written
import com.peachtrainer.app.music.WrittenNoteItem
import com.peachtrainer.app.music.fretOf
import com.peachtrainer.app.music.pitchClass
import com.peachtrainer.app.sound.NoteEvent
import kotlin.math.abs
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
    /** For the trainers without sound: name what is shown, or find what is named. */
    val ask: List<Ask> = listOf(Ask.NAME),
    /** For the guitar: which strings, from 1 for the thinnest. For barre chords, the strings of the root. */
    val strings: List<Int> = listOf(6, 5, 4, 3, 2, 1),
    val lowestFret: Int = 0,
    val highestFret: Int = 12,
    val clefs: List<Clef> = listOf(Clef.TREBLE),
    /** For written notes: how many extra lines above and below the staff. */
    val extraLines: Int = 0,
    /** For the other written music: as note names, on a staff or both. */
    val writing: List<Writing> = listOf(Writing.STAFF),
    /** For the other written music: whether it may start on a black key. */
    val blackRoots: Boolean = false,
    /** For building on the piano: whether the white keys show their names. */
    val keyNames: Boolean = false,
    /** Closes a part of the path. The placement test asks questions from the checkpoints. */
    val checkpoint: Boolean = false,
) {
    fun displayTitle(names: NoteNames): String =
        title.ifEmpty { newItems.joinToString(" and ") { skill.item(it).name(names) } }

    /** Whether [item] can be asked. A few frets of one string don't hold every note. */
    fun reaches(item: String): Boolean = skill != Skill.FRETBOARD || stringsWith(item.toInt()).isNotEmpty()

    /** What can be asked. An edited lesson may name more than its frets hold. */
    val asked: List<String> get() = items.filter(::reaches).ifEmpty { items }

    /**
     * The possible answers when [item] is right. A major and a minor key may look the same, so they aren't mixed.
     * If the lesson mixes written notes with and without signs, at least [alike] of them have the same sign as
     * the right one, even if the trainer has to lend some. Otherwise the sign alone would give the answer away.
     */
    fun choices(item: String, alike: Int = 3): List<Item> {
        val all = skill.items.filter { it.id in asked }
        val right = skill.item(item)
        if (right is KeyItem) return all.filter { (it as KeyItem).minor == right.minor }
        if (skill != Skill.READING || all.all { it.look == right.look }) return all
        val missing = alike - all.count { it.look == right.look }
        val lent = skill.items.filter { it.look == right.look && it !in all }.take(missing.coerceAtLeast(0))
        return skill.items.filter { it in all || it in lent }
    }

    private fun stringsWith(pitchClass: Int) = strings.filter { fretOf(pitchClass, it, lowestFret) <= highestFret }

    /** How to ask about [item]. Without [random] it is the simplest way, for showing it in the lesson. */
    fun prompt(random: Random?, item: String): Prompt {
        if (!skill.isSeen) return prompt(random ?: Random(0))
        fun <T> List<T>.pick(): T = if (random == null) first() else random(random)
        val clef = clefs.pick()
        val base = Prompt(60, clef = clef)
        return when (skill) {
            Skill.FRETBOARD -> {
                val string = stringsWith(item.toInt()).ifEmpty { strings }.pick()
                // The whole neck has the open note a second time at fret 12.
                val isTwice = fretOf(item.toInt(), string, lowestFret + 1) <= highestFret
                base.copy(root = if (isTwice) listOf(lowestFret, lowestFret + 1).pick() else lowestFret, string = string)
            }
            Skill.BARRE -> {
                val chord = skill.item(item) as BarreItem
                val roots = strings.filter { it in BARRE_ROOTS }.ifEmpty { BARRE_ROOTS }
                // High up the neck these are hardly used, if there is a choice.
                base.copy(string = roots.filter { chord.barre(Prompt(0, string = it)) <= HIGHEST_BARRE }.ifEmpty { roots }.pick())
            }
            Skill.READING -> {
                val low = clef.bottomLine - 1 - 2 * extraLines
                val high = clef.topLine + 1 + 2 * extraLines
                val letter = (skill.item(item) as WrittenNoteItem).letter
                val place = (low..high).filter { Math.floorMod(it, 7) == letter }.pick()
                base.copy(start = Written((maxOf(low, place - 6)..minOf(place, high - 6)).toList().pick()))
            }
            Skill.WRITTEN_INTERVALS, Skill.WRITTEN_CHORDS, Skill.WRITTEN_SCALES -> {
                val play = if (skill == Skill.WRITTEN_INTERVALS) play.pick() else Play.UP
                val shape = base.copy(play = play, inversion = inversions.pick(), letters = writing.pick() == Writing.LETTERS)
                val lowest = clef.lowestStart + if (play == Play.DOWN) 7 else 0
                val starts = (lowest..lowest + 6).flatMap { step -> (if (blackRoots) listOf(0, 1, -1) else listOf(0)).map { Written(step, it) } }
                    // No C♭ or E♯: they only make it harder to read.
                    .filter { it.alter == 0 || pitchClass(it.midi) in BLACK_KEYS }
                    .filter { skill.item(item).picture(shape.copy(start = it)) != null }
                val start = starts.pick()
                val lowestRoot = if (skill == Skill.WRITTEN_SCALES) 55 else if (play == Play.DOWN) 64 else 52
                shape.copy(root = lowestRoot + pitchClass(start.midi - lowestRoot), start = start)
            }
            Skill.BUILD_INTERVALS, Skill.BUILD_CHORDS -> {
                val built = skill.item(item) as BuiltItem
                val play = if (skill == Skill.BUILD_INTERVALS) play.pick() else Play.UP
                val start = buildStarts(built, base.copy(play = play)).pick()
                base.copy(root = start.midi, play = play, start = start)
            }
            Skill.KEYS -> base.copy(letters = writing.pick() == Writing.LETTERS)
            else -> base
        }
    }

    /** The notes [built] can start from, placed so that the whole octave fits on the keys that are shown. */
    private fun buildStarts(built: BuiltItem, prompt: Prompt): List<Written> {
        val white = (28..34).map { Written(it) }
        val black = if (!blackRoots) emptyList() else {
            (28..34).flatMap { step -> listOf(1, -1).map { Written(step, it) } }
                .filter { pitchClass(it.midi) in BLACK_KEYS }
                .groupBy { it.midi }.values
                // Of C♯ and D♭, the one that is easier to write: C♯ minor, but D♭ major.
                .flatMap { twins ->
                    val signs = twins.associateWith { twin -> built.notes(prompt.copy(start = twin)).sumOf { abs(it.alter) } }
                    twins.filter { signs[it] == signs.values.min() }
                }
        }
        return (white + black)
            .filter { built.picture(prompt.copy(start = it)) != null }
            .map { if (it.midi > 64) it.copy(step = it.step - 7) else it }
            .map { if (prompt.play == Play.DOWN) it.copy(step = it.step + 7) else it }
    }

    private fun prompt(random: Random): Prompt {
        val play = play.random(random)
        val root = when (skill) {
            Skill.NOTES -> octaves.random(random).lowestMidi
            Skill.INTERVALS -> if (play == Play.DOWN) (64..79).random(random) else (52..67).random(random)
            Skill.CHORDS -> (52..63).random(random)
            Skill.SCALES -> (55..66).random(random)
            else -> (48..59).random(random)
        }
        return Prompt(root, play, inversions.random(random), open)
    }
}

private val BARRE_ROOTS = listOf(6, 5)
private const val HIGHEST_BARRE = 9
private val BLACK_KEYS = listOf(1, 3, 6, 8, 10)

@Serializable
enum class Ask { NAME, FIND }

@Serializable
enum class Writing(val label: String) {
    LETTERS("Note names"),
    STAFF("Staff"),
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
    if (skill.isSeen) return item.sound(prompt(null, item.id))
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
