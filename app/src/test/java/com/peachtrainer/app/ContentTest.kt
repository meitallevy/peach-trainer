package com.peachtrainer.app

import com.peachtrainer.app.lessons.lessonFromJson
import com.peachtrainer.app.lessons.parseLessons
import com.peachtrainer.app.lessons.toJson
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.pitchClass
import com.peachtrainer.app.sound.Instrument
import com.peachtrainer.app.sound.NoteEvent
import com.peachtrainer.app.sound.SAMPLE_RATE
import com.peachtrainer.app.sound.mix
import com.peachtrainer.app.sound.wavSamples
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentTest {
    private val assets = File("src/main/assets")
    private val lessons = parseLessons(File(assets, "lessons/notes.json").readText())
    private val piano = Instrument(
        File(assets, "sounds/piano").listFiles().orEmpty()
            .associate { it.nameWithoutExtension.toInt() to wavSamples(it.readBytes()) },
    )

    @Test
    fun `every lesson makes sense`() {
        assertEquals(lessons.size, lessons.map { it.id }.toSet().size)
        for (lesson in lessons) {
            assertTrue(lesson.id, lesson.notes.isNotEmpty() && lesson.notes.all { it in 0..11 })
            assertTrue(lesson.id, lesson.notes.containsAll(lesson.newNotes))
            assertTrue(lesson.id, lesson.octaves.isNotEmpty())
            assertTrue("${lesson.id} needs two notes for choices", lesson.notes.size > 1 || lesson.yesNoQuestions == lesson.questions)
            for (tune in lesson.tunes) {
                assertTrue("${tune.name} must contain its note", tune.notes().any { pitchClass(it) == tune.note })
                assertTrue(tune.name, tune.events().all { it.lengthMs > 0 })
            }
        }
    }

    @Test
    fun `each middle-octave lesson adds only its new notes`() {
        val path = lessons.takeWhile { it.id != "notes-check-all" }
        path.zipWithNext { before, lesson ->
            assertEquals(lesson.id, before.notes.toSet() + lesson.newNotes, lesson.notes.toSet())
        }
        assertEquals((0..11).toList(), path.last().notes)
    }

    @Test
    fun `lessons survive the trip through the database`() {
        for (lesson in lessons) assertEquals(lesson, lessonFromJson(lesson.toJson()))
    }

    @Test
    fun `names follow the chosen style`() {
        assertEquals("E♭", NoteNaming.FLATS.name(63))
        assertEquals("D♯", NoteNaming.SHARPS.name(63))
        assertEquals("Sol", NoteNaming.SOLFEGE.name(67))
    }

    @Test
    fun `every key sounds at its own pitch`() {
        for (midi in 48..88) {
            val sound = mix(piano, listOf(NoteEvent(midi, 0, 1000)))
            val own = strength(sound, midi.toDouble())
            for (off in listOf(-1.0, -0.5, 0.5, 1.0)) {
                assertTrue("note $midi against $off", own > strength(sound, midi + off))
            }
        }
    }

    /** How strongly the pitch is present, measured a little after the hammer hits. */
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
    fun `chords are as loud as notes allow and never overflow`() {
        val sound = mix(piano, (0..11).map { NoteEvent(60 + it, 0, 1000) })
        val peak = sound.maxOf { abs(it.toInt()) }
        assertTrue("peak $peak", peak in 15_000..31_000)
    }

    @Test
    fun `later notes start on time`() {
        val sound = mix(piano, listOf(NoteEvent(60, 500, 300)))
        assertTrue(sound.take(SAMPLE_RATE / 2).all { it.toInt() == 0 })
        assertTrue(sound.drop(SAMPLE_RATE / 2).take(SAMPLE_RATE / 10).any { abs(it.toInt()) > 1000 })
        assertEquals(0, mix(piano, emptyList()).size)
    }
}
