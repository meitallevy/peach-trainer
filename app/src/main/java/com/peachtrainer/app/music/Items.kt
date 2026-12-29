package com.peachtrainer.app.music

import com.peachtrainer.app.sound.NoteEvent
import kotlinx.serialization.Serializable

/** The trainers come in three families. Only the first is about hearing. */
enum class Family(val label: String) {
    EAR("Ear"),
    GUITAR("Guitar"),
    THEORY("Theory");

    val skills: List<Skill> get() = Skill.entries.filter { it.family == this }
}

enum class Skill(val label: String, val question: String, val family: Family = Family.EAR) {
    NOTES("Notes", "Which note is this?"),
    INTERVALS("Intervals", "Which interval is this?"),
    CHORDS("Chords", "What chord is this?"),
    SCALES("Scales", "Which scale is this?"),
    PROGRESSIONS("Progressions", "Which progression is this?"),
    FRETBOARD("Fretboard", "Which note is this?", Family.GUITAR),
    SHAPES("Chord shapes", "Which chord is this?", Family.GUITAR),
    BARRE("Barre chords", "Which chord is this?", Family.GUITAR),
    READING("Reading notes", "Which note is this?", Family.THEORY),
    WRITTEN_INTERVALS("Written intervals", "Which interval is this?", Family.THEORY),
    BUILD_INTERVALS("Building intervals", "Which key is it?", Family.THEORY),
    WRITTEN_CHORDS("Written chords", "What chord is this?", Family.THEORY),
    BUILD_CHORDS("Building chords", "Which keys are in it?", Family.THEORY),
    WRITTEN_SCALES("Written scales", "Which scale is this?", Family.THEORY),
    KEYS("Keys", "Which key is this?", Family.THEORY);

    /** Whether questions are shown instead of played. */
    val isSeen: Boolean get() = family != Family.EAR

    /** Whether the answer is given on the keys of a piano. */
    val isBuilt: Boolean get() = this == BUILD_INTERVALS || this == BUILD_CHORDS

    /** Everything this trainer can ask, in teaching order. */
    val items: List<Item> get() = ITEMS.getValue(this)

    fun item(id: String): Item = items.first { it.id == id }
}

/** The ways a sound can be played. */
@Serializable
enum class Play { UP, DOWN, TOGETHER }

/** Everything about how a question sounds or looks, apart from which item it is. */
data class Prompt(
    val root: Int,
    val play: Play = Play.UP,
    val inversion: Int = 0,
    val open: Boolean = false,
    /** The guitar string, from 1 for the thinnest to 6. */
    val string: Int = 6,
    /** Where written music begins. */
    val start: Written = Written.MIDDLE_C,
    val clef: Clef = Clef.TREBLE,
    /** Written as note names instead of on a staff. */
    val letters: Boolean = false,
)

/** Something the ear or the eye can learn to name. */
sealed interface Item {
    val id: String

    fun name(names: NoteNames): String

    /** The name inside a sentence, as in "Is this …?" */
    fun phrase(names: NoteNames): String

    fun sound(prompt: Prompt): List<NoteEvent>

    /** What there is to see. Null for the ear trainers, and where it can't be written simply. */
    fun picture(prompt: Prompt): Picture? = null

    /**
     * What tells the picture apart at a glance, such as the sharp of C♯. If only the right answer had it,
     * nobody would need to read the rest. Null if nothing does.
     */
    val look: Any? get() = null
}

data class NoteItem(val pitchClass: Int) : Item {
    override val id = pitchClass.toString()

    override fun name(names: NoteNames) = names[pitchClass]

    override fun phrase(names: NoteNames) = names[pitchClass]

    /** Here the root is the C at the bottom of the octave. */
    override fun sound(prompt: Prompt) = listOf(NoteEvent(prompt.root + pitchClass, 0, 1500))
}

data class IntervalItem(val semitones: Int, val label: String) : Item {
    override val id = semitones.toString()

    override fun name(names: NoteNames) = label

    override fun phrase(names: NoteNames) = withArticle(label.lowercase())

    /** Going down, the root is the upper note, so an interval always starts on its root. */
    override fun sound(prompt: Prompt) = when (prompt.play) {
        Play.UP -> listOf(NoteEvent(prompt.root, 0, 800), NoteEvent(prompt.root + semitones, 800, 1200))
        Play.DOWN -> listOf(NoteEvent(prompt.root, 0, 800), NoteEvent(prompt.root - semitones, 800, 1200))
        Play.TOGETHER -> listOf(NoteEvent(prompt.root, 0, 1800), NoteEvent(prompt.root + semitones, 0, 1800))
    }
}

data class ChordItem(override val id: String, val label: String, val steps: List<Int>) : Item {
    override fun name(names: NoteNames) = label

