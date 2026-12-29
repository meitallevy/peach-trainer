package com.peachtrainer.app.music

import com.peachtrainer.app.sound.NoteEvent
import kotlin.math.abs
import kotlinx.serialization.Serializable

/** A note as it is written: C♯ and D♭ are two different ones. [step] counts white keys, with 28 for middle C. */
data class Written(val step: Int, val alter: Int = 0) {
    val letter: Int get() = Math.floorMod(step, 7)

    val midi: Int get() = 12 * (Math.floorDiv(step, 7) + 1) + WHITE_KEYS[letter] + alter

    /** The note [degrees] letters and [semitones] half steps higher, or lower if negative. */
    fun up(degrees: Int, semitones: Int): Written {
        val natural = Written(step + degrees)
        return natural.copy(alter = midi + semitones - natural.midi)
    }

    companion object {
        val MIDDLE_C = Written(28)
        private val WHITE_KEYS = listOf(0, 2, 4, 5, 7, 9, 11)
    }
}

/** [bottomLine] is the note on the lowest of the five lines. */
@Serializable
enum class Clef(val label: String, val bottomLine: Int) {
    TREBLE("Treble", 30),
    BASS("Bass", 18);

    val topLine: Int get() = bottomLine + 8

    /** The lowest note that music examples start on. */
    val lowestStart: Int get() = bottomLine - 2
}

/** What a question shows, for the trainers that are about seeing and not hearing. */
sealed interface Picture {
    /** A dot on the guitar neck. String 1 is the thinnest. */
    data class Fret(val string: Int, val fret: Int) : Picture

    /** A chord diagram, from the thickest string to the thinnest. [MUTED] strings aren't played. */
    data class Shape(val frets: List<Int>, val barre: Int? = null) : Picture

    /** Notes on a staff, from left to right. The notes of one group stand on top of each other. */
    data class Staff(val clef: Clef, val groups: List<List<Written>>, val fifths: Int = 0) : Picture

    /** The same as letters. [direction] is for two notes, where it matters which one is higher. */
    data class Letters(val notes: List<Written>, val direction: Play? = null) : Picture

    data class Words(val text: String) : Picture
}

const val MUTED = -1

/** The open strings, by their number. */
fun openString(string: Int): Int = OPEN_STRINGS[string - 1]

private val OPEN_STRINGS = listOf(64, 59, 55, 50, 45, 40)

/** The lowest fret from [from] on where the note is on this string. */
fun fretOf(pitchClass: Int, string: Int, from: Int = 0): Int = from + pitchClass(pitchClass - openString(string) - from)

/** A note on the neck. The prompt's root is the lowest fret that counts. */
data class FretNoteItem(val pitchClass: Int) : Item {
    override val id = pitchClass.toString()

    override fun name(names: NoteNames) = names.concert[pitchClass]

    override fun phrase(names: NoteNames) = name(names)

    private fun fret(prompt: Prompt) = fretOf(pitchClass, prompt.string, prompt.root)

    override fun sound(prompt: Prompt) = listOf(NoteEvent(openString(prompt.string) + fret(prompt), 0, 1500))

    override fun picture(prompt: Prompt) = Picture.Fret(prompt.string, fret(prompt))
}

/** A chord near the end of the neck, such as Am. [frets] go from the thickest string to the thinnest. */
data class ShapeItem(val root: Int, val suffix: String, val frets: List<Int>) : Item {
    override val id = NoteNaming.SHARPS.notes[root] + suffix

    override fun name(names: NoteNames) = names.concert[root] + suffix

    override fun phrase(names: NoteNames) = name(names)

    override fun sound(prompt: Prompt) = strum(frets)

    override fun picture(prompt: Prompt) = Picture.Shape(frets)
}

/** A chord that can be moved along the neck, with its root on string 6 or 5 as the prompt says. */
data class BarreItem(val root: Int, val suffix: String) : Item {
    override val id = NoteNaming.SHARPS.notes[root].replace('♯', '#') + suffix

    /** Guitarists play in C♯ minor and G♯ minor, hardly ever in D♭ minor and A♭ minor. */
    override fun name(names: NoteNames) = suffix.let {
        val sharp = if (it.startsWith("m")) SHARP_MINORS[root] else null
        (sharp?.let(names::spell) ?: names.concert[root]) + it
    }

