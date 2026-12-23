package com.peachtrainer.app.music

/** How the twelve notes are written on screen. */
enum class NoteNaming(val label: String, private val names: List<String>) {
    FLATS("Flats", listOf("C", "D♭", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")),
    SHARPS("Sharps", listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")),
    SOLFEGE("Do Re Mi", listOf("Do", "Re♭", "Re", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si"));

    fun name(note: Int): String = names[pitchClass(note)]
}

/** The note without its octave: 0 is C, 11 is B. Works for MIDI numbers and pitch classes alike. */
fun pitchClass(midi: Int): Int = Math.floorMod(midi, 12)

fun isBlackKey(midi: Int): Boolean = pitchClass(midi) in setOf(1, 3, 6, 8, 10)

enum class Octave(val label: String, val lowestMidi: Int) {
    LOW("Low", 48),
    MIDDLE("Middle", 60),
    HIGH("High", 72);

    fun midi(pitchClass: Int): Int = lowestMidi + pitchClass
}