    override fun phrase(names: NoteNames) = withArticle("${label.replaceFirstChar(Char::lowercase)} chord")

    fun notes(prompt: Prompt): List<Int> = steps
        .mapIndexed { i, step -> step + (if (i < prompt.inversion) 12 else 0) + (if (prompt.open && i == 1) 12 else 0) }
        .map { prompt.root + it }
        .sorted()

    override fun sound(prompt: Prompt): List<NoteEvent> {
        val notes = notes(prompt)
        if (prompt.play == Play.TOGETHER) return notes.map { NoteEvent(it, 0, 1900) }
        val order = if (prompt.play == Play.UP) notes else notes.reversed()
        return order.mapIndexed { i, midi -> NoteEvent(midi, i * BROKEN_MS, order.size * BROKEN_MS + 700 - i * BROKEN_MS) }
    }

    private companion object {
        const val BROKEN_MS = 330
    }
}

data class ScaleItem(override val id: String, val label: String, val steps: List<Int>) : Item {
    override fun name(names: NoteNames) = label

    override fun phrase(names: NoteNames) = "the ${label.replaceFirstChar { if (label in PROPER_NAMES) it else it.lowercaseChar() }} scale"

    fun notes(prompt: Prompt): List<Int> = (steps + 12).map { prompt.root + it }
        .let { if (prompt.play == Play.DOWN) it.reversed() else it }

    override fun sound(prompt: Prompt): List<NoteEvent> {
        val notes = notes(prompt)
        return notes.mapIndexed { i, midi -> NoteEvent(midi, i * STEP_MS, if (i == notes.lastIndex) 900 else STEP_MS) }
    }

    private companion object {
        const val STEP_MS = 270
        val PROPER_NAMES = setOf(
            "Dorian", "Phrygian", "Lydian", "Mixolydian", "Locrian",
            "Phrygian dominant", "Lydian dominant", "Hungarian minor", "Hirajoshi",
        )
    }
}

/** [chords] are semitones above the key note, each with its kind of chord. */
data class ProgressionItem(
    override val id: String,
    val label: String,
    val chords: List<Pair<Int, ChordItem>>,
    val chordMs: Int = 850,
    private val sentence: String = label,
) : Item {
    override fun name(names: NoteNames) = label

    override fun phrase(names: NoteNames) = sentence

    override fun sound(prompt: Prompt) = chords.flatMapIndexed { i, (offset, chord) ->
        val length = if (i == chords.lastIndex) chordMs + 500 else chordMs
        voicing(prompt.root + offset, chord).map { NoteEvent(it, i * chordMs, length) }
    }

    /** The root in the bass, and the chord above it close to where the last one was. */
    private fun voicing(root: Int, chord: ChordItem): List<Int> =
        listOf(LOWEST_BASS + pitchClass(root - LOWEST_BASS)) +
            chord.steps.map { LOWEST_UPPER + pitchClass(root + it - LOWEST_UPPER) }

    private companion object {
        const val LOWEST_BASS = 41
        const val LOWEST_UPPER = 57
    }
}

internal fun withArticle(words: String) = (if (words.first() in "aeio") "an " else "a ") + words

private val INTERVALS = listOf(
    "Minor 2nd", "Major 2nd", "Minor 3rd", "Major 3rd", "Perfect 4th", "Tritone",
    "Perfect 5th", "Minor 6th", "Major 6th", "Minor 7th", "Major 7th", "Octave",
).mapIndexed { i, label -> IntervalItem(i + 1, label) } + listOf(
    IntervalItem(13, "Minor 9th"),
    IntervalItem(14, "Major 9th"),
    IntervalItem(15, "Minor 10th"),
    IntervalItem(16, "Major 10th"),
    IntervalItem(17, "Perfect 11th"),
    IntervalItem(19, "Perfect 12th"),
)

private val MAJOR = ChordItem("major", "Major", listOf(0, 4, 7))
private val MINOR = ChordItem("minor", "Minor", listOf(0, 3, 7))
private val SEVENTH = ChordItem("7", "Dominant 7th", listOf(0, 4, 7, 10))
private val MINOR_SEVENTH = ChordItem("m7", "Minor 7th", listOf(0, 3, 7, 10))
private val MAJOR_SEVENTH = ChordItem("maj7", "Major 7th", listOf(0, 4, 7, 11))

private val HALF_DIMINISHED = ChordItem("m7b5", "Half-diminished 7th", listOf(0, 3, 6, 10))