    override fun phrase(names: NoteNames) = name(names)

    fun barre(prompt: Prompt): Int = fretOf(root, prompt.string, from = 1)

    private fun frets(prompt: Prompt): List<Int> =
        MOVABLE.getValue(prompt.string).getValue(suffix).map { if (it == MUTED) MUTED else it + barre(prompt) }

    override fun sound(prompt: Prompt) = strum(frets(prompt))

    override fun picture(prompt: Prompt) = Picture.Shape(frets(prompt), barre(prompt))

    private companion object {
        val SHARP_MINORS = mapOf(1 to Written(0, 1), 8 to Written(4, 1))

        /** By the string of the root: the open E and A shapes. */
        val MOVABLE = mapOf(
            6 to mapOf(
                "" to listOf(0, 2, 2, 1, 0, 0),
                "m" to listOf(0, 2, 2, 0, 0, 0),
                "7" to listOf(0, 2, 0, 1, 0, 0),
                "m7" to listOf(0, 2, 0, 0, 0, 0),
            ),
            5 to mapOf(
                "" to listOf(MUTED, 0, 2, 2, 2, 0),
                "m" to listOf(MUTED, 0, 2, 2, 1, 0),
                "7" to listOf(MUTED, 0, 2, 0, 2, 0),
                "m7" to listOf(MUTED, 0, 2, 0, 1, 0),
            ),
        )
    }
}

private fun strum(frets: List<Int>): List<NoteEvent> = frets
    .mapIndexedNotNull { i, fret -> if (fret == MUTED) null else openString(6 - i) + fret }
    .mapIndexed { i, midi -> NoteEvent(midi, i * STRUM_MS, 1900 - i * STRUM_MS) }

private const val STRUM_MS = 35

private fun written(prompt: Prompt, notes: List<Written>, stacked: Boolean, direction: Play? = null): Picture? = when {
    // Double sharps and flats are left out.
    notes.any { it.alter !in -1..1 } -> null
    prompt.letters -> Picture.Letters(notes, direction)
    stacked -> Picture.Staff(prompt.clef, listOf(notes))
    else -> Picture.Staff(prompt.clef, notes.map(::listOf))
}

/** One written note. It appears at its first place from the prompt's start upwards. */
data class WrittenNoteItem(val letter: Int, val alter: Int) : Item {
    override val id = "CDEFGAB"[letter] + accidental(alter).replace('♯', '#').replace('♭', 'b')

    override val look get() = alter

    override fun name(names: NoteNames) = names.spell(Written(letter, alter))

    override fun phrase(names: NoteNames) = name(names)

    private fun note(prompt: Prompt) = Written(prompt.start.step + Math.floorMod(letter - prompt.start.step, 7), alter)

    override fun sound(prompt: Prompt): List<NoteEvent> {
        val midi = note(prompt).midi
        return listOf(NoteEvent(if (midi < LOWEST_SOUND) midi + 12 else midi, 0, 1500))
    }

    override fun picture(prompt: Prompt) = written(prompt, listOf(note(prompt)), stacked = false)

    private companion object {
        const val LOWEST_SOUND = 41
    }
}

/** [degrees] is how many letters apart the notes are, so an augmented 4th isn't a diminished 5th. */
data class WrittenIntervalItem(override val id: String, val label: String, val degrees: Int, val semitones: Int) : Item {
    private val heard = IntervalItem(semitones, label)

    override fun name(names: NoteNames) = label

    override fun phrase(names: NoteNames) = heard.phrase(names)

    override fun sound(prompt: Prompt) = heard.sound(prompt)

    override fun picture(prompt: Prompt): Picture? {
        val sign = if (prompt.play == Play.DOWN) -1 else 1
        val notes = listOf(prompt.start, prompt.start.up(sign * degrees, sign * semitones))
        return written(prompt, notes, stacked = prompt.play == Play.TOGETHER, prompt.play)
    }
}

data class WrittenChordItem(val chord: ChordItem, val degrees: List<Int>) : Item {
    override val id get() = chord.id

