package com.peachtrainer.app

import com.peachtrainer.app.lessons.Tune
import com.peachtrainer.app.lessons.introduce
import com.peachtrainer.app.lessons.lessonFromJson
import com.peachtrainer.app.lessons.toJson
import com.peachtrainer.app.music.BarreItem
import com.peachtrainer.app.music.BuiltChordItem
import com.peachtrainer.app.music.Clef
import com.peachtrainer.app.music.Family
import com.peachtrainer.app.music.IntervalItem
import com.peachtrainer.app.music.KeyItem
import com.peachtrainer.app.music.MUTED
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.Picture
import com.peachtrainer.app.music.Play
import com.peachtrainer.app.music.Prompt
import com.peachtrainer.app.music.ShapeItem
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.Transposition
import com.peachtrainer.app.music.Written
import com.peachtrainer.app.music.openString
import com.peachtrainer.app.music.pitchClass
import com.peachtrainer.app.sound.Instrument
import com.peachtrainer.app.sound.NoteEvent
import com.peachtrainer.app.sound.SAMPLE_RATE
import com.peachtrainer.app.sound.Timbre
import com.peachtrainer.app.sound.mix
import com.peachtrainer.app.sound.wavSamples
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentTest {
    private val lessons = shippedLessons.values.flatten()
    private val names = NoteNames()

    private fun instrument(timbre: Timbre) = Instrument(
        File("src/main/assets/sounds/${timbre.folder}").listFiles().orEmpty()
            .associate { it.nameWithoutExtension.toInt() to wavSamples(it.readBytes()) },
    )

    @Test
    fun `every lesson makes sense`() {
        assertEquals(lessons.size, lessons.map { it.id }.toSet().size)
        for (lesson in lessons) {
            val known = lesson.skill.items.map { it.id }
            assertTrue(lesson.id, lesson.items.isNotEmpty() && known.containsAll(lesson.items))
            assertTrue(lesson.id, lesson.items.containsAll(lesson.newItems))
            assertTrue(lesson.id, lesson.displayTitle(names).isNotBlank() && lesson.explanation.isNotBlank())
            assertTrue("${lesson.id} needs two items for choices", lesson.items.size > 1 || lesson.yesNoQuestions == lesson.questions)
            for (tune in lesson.tunes) {
                assertTrue("${lesson.id}: ${tune.name}", tune.item in lesson.newItems)
                assertTrue(tune.name, tune.markedNotes(lesson.skill).isNotEmpty())
                assertEquals(tune.melody.map { it.removeSuffix(".0") }, Tune.parseMelody(tune.melodyText()))
            }
        }
    }

    @Test
    fun `the marked notes of a tune really form its interval`() {
        for (lesson in shippedLessons.getValue(Skill.INTERVALS)) for (tune in lesson.tunes) {
            val (first, second) = tune.marked.map { tune.notes()[it] }
            val size = if (Play.DOWN in lesson.play) first - second else second - first
            assertEquals("${lesson.id}: ${tune.name}", tune.item.toInt(), size)
        }
    }

    @Test
    fun `everything that can be asked is taught first`() {
        for ((skill, path) in shippedLessons) {
            val taught = mutableSetOf<String>()
            for (lesson in path) {
                taught += lesson.newItems
                val unknown = lesson.items - taught
                // The very first lessons may name a sound to compare with.
                assertTrue("${lesson.id} asks $unknown", unknown.isEmpty())
            }
            assertEquals(skill.items.map { it.id }.toSet(), taught)
        }
    }

    @Test
    fun `no two items of a trainer sound alike`() {
        for (skill in Family.EAR.skills) for (play in Play.entries) {
            val sounds = skill.items.map { item -> item.sound(Prompt(60, play)).map { it.midi to it.startMs } }
            assertEquals("$skill $play", sounds.size, sounds.toSet().size)
        }
    }

    /** With a random root only the shape can be heard, so two items may not share one within a lesson. */
    @Test
    fun `every question of a lesson has one right answer`() {
        for (lesson in lessons.filter { it.skill != Skill.NOTES && !it.skill.isSeen }) for (play in lesson.play) {
            val owners = mutableMapOf<Any, String>()
            for (inversion in lesson.inversions) for (id in lesson.items) {
                val sound = lesson.skill.item(id).sound(Prompt(60, play, inversion, lesson.open))
                val lowest = if (lesson.skill == Skill.PROGRESSIONS) 0 else sound.minOf { it.midi }
                val first = pitchClass(sound.first().midi)
                val shape: Any = if (lesson.skill == Skill.PROGRESSIONS) {
                    sound.groupBy { it.startMs }.values.map { chord -> chord.map { pitchClass(it.midi - first) }.toSet() to pitchClass(chord.first().midi - first) }
                } else {
                    sound.map { it.midi - lowest to it.startMs }.toSet()
                }
                val owner = owners.getOrPut(shape) { id }
                assertEquals("${lesson.id}, inversion $inversion", owner, id)
            }
        }
    }

    @Test
    fun `there are many levels, each with its own name and text`() {
        for ((skill, path) in shippedLessons) {
            assertTrue("$skill has ${path.size}", path.size >= if (skill.isSeen) 16 else 40)
            assertEquals(path.size, path.map { it.displayTitle(names) }.toSet().size)
            assertEquals(path.size, path.map { it.explanation }.toSet().size)
            assertTrue("$skill ends with a checkpoint", path.last().checkpoint)
            for (lesson in path) {
                assertTrue(lesson.id, lesson.checkpoint || lesson.mood.isNotBlank())
                assertTrue("${lesson.id} has too many buttons", lesson.skill.isBuilt || lesson.items.all { lesson.choices(it).size <= 14 })
            }
        }
    }

    @Test
    fun `every sound stays in the range of the recordings`() {
        val random = Random(1)
        for (lesson in lessons) repeat(40) {
            for (item in lesson.items) {
                val prompt = lesson.prompt(random, item)
                val events = lesson.skill.item(item).sound(prompt)
                assertTrue("${lesson.id} $item $prompt", events.all { it.midi in 40..91 })
                assertTrue("${lesson.id} $item is too long", events.all { it.lengthMs < 2800 })
            }
        }
        for (lesson in lessons) for (item in lesson.skill.items) assertTrue(lesson.introduce(item).isNotEmpty())
    }

    @Test
    fun `every written lesson can show everything it asks, and what it shows is right`() {
        val random = Random(2)
        for (lesson in lessons.filter { it.skill.isSeen }) for (id in lesson.items) {
            assertTrue("${lesson.id} can't reach $id", lesson.reaches(id))
            val item = lesson.skill.item(id)
            assertTrue(lesson.id, item.picture(lesson.prompt(null, id)) != null)
            repeat(25) {
                val prompt = lesson.prompt(random, id)
                val heard = item.sound(prompt).map { it.midi }
                when (val picture = checkNotNull(item.picture(prompt)) { "${lesson.id} $id" }) {
                    is Picture.Fret -> {
                        assertTrue(lesson.id, picture.fret in lesson.lowestFret..lesson.highestFret && picture.string in lesson.strings)
                        assertEquals(id.toInt(), pitchClass(openString(picture.string) + picture.fret))
                        assertEquals(listOf(openString(picture.string) + picture.fret), heard)
                    }
                    is Picture.Shape -> {
                        val fingered = picture.frets.filter { it > 0 }
                        assertTrue("$id has to fit a hand", fingered.max() - fingered.min() <= 3 && fingered.max() <= 15)
                    }
                    is Picture.Staff -> {
                        val notes = picture.groups.flatten()
                        assertTrue("$id $picture", notes.all { it.step in picture.clef.bottomLine - 6..picture.clef.topLine + 6 })
                        if (notes.isNotEmpty()) assertEquals("${lesson.id} $id $prompt", shape(heard), shape(notes.map(Written::midi)))
                    }
                    is Picture.Letters -> assertEquals("${lesson.id} $id $prompt", shape(heard), shape(picture.notes.map(Written::midi)))
                    is Picture.Words -> Unit
                }
            }
        }
    }

    /** The notes without their octaves, from the first one on. */
    private fun shape(notes: List<Int>) = notes.map(::pitchClass).toSet()

    @Test
    fun `every written question has one right answer`() {
        for (lesson in lessons.filter { it.skill.isSeen }) for (seed in 1..10) for (id in lesson.items) {
            val prompt = lesson.prompt(Random(seed), id)
            val picture = lesson.skill.item(id).picture(prompt)
            val alike = lesson.choices(id).filter { it.picture(prompt) == picture }.map { it.id }
            assertEquals(lesson.id, listOf(id), alike)
        }
    }

    @Test
    fun `chord shapes contain the notes of their names`() {
        val steps = mapOf(
            "" to setOf(0, 4, 7), "m" to setOf(0, 3, 7), "7" to setOf(0, 4, 7, 10), "m7" to setOf(0, 3, 7, 10), "maj7" to setOf(0, 4, 7, 11),
            "sus2" to setOf(0, 2, 7), "sus4" to setOf(0, 5, 7), "add9" to setOf(0, 2, 4, 7), "6" to setOf(0, 4, 7, 9), "5" to setOf(0, 7),
            "aug" to setOf(0, 4, 8), "dim7" to setOf(0, 3, 6, 9),
        )
        fun check(name: String, root: Int, suffix: String, frets: List<Int>) {
            val notes = frets.mapIndexedNotNull { i, fret -> if (fret == MUTED) null else openString(6 - i) + fret }
            val sounding = notes.map { pitchClass(it - root) }.toSet()
            // The open C7 has no 5th, as in every song book.
            assertEquals(name, steps.getValue(suffix), if (name == "C7") sounding + 7 else sounding)
            assertEquals("$name has its root in the bass", root, pitchClass(notes.min()))
        }
        for (item in Skill.SHAPES.items) with(item as ShapeItem) { check(id, root, suffix, frets) }
        for (item in Skill.BARRE.items) for (string in listOf(6, 5)) {
            val chord = item as BarreItem
            check("barre ${chord.id} on $string", chord.root, chord.suffix, chord.picture(Prompt(0, string = string)).frets)
        }
        assertEquals("one name per shape", Skill.SHAPES.items.size, Skill.SHAPES.items.map { it.picture(Prompt(0)) }.toSet().size)
    }

    @Test
    fun `written music is spelled right`() {
        fun letters(skill: Skill, id: String, start: Written, play: Play = Play.UP, inversion: Int = 0) =
            (skill.item(id).picture(Prompt(60, play, inversion, start = start, letters = true)) as Picture.Letters?)?.notes?.joinToString(" ") { names.spell(it) }
        val c = Written.MIDDLE_C
        assertEquals("C D♯", letters(Skill.WRITTEN_INTERVALS, "A2", c))
        assertEquals("C E♭", letters(Skill.WRITTEN_INTERVALS, "m3", c))
        assertEquals("G E", letters(Skill.WRITTEN_INTERVALS, "m3", Written(32), Play.DOWN))
        assertEquals("F B", letters(Skill.WRITTEN_INTERVALS, "A4", Written(31)))
        assertEquals("B F", letters(Skill.WRITTEN_INTERVALS, "d5", Written(34)))
        assertEquals("B♭ D F", letters(Skill.WRITTEN_CHORDS, "major", Written(34, -1)))
        assertEquals("E G C", letters(Skill.WRITTEN_CHORDS, "major", c, inversion = 1))
        assertEquals("G C E", letters(Skill.WRITTEN_CHORDS, "major", c, inversion = 2))
        assertEquals("B D F A♭", letters(Skill.WRITTEN_CHORDS, "dim7", Written(34)))
        assertNull("no double flats", letters(Skill.WRITTEN_CHORDS, "dim7", c))
        assertEquals("A B C D E F G♯ A", letters(Skill.WRITTEN_SCALES, "harmonic", Written(33)))
        assertEquals("A C D E♭ E G A", letters(Skill.WRITTEN_SCALES, "blues", Written(33)))
        assertEquals("C E♭ G♭ B♭♭", letters(Skill.BUILD_CHORDS, "dim7", c))
        assertEquals("C E G B♭ D♭", letters(Skill.BUILD_CHORDS, "7b9", c))
        assertEquals("F C♯", letters(Skill.BUILD_INTERVALS, "d4", Written(38), Play.DOWN))
        assertEquals("C♯m7♭5", (Skill.BUILD_CHORDS.item("m7b5") as BuiltChordItem).symbol(Written(28, 1), names))
        assertEquals("Si♭", NoteNames(NoteNaming.SOLFEGE).spell(Written(6, -1)))
        val key = { id: String -> (Skill.KEYS.item(id) as KeyItem).fifths }
        assertEquals(listOf(0, 1, 2, 6, 7, -1, -3, -6, -7), listOf("C", "G", "D", "F#", "C#", "F", "Eb", "Gb", "Cb").map(key))
        assertEquals(listOf(0, 1, 4, 7, -1, -3, -7), listOf("Am", "Em", "C#m", "A#m", "Dm", "Cm", "Abm").map(key))
        assertEquals(listOf(64, 77), listOf(Clef.TREBLE.bottomLine, Clef.TREBLE.topLine).map { Written(it).midi })
        assertEquals(listOf(43, 57), listOf(Clef.BASS.bottomLine, Clef.BASS.topLine).map { Written(it).midi })
    }

    @Test
    fun `chords, scales and intervals are built right`() {
        fun midi(skill: Skill, id: String, prompt: Prompt) = skill.item(id).sound(prompt).map { it.midi }
        assertEquals(listOf(60, 64, 67), midi(Skill.CHORDS, "major", Prompt(60, Play.TOGETHER)))
        assertEquals(listOf(64, 67, 72), midi(Skill.CHORDS, "major", Prompt(60, Play.TOGETHER, inversion = 1)))
        assertEquals(listOf(67, 72, 76), midi(Skill.CHORDS, "major", Prompt(60, Play.TOGETHER, inversion = 2)))
        assertEquals(listOf(60, 67, 75), midi(Skill.CHORDS, "minor", Prompt(60, Play.TOGETHER, open = true)))
        assertEquals(listOf(72, 65), midi(Skill.INTERVALS, "7", Prompt(72, Play.DOWN)))
        assertEquals(listOf(60, 62, 64, 66, 67, 69, 71, 72), midi(Skill.SCALES, "lydian", Prompt(60, Play.UP)))
        assertEquals(listOf(72, 70, 67, 65, 63, 60), midi(Skill.SCALES, "minor-pentatonic", Prompt(60, Play.DOWN)))
        val cadence = Skill.PROGRESSIONS.item("authentic").sound(Prompt(48)).groupBy { it.startMs }.values
        assertEquals(listOf(setOf(0, 4, 7), setOf(7, 11, 2), setOf(0, 4, 7)), cadence.map { chord -> chord.map { pitchClass(it.midi) }.toSet() })
        assertEquals(12, Skill.PROGRESSIONS.item("blues").sound(Prompt(48)).map { it.startMs }.toSet().size)
        assertEquals("Perfect 5th", (Skill.INTERVALS.item("7") as IntervalItem).label)
    }

    @Test
    fun `lessons survive the trip through the database`() {
        for (lesson in lessons) assertEquals(lesson, lessonFromJson(lesson.toJson()))
    }

    @Test
    fun `names follow the chosen style`() {
        assertEquals("E♭", names[63])
        assertEquals("D♯", NoteNames(NoteNaming.SHARPS)[63])
        assertEquals("Sol", NoteNames(NoteNaming.SOLFEGE)[67])
        assertEquals("a trumpet writes D for C", "D", NoteNames(transposition = Transposition.B_FLAT)[60])
        assertEquals("an octave", Skill.INTERVALS.item("12").phrase(names))
        assertEquals("a major 3rd", Skill.INTERVALS.item("4").phrase(names))
        assertEquals("an augmented chord", Skill.CHORDS.item("aug").phrase(names))
        assertEquals("the Dorian scale", Skill.SCALES.item("dorian").phrase(names))
        assertEquals("the natural minor scale", Skill.SCALES.item("minor").phrase(names))
    }

    @Test
    fun `melodies are read as people write them`() {
        assertEquals(listOf("60:1", "61:0.5", "70:2"), Tune.parseMelody(" C4:1  c#4:0.5 Bb4:2 "))
        for (bad in listOf("", "C4", "H4:1", "C4:0", "C9:1", "C4:1,D4:1")) assertNull(bad, Tune.parseMelody(bad))
    }

    @Test
    fun `every instrument plays every key at its own pitch`() {
        for (timbre in Timbre.entries) {
            val instrument = instrument(timbre)
            for (midi in 41..88) {
                val sound = mix(instrument, listOf(NoteEvent(midi, 0, 900)))
                val own = strength(sound, midi.toDouble())
                for (off in listOf(-1.0, -0.5, 0.5, 1.0)) {
                    assertTrue("$timbre $midi against $off", own > strength(sound, midi + off))
                }
                assertTrue("$timbre $midi sounds an octave too low", own > strength(sound, midi - 12.0))
            }
        }
    }

    @Test
    fun `diminished and augmented chords sound as they are named`() {
        for (timbre in Timbre.entries) {
            val instrument = instrument(timbre)
            for (root in 52..63) {
                fun heard(id: String, step: Int) =
                    strength(mix(instrument, Skill.CHORDS.item(id).sound(Prompt(root, Play.TOGETHER))), (root + step).toDouble())
                for (step in listOf(3, 6)) assertTrue("$timbre $root dim $step", heard("dim", step) > 3 * heard("aug", step))
                for (step in listOf(4, 8)) assertTrue("$timbre $root aug $step", heard("aug", step) > 3 * heard("dim", step))
            }
        }
    }

    @Test
    fun `every early note level uses all octaves`() {
        val path = shippedLessons.getValue(Skill.NOTES)
        val random = Random(1)
        for (lesson in path.takeWhile { it.id != "notes-low-white" }) {
            assertEquals(lesson.id, setOf(48, 60, 72), (1..60).map { lesson.prompt(random, "0").root }.toSet())
        }
        assertEquals(listOf(48, 60, 72), path.first().introduce(Skill.NOTES.item("0")).map { it.midi })
    }

    /** How strongly the pitch is present, measured a little after the note starts. */
    private fun strength(sound: ShortArray, midi: Double): Double {
        val turn = 2 * PI * 440 * 2.0.pow((midi - 69) / 12) / SAMPLE_RATE
        var re = 0.0
        var im = 0.0
        val length = SAMPLE_RATE * 6 / 10
        for (i in 0 until length) {
            val window = 0.5 - 0.5 * cos(2 * PI * i / length)
            re += sound[i + SAMPLE_RATE / 10] * window * cos(turn * i)
            im += sound[i + SAMPLE_RATE / 10] * window * sin(turn * i)
        }
        return hypot(re, im)
    }

    @Test
    fun `sounds start on time and never overflow`() {
        val piano = instrument(Timbre.PIANO)
        val late = mix(piano, listOf(NoteEvent(60, 500, 300)))
        assertTrue(late.take(SAMPLE_RATE / 2).all { it.toInt() == 0 })
        assertTrue(late.drop(SAMPLE_RATE / 2).take(SAMPLE_RATE / 10).any { abs(it.toInt()) > 1000 })
        val cluster = mix(piano, (0..11).map { NoteEvent(60 + it, 0, 1000) })
        assertTrue(cluster.maxOf { abs(it.toInt()) } in 15_000..31_000)
        assertEquals(0, mix(piano, emptyList()).size)
    }
}