private val CHORDS = listOf(
    MAJOR,
    MINOR,
    ChordItem("dim", "Diminished", listOf(0, 3, 6)),
    ChordItem("aug", "Augmented", listOf(0, 4, 8)),
    SEVENTH,
    MAJOR_SEVENTH,
    MINOR_SEVENTH,
    HALF_DIMINISHED,
    ChordItem("dim7", "Diminished 7th", listOf(0, 3, 6, 9)),
    ChordItem("sus4", "Suspended 4th", listOf(0, 5, 7)),
    ChordItem("sus2", "Suspended 2nd", listOf(0, 2, 7)),
    ChordItem("6", "Major 6th", listOf(0, 4, 7, 9)),
    ChordItem("m6", "Minor 6th", listOf(0, 3, 7, 9)),
    ChordItem("mM7", "Minor-major 7th", listOf(0, 3, 7, 11)),
    ChordItem("7sus4", "7th suspended 4th", listOf(0, 5, 7, 10)),
    ChordItem("aug7", "Augmented 7th", listOf(0, 4, 8, 10)),
    ChordItem("add9", "Added 9th", listOf(0, 4, 7, 14)),
    ChordItem("9", "Dominant 9th", listOf(0, 4, 7, 10, 14)),
    ChordItem("maj9", "Major 9th", listOf(0, 4, 7, 11, 14)),
    ChordItem("m9", "Minor 9th", listOf(0, 3, 7, 10, 14)),
    ChordItem("7b9", "Dominant flat 9th", listOf(0, 4, 7, 10, 13)),
)

private val SCALES = listOf(
    ScaleItem("major", "Major", listOf(0, 2, 4, 5, 7, 9, 11)),
    ScaleItem("minor", "Natural minor", listOf(0, 2, 3, 5, 7, 8, 10)),
    ScaleItem("harmonic", "Harmonic minor", listOf(0, 2, 3, 5, 7, 8, 11)),
    ScaleItem("melodic", "Melodic minor", listOf(0, 2, 3, 5, 7, 9, 11)),
    ScaleItem("major-pentatonic", "Major pentatonic", listOf(0, 2, 4, 7, 9)),
    ScaleItem("minor-pentatonic", "Minor pentatonic", listOf(0, 3, 5, 7, 10)),
    ScaleItem("blues", "Blues", listOf(0, 3, 5, 6, 7, 10)),
    ScaleItem("dorian", "Dorian", listOf(0, 2, 3, 5, 7, 9, 10)),
    ScaleItem("mixolydian", "Mixolydian", listOf(0, 2, 4, 5, 7, 9, 10)),
    ScaleItem("phrygian", "Phrygian", listOf(0, 1, 3, 5, 7, 8, 10)),
    ScaleItem("lydian", "Lydian", listOf(0, 2, 4, 6, 7, 9, 11)),
    ScaleItem("whole-tone", "Whole tone", listOf(0, 2, 4, 6, 8, 10)),
    ScaleItem("chromatic", "Chromatic", (0..11).toList()),
    ScaleItem("locrian", "Locrian", listOf(0, 1, 3, 5, 6, 8, 10)),
    ScaleItem("major-blues", "Major blues", listOf(0, 2, 3, 4, 7, 9)),
    ScaleItem("phrygian-dominant", "Phrygian dominant", listOf(0, 1, 4, 5, 7, 8, 10)),
    ScaleItem("double-harmonic", "Double harmonic", listOf(0, 1, 4, 5, 7, 8, 11)),
    ScaleItem("hungarian-minor", "Hungarian minor", listOf(0, 2, 3, 6, 7, 8, 11)),
    ScaleItem("harmonic-major", "Harmonic major", listOf(0, 2, 4, 5, 7, 8, 11)),
    ScaleItem("lydian-dominant", "Lydian dominant", listOf(0, 2, 4, 6, 7, 9, 10)),
    ScaleItem("diminished", "Diminished", listOf(0, 2, 3, 5, 6, 8, 9, 11)),
    ScaleItem("altered", "Altered", listOf(0, 1, 3, 4, 6, 8, 10)),
    ScaleItem("hirajoshi", "Hirajoshi", listOf(0, 2, 3, 7, 8)),
)

private val I = 0 to MAJOR
private val ii = 2 to MINOR
private val iii = 4 to MINOR
private val IV = 5 to MAJOR
private val V = 7 to MAJOR
private val vi = 9 to MINOR
private val ii7 = 2 to MINOR_SEVENTH
private val V7 = 7 to SEVENTH
private val i = 0 to MINOR
private val iv = 5 to MINOR
private val flatVI = 8 to MAJOR
private val flatVII = 10 to MAJOR

private const val BLUES_MS = 560
private const val CANON_MS = 700