    /** Triads and 7th chords differ in their number of notes. */
    override val look get() = degrees.size

    override fun name(names: NoteNames) = chord.name(names)

    override fun phrase(names: NoteNames) = chord.phrase(names)

    override fun sound(prompt: Prompt) = chord.sound(prompt.copy(play = Play.TOGETHER))

    fun notes(prompt: Prompt): List<Written> {
        val notes = chord.steps.zip(degrees)
            .mapIndexed { i, (semitones, degree) -> if (i < prompt.inversion) prompt.start.up(degree + 7, semitones + 12) else prompt.start.up(degree, semitones) }
            .sortedBy { it.step }
        // An inverted chord may climb too far above the staff.
        val isHigh = notes.last().step > prompt.clef.topLine + 3
        return if (isHigh) notes.map { it.copy(step = it.step - 7) } else notes
    }

    override fun picture(prompt: Prompt) = written(prompt, notes(prompt), stacked = true)
}

data class WrittenScaleItem(val scale: ScaleItem, val degrees: List<Int>) : Item {
    override val id get() = scale.id

    /** Pentatonic and blues scales are shorter. */
    override val look get() = degrees.size == 7

    override fun name(names: NoteNames) = scale.name(names)

    override fun phrase(names: NoteNames) = scale.phrase(names)

    override fun sound(prompt: Prompt) = scale.sound(prompt)

    override fun picture(prompt: Prompt): Picture? {
        val notes = scale.steps.zip(degrees).map { (semitones, degree) -> prompt.start.up(degree, semitones) } + prompt.start.up(7, 12)
        return written(prompt, notes, stacked = false)
    }
}

/** [fifths] counts the sharps of the key signature, or the flats if negative. */
data class KeyItem(val fifths: Int, val minor: Boolean) : Item {
    /** On the circle of fifths, a minor key's own note is three places after that of its relative major. */
    val tonic: Written = run {
        val place = fifths + 1 + (if (minor) 3 else 0)
        Written("FCGDAEB"[Math.floorMod(place, 7)].let("CDEFGAB"::indexOf), Math.floorDiv(place, 7))
    }

    override val id = "CDEFGAB"[tonic.letter] + accidental(tonic.alter).replace('♯', '#').replace('♭', 'b') + if (minor) "m" else ""

    /** Sharps, flats or neither. */
    override val look get() = fifths.compareTo(0)

    override fun name(names: NoteNames) = names.spell(tonic) + if (minor) " minor" else " major"

    override fun phrase(names: NoteNames) = name(names)

    override fun sound(prompt: Prompt): List<NoteEvent> {
        val root = 52 + pitchClass(tonic.midi - 52)
        return listOf(0, if (minor) 3 else 4, 7).map { NoteEvent(root + it, 0, 1900) }
    }

    override fun picture(prompt: Prompt): Picture = when {
        !prompt.letters -> Picture.Staff(prompt.clef, emptyList(), fifths)
        fifths == 0 -> Picture.Words("No sharps or flats")
        else -> Picture.Words("${abs(fifths)} ${if (fifths > 0) "sharp" else "flat"}${if (abs(fifths) == 1) "" else "s"}")
    }
}

/** Something to find on the keys of a piano. The prompt's start is the given note or the root. */
sealed interface BuiltItem : Item {
    /** Everything it is made of, the start included. */
    fun notes(prompt: Prompt): List<Written>

    /** The notes to find. */
    fun wanted(prompt: Prompt): List<Written> = notes(prompt)
}

data class BuiltIntervalItem(val interval: WrittenIntervalItem) : BuiltItem {
    override val id get() = interval.id

    override fun name(names: NoteNames) = interval.name(names)

    /** "Diminished 5th" and not "tritone", because the spelling matters here. */
    override fun phrase(names: NoteNames) = withArticle(interval.label.lowercase())

    override fun sound(prompt: Prompt) = interval.sound(prompt)

    override fun notes(prompt: Prompt): List<Written> {
        val sign = if (prompt.play == Play.DOWN) -1 else 1
        return listOf(prompt.start, prompt.start.up(sign * interval.degrees, sign * interval.semitones))
    }

    override fun wanted(prompt: Prompt) = notes(prompt).drop(1)

