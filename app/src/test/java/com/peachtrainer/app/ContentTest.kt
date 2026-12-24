package com.peachtrainer.app

import com.peachtrainer.app.lessons.Tune
import com.peachtrainer.app.lessons.introduce
import com.peachtrainer.app.lessons.lessonFromJson
import com.peachtrainer.app.lessons.toJson
import com.peachtrainer.app.music.IntervalItem
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.Play
import com.peachtrainer.app.music.Prompt
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.Transposition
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
        for (skill in Skill.entries) for (play in Play.entries) {
            val sounds = skill.items.map { item -> item.sound(Prompt(60, play)).map { it.midi to it.startMs } }
            assertEquals("$skill $play", sounds.size, sounds.toSet().size)
        }
    }

    /** With a random root only the shape can be heard, so two items may not share one within a lesson. */
    @Test
    fun `every question of a lesson has one right answer`() {
        for (lesson in lessons.filter { it.skill != Skill.NOTES }) for (play in lesson.play) {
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
            assertTrue("$skill has ${path.size}", path.size >= 40)
            assertEquals(path.size, path.map { it.displayTitle(names) }.toSet().size)
            assertEquals(path.size, path.map { it.explanation }.toSet().size)
            assertTrue("$skill ends with a checkpoint", path.last().checkpoint)
            for (lesson in path) {
                assertTrue(lesson.id, lesson.checkpoint || lesson.mood.isNotBlank())
                assertTrue("${lesson.id} has too many buttons", lesson.items.size <= 14)
            }
        }
    }

    @Test
    fun `every sound stays in the range of the recordings`() {
        val random = Random(1)
        for (lesson in lessons) repeat(40) {
            val prompt = lesson.prompt(random)
            for (item in lesson.items) {
                val events = lesson.skill.item(item).sound(prompt)
                assertTrue("${lesson.id} $item $prompt", events.all { it.midi in 40..91 })
                assertTrue("${lesson.id} $item is too long", events.all { it.lengthMs < 2800 })
            }
        }
        for (lesson in lessons) for (item in lesson.skill.items) assertTrue(lesson.introduce(item).isNotEmpty())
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
            assertEquals(lesson.id, setOf(48, 60, 72), (1..60).map { lesson.prompt(random).root }.toSet())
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