private val PROGRESSIONS = listOf(
    ProgressionItem("authentic", "Authentic (V–I)", listOf(I, V, I), sentence = "an authentic cadence"),
    ProgressionItem("half", "Half (ends on V)", listOf(I, IV, V), sentence = "a half cadence"),
    ProgressionItem("plagal", "Plagal (IV–I)", listOf(I, IV, I), sentence = "a plagal cadence"),
    ProgressionItem("deceptive", "Deceptive (V–vi)", listOf(I, V, vi), sentence = "a deceptive cadence"),
    ProgressionItem("1-4-5-1", "I–IV–V–I", listOf(I, IV, V, I)),
    ProgressionItem("1-5-6-4", "I–V–vi–IV", listOf(I, V, vi, IV)),
    ProgressionItem("1-6-4-5", "I–vi–IV–V", listOf(I, vi, IV, V)),
    ProgressionItem("6-4-1-5", "vi–IV–I–V", listOf(vi, IV, I, V)),
    ProgressionItem("2-5-1", "ii–V–I", listOf(ii7, V7, 0 to MAJOR_SEVENTH)),
    ProgressionItem("1-6-2-5", "I–vi–ii–V", listOf(I, vi, ii, V)),
    ProgressionItem("3-6-2-5", "iii–vi–ii–V", listOf(iii, vi, ii, V)),
    ProgressionItem(
        "blues", "12-bar blues",
        blues(listOf(0, 0, 0, 0, 5, 5, 0, 0, 7, 5, 0, 7), SEVENTH), BLUES_MS, "a 12-bar blues",
    ),
    ProgressionItem(
        "quick-blues", "Quick-change blues",
        blues(listOf(0, 5, 0, 0, 5, 5, 0, 0, 7, 5, 0, 7), SEVENTH), BLUES_MS, "a quick-change blues",
    ),
    ProgressionItem(
        "minor-blues", "Minor blues",
        blues(listOf(0, 0, 0, 0, 5, 5, 0, 0), MINOR_SEVENTH) +
            listOf(8 to SEVENTH, V7, 0 to MINOR_SEVENTH, V7),
        BLUES_MS, "a minor blues",
    ),
    ProgressionItem("1-4-1-5", "I–IV–I–V", listOf(I, IV, I, V)),
    ProgressionItem("1-5-4-1", "I–V–IV–I", listOf(I, V, IV, I)),
    ProgressionItem("1-4-6-5", "I–IV–vi–V", listOf(I, IV, vi, V)),
    ProgressionItem("1-3-4-5", "I–iii–IV–V", listOf(I, iii, IV, V)),
    ProgressionItem("1-3-6-4", "I–iii–vi–IV", listOf(I, iii, vi, IV)),
    ProgressionItem("1-2-4-5", "I–ii–IV–V", listOf(I, ii, IV, V)),
    ProgressionItem("4-5-3-6", "IV–V–iii–vi", listOf(IV, V, iii, vi)),
    ProgressionItem("canon", "Canon (8 chords)", listOf(I, V, vi, iii, IV, I, IV, V), CANON_MS, "the Canon progression"),
    ProgressionItem("1-b7-4-1", "I–♭VII–IV–I", listOf(I, flatVII, IV, I)),
    ProgressionItem("1-b6-b7-1", "I–♭VI–♭VII–I", listOf(I, flatVI, flatVII, I)),
    ProgressionItem("1-4-m4-1", "I–IV–iv–I", listOf(I, IV, iv, I)),
    ProgressionItem("min-1-4-5", "i–iv–V–i", listOf(i, iv, V, i)),
    ProgressionItem("andalusian", "i–♭VII–♭VI–V", listOf(i, flatVII, flatVI, V)),
    ProgressionItem("6-2-5-1", "vi–ii–V–I", listOf(vi, ii7, V7, 0 to MAJOR_SEVENTH)),
    ProgressionItem("minor-2-5-1", "iiø–V–i", listOf(2 to HALF_DIMINISHED, V7, 0 to MINOR_SEVENTH)),
)

private fun blues(roots: List<Int>, chord: ChordItem) = roots.map { it to chord }

private val ITEMS: Map<Skill, List<Item>> = mapOf(
    Skill.NOTES to (0..11).map(::NoteItem),
    Skill.INTERVALS to INTERVALS,
    Skill.CHORDS to CHORDS,
    Skill.SCALES to SCALES,
    Skill.PROGRESSIONS to PROGRESSIONS,
    Skill.FRETBOARD to (0..11).map(::FretNoteItem),
    Skill.SHAPES to SHAPES,
    Skill.BARRE to BARRE_CHORDS,
    Skill.READING to WRITTEN_NOTES,
    Skill.WRITTEN_INTERVALS to WRITTEN_INTERVALS,
    Skill.BUILD_INTERVALS to BUILT_INTERVALS,
    Skill.WRITTEN_CHORDS to writtenChords(CHORDS),
    Skill.BUILD_CHORDS to builtChords(CHORDS),
    Skill.WRITTEN_SCALES to writtenScales(SCALES),
    Skill.KEYS to KEYS,
)