    override fun picture(prompt: Prompt) = written(prompt.copy(letters = true), notes(prompt), stacked = false, prompt.play)
}

/** [suffix] is what follows the root in chord notation, such as m7 in Cm7. */
data class BuiltChordItem(val chord: ChordItem, val degrees: List<Int>, val suffix: String) : BuiltItem {
    override val id get() = chord.id

    override fun name(names: NoteNames) = chord.name(names)

    override fun phrase(names: NoteNames) = chord.phrase(names)

    fun symbol(root: Written, names: NoteNames) = names.spell(root) + suffix

    override fun sound(prompt: Prompt) = chord.sound(prompt.copy(play = Play.TOGETHER))

    override fun notes(prompt: Prompt) = chord.steps.zip(degrees) { semitones, degree -> prompt.start.up(degree, semitones) }

    /** On the keys a double flat is as easy as any other note, so here nothing is left out. */
    override fun picture(prompt: Prompt) = Picture.Letters(notes(prompt))
}

/** The keys to show for a question: at least an octave from the [start], and always from a C to an E or from an F to a B. */
fun keysAround(start: Written, play: Play): IntRange {
    val lowest = if (play == Play.DOWN) start.midi - 12 else start.midi
    return if (lowest >= Written.MIDDLE_C.midi) 60..76 else 53..71
}

val WRITTEN_NOTES: List<Item> = listOf(0, 1, -1).flatMap { alter ->
    // E♯, B♯, C♭ and F♭ are left for the scales that need them.
    (0..6).filterNot { alter == 1 && it in listOf(2, 6) || alter == -1 && it in listOf(0, 3) }.map { WrittenNoteItem(it, alter) }
}

val WRITTEN_INTERVALS: List<WrittenIntervalItem> = listOf(
    WrittenIntervalItem("m2", "Minor 2nd", 1, 1),
    WrittenIntervalItem("M2", "Major 2nd", 1, 2),
    WrittenIntervalItem("m3", "Minor 3rd", 2, 3),
    WrittenIntervalItem("M3", "Major 3rd", 2, 4),
    WrittenIntervalItem("P4", "Perfect 4th", 3, 5),
    WrittenIntervalItem("A4", "Augmented 4th", 3, 6),
    WrittenIntervalItem("d5", "Diminished 5th", 4, 6),
    WrittenIntervalItem("P5", "Perfect 5th", 4, 7),
    WrittenIntervalItem("m6", "Minor 6th", 5, 8),
    WrittenIntervalItem("M6", "Major 6th", 5, 9),
    WrittenIntervalItem("m7", "Minor 7th", 6, 10),
    WrittenIntervalItem("M7", "Major 7th", 6, 11),
    WrittenIntervalItem("P8", "Octave", 7, 12),
    WrittenIntervalItem("A2", "Augmented 2nd", 1, 3),
    WrittenIntervalItem("d4", "Diminished 4th", 3, 4),
    WrittenIntervalItem("A5", "Augmented 5th", 4, 8),
    WrittenIntervalItem("d7", "Diminished 7th", 6, 9),
)

val BUILT_INTERVALS: List<Item> = WRITTEN_INTERVALS.map(::BuiltIntervalItem)

/** [chords] and [scales] are the ones the ear trainers use. */
fun writtenChords(chords: List<ChordItem>): List<Item> {
    val degrees = mapOf(
        "major" to listOf(0, 2, 4), "minor" to listOf(0, 2, 4), "dim" to listOf(0, 2, 4), "aug" to listOf(0, 2, 4),
        "7" to listOf(0, 2, 4, 6), "maj7" to listOf(0, 2, 4, 6), "m7" to listOf(0, 2, 4, 6),
        "m7b5" to listOf(0, 2, 4, 6), "dim7" to listOf(0, 2, 4, 6),
        "sus4" to listOf(0, 3, 4), "sus2" to listOf(0, 1, 4),
    )
    return chords.filter { it.id in degrees }.map { WrittenChordItem(it, degrees.getValue(it.id)) }
}

