package com.peachtrainer.app.music

import kotlinx.serialization.Serializable

/** How the twelve notes are written on screen. */
enum class NoteNaming(val label: String, val notes: List<String>) {
    FLATS("Flats", listOf("C", "D♭", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")),
    SHARPS("Sharps", listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")),
    SOLFEGE("Do Re Mi", listOf("Do", "Re♭", "Re", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si")),
}

/** Instruments that write a different note from the one that sounds. */
enum class Transposition(val label: String, val semitonesUp: Int) {
    CONCERT("None", 0),
    B_FLAT("B♭", 2),
    E_FLAT("E♭", 9),
    F("F", 7),
}

/** The user's way of naming notes. */
data class NoteNames(
    val naming: NoteNaming = NoteNaming.FLATS,
    val transposition: Transposition = Transposition.CONCERT,
) {
    /** Works for MIDI numbers and for pitch classes. */
    operator fun get(note: Int): String = naming.notes[pitchClass(note + transposition.semitonesUp)]

    /** Frets and staffs show the note that is really meant, so nothing is transposed there. */
    val concert: NoteNames get() = copy(transposition = Transposition.CONCERT)

    fun spell(note: Written): String = naming.notes[Written(note.letter).midi - 12] + accidental(note.alter)
}

/** The note without its octave: 0 is C, 11 is B. */
fun pitchClass(midi: Int): Int = Math.floorMod(midi, 12)

@Serializable
enum class Octave(val label: String, val lowestMidi: Int) {
    LOW("Low", 48),
    MIDDLE("Middle", 60),
    HIGH("High", 72);

    fun midi(pitchClass: Int): Int = lowestMidi + pitchClass
}