fun builtChords(chords: List<ChordItem>): List<Item> {
    val triad = listOf(0, 2, 4)
    val seventh = listOf(0, 2, 4, 6)
    val ninth = listOf(0, 2, 4, 6, 8)
    val spelling = mapOf(
        "major" to (triad to ""), "minor" to (triad to "m"), "dim" to (triad to "dim"), "aug" to (triad to "aug"),
        "sus4" to (listOf(0, 3, 4) to "sus4"), "sus2" to (listOf(0, 1, 4) to "sus2"),
        "7" to (seventh to "7"), "maj7" to (seventh to "maj7"), "m7" to (seventh to "m7"),
        "m7b5" to (seventh to "m7♭5"), "dim7" to (seventh to "dim7"), "mM7" to (seventh to "m(maj7)"),
        "aug7" to (seventh to "aug7"), "7sus4" to (listOf(0, 3, 4, 6) to "7sus4"),
        "6" to (listOf(0, 2, 4, 5) to "6"), "m6" to (listOf(0, 2, 4, 5) to "m6"), "add9" to (listOf(0, 2, 4, 8) to "add9"),
        "9" to (ninth to "9"), "maj9" to (ninth to "maj9"), "m9" to (ninth to "m9"), "7b9" to (ninth to "7♭9"),
    )
    return chords.map { chord -> spelling.getValue(chord.id).let { (degrees, suffix) -> BuiltChordItem(chord, degrees, suffix) } }
}

fun writtenScales(scales: List<ScaleItem>): List<Item> {
    val gapped = mapOf(
        "major-pentatonic" to listOf(0, 1, 2, 4, 5),
        "minor-pentatonic" to listOf(0, 2, 3, 4, 6),
        "blues" to listOf(0, 2, 3, 4, 4, 6),
    )
    val sevenNotes = listOf("major", "minor", "harmonic", "melodic", "dorian", "phrygian", "lydian", "mixolydian", "locrian")
    return scales.filter { it.id in sevenNotes || it.id in gapped }.map { WrittenScaleItem(it, gapped[it.id] ?: (0..6).toList()) }
}

/** From no sharps or flats outwards, first the major keys. */
val KEYS: List<Item> = listOf(false, true).flatMap { minor ->
    listOf(0, 1, -1, 2, -2, 3, -3, 4, -4, 5, -5, 6, -6, 7, -7).map { KeyItem(it, minor) }
}

private fun shape(id: String, frets: String): Item {
    val root = NoteNaming.SHARPS.notes.indexOf(id.take(1))
    return ShapeItem(root, id.drop(1), frets.map { if (it == 'x') MUTED else it.digitToInt() })
}

val SHAPES: List<Item> = listOf(
    shape("E", "022100"), shape("Em", "022000"),
    shape("A", "x02220"), shape("Am", "x02210"),
    shape("D", "xx0232"), shape("Dm", "xx0231"),
    shape("C", "x32010"), shape("G", "320003"), shape("F", "xx3211"),
    shape("E7", "020100"), shape("A7", "x02020"), shape("D7", "xx0212"),
    shape("G7", "320001"), shape("C7", "x32310"), shape("B7", "x21202"),
    shape("Em7", "020000"), shape("Am7", "x02010"), shape("Dm7", "xx0211"), shape("Bm7", "x20202"),
    shape("Cmaj7", "x32000"), shape("Fmaj7", "xx3210"), shape("Gmaj7", "320002"),
    shape("Amaj7", "x02120"), shape("Dmaj7", "xx0222"), shape("Emaj7", "021100"),
    shape("Asus2", "x02200"), shape("Asus4", "x02230"),
    shape("Dsus2", "xx0230"), shape("Dsus4", "xx0233"), shape("Esus4", "022200"),
    shape("Cadd9", "x32030"),
    shape("G6", "320000"), shape("A6", "x02222"), shape("D6", "xx0202"),
    shape("E5", "022xxx"), shape("A5", "x022xx"), shape("D5", "xx023x"),
    shape("Caug", "x32110"), shape("Ddim7", "xx0101"),
)

val BARRE_CHORDS: List<Item> = listOf("", "m", "7", "m7").flatMap { suffix -> (0..11).map { BarreItem(it, suffix) } }

fun accidental(alter: Int): String = when {
    alter > 0 -> "♯".repeat(alter)
    else -> "♭".repeat(-alter)
}
