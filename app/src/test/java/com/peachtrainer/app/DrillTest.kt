package com.peachtrainer.app

import com.peachtrainer.app.lessons.Ask
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.music.Octave
import com.peachtrainer.app.music.Play
import com.peachtrainer.app.music.Prompt
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.music.Written
import com.peachtrainer.app.training.Drill
import com.peachtrainer.app.training.LessonSource
import com.peachtrainer.app.training.Mastery
import com.peachtrainer.app.training.PlacementSource
import com.peachtrainer.app.training.PlannedSource
import com.peachtrainer.app.training.Question
import com.peachtrainer.app.training.SkillProgress
import com.peachtrainer.app.training.planSession
import com.peachtrainer.app.training.starsFor
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrillTest {
    private val lesson = Lesson("test", Skill.NOTES, newItems = listOf("4"), items = listOf("0", "4", "7"), yesNoQuestions = 6)

    private fun drill(lesson: Lesson = this.lesson, seed: Int = 1, score: (String) -> Double = { 0.0 }) =
        Drill(LessonSource(lesson, score, random = Random(seed)), Random(seed))

    @Test
    fun `yes or no questions come first, then choices`() {
        val questions = drill().runAll().answers.map { it.question }
        assertEquals(20, questions.size)
        assertTrue(questions.take(6).all { it is Question.YesNo })
        assertTrue(questions.drop(6).all { it is Question.Choice })
    }

    @Test
    fun `only the lesson's items are asked, never three times in a row`() {
        repeat(50) { seed ->
            val asked = drill(seed = seed).runAll().answers.map { it.item }
            assertTrue(asked.all { it in lesson.items })
            assertFalse(asked.windowed(3).any { it.toSet().size == 1 })
        }
    }

    private fun assertNoRepeats(run: Drill, seed: Int) {
        val random = Random(seed)
        while (run.current != null) {
            run.answer(correctly = random.nextInt(4) > 0)
            run.advance()
        }
        val heard = run.answers.map { it.question.pictureOf(it.question.sounding) ?: it.question.soundOf(it.question.sounding) }
        assertFalse("${run.answers.first().question.lesson.id}, seed $seed", heard.zipWithNext().any { (a, b) -> a == b })
    }

    @Test
    fun `no lesson plays exactly the same thing twice in a row`() {
        for (shipped in shippedLessons.values.flatten()) {
            repeat(20) { seed -> assertNoRepeats(drill(shipped, seed), seed) }
        }
        val twoNotes = lesson.copy(items = listOf("0", "7"), newItems = emptyList(), yesNoQuestions = 0)
        repeat(200) { seed -> assertNoRepeats(drill(twoNotes, seed), seed) }
    }

    @Test
    fun `the session and the placement test never play exactly the same thing twice in a row`() {
        val lessons = earLessons
        repeat(200) { seed ->
            // One octave only, so that a note can't come back in another one.
            val progress = lessons.mapValues { (_, path) ->
                val low = path.map { it.copy(octaves = listOf(Octave.MIDDLE)) }
                val done = 1 + seed % (low.size - 1)
                SkillProgress(low.take(done), low[done], emptyMap())
            }
            for (skills in listOf(progress, progress.filterKeys { it == Skill.NOTES })) {
                assertNoRepeats(Drill(PlannedSource(planSession(skills, 0, random = Random(seed)), Random(seed)), Random(seed)), seed)
            }
            val checkpoints = progress.mapValues { (_, state) -> state.done.filter { it.checkpoint } }.filterValues { it.isNotEmpty() }
            if (checkpoints.isNotEmpty()) assertNoRepeats(Drill(PlacementSource(checkpoints, Random(seed)), Random(seed)), seed)
        }
    }

    @Test
    fun `one possible sound still makes a full drill`() {
        val single = lesson.copy(items = listOf("0"), newItems = emptyList(), yesNoQuestions = 0)
        assertEquals(20, drill(single).runAll().answers.size)
    }

    @Test
    fun `the same note may follow in another octave`() {
        val run = drill(lesson.copy(octaves = Octave.entries, yesNoQuestions = 0)).runAll()
        assertTrue(run.answers.zipWithNext().any { (a, b) -> a.item == b.item })
    }

    @Test
    fun `new and weak items come up more often`() {
        val counts = mutableMapOf<String, Int>()
        repeat(200) { seed ->
            drill(seed = seed, score = { if (it == "0") 0.0 else 1.0 }).runAll().answers.forEach { counts.merge(it.item, 1, Int::plus) }
        }
        assertTrue("new item 4 beats the mastered 7", counts.getValue("4") > counts.getValue("7"))
        assertTrue("weak item 0 beats the mastered 7", counts.getValue("0") > counts.getValue("7"))
    }

    @Test
    fun `a missed item comes back after two other questions`() {
        repeat(30) { seed ->
            val run = drill(lesson.copy(yesNoQuestions = 0, octaves = Octave.entries), seed)
            val missed = run.answer(correctly = false).item
            repeat(2) {
                run.advance()
                run.answer(correctly = true)
            }
            run.advance()
            assertEquals(missed, run.current!!.sounding)
        }
    }

    @Test
    fun `every shipped lesson runs from start to end`() {
        for (shipped in shippedLessons.values.flatten()) {
            val run = drill(shipped).runAll { it.prompt.root % 3 != 0 }
            assertEquals(shipped.id, shipped.questions, run.answers.size)
            val yesNo = run.answers.map { it.question }.filterIsInstance<Question.YesNo>()
            if (shipped.items.size == 1) {
                assertTrue(shipped.id, yesNo.any { it.answerIsYes } && yesNo.any { !it.answerIsYes })
            }
            for (answer in run.answers) assertTrue(shipped.id, answer.question.soundOf(answer.item).isNotEmpty())
        }
    }

    @Test
    fun `finding is a real choice between different pictures`() {
        for (shipped in shippedLessons.values.flatten().filter { it.skill.isSeen && Ask.FIND in it.ask }) repeat(5) { seed ->
            for (question in drill(shipped, seed).runAll().answers.map { it.question }.filterIsInstance<Question.Find>()) {
                if (shipped.skill == Skill.FRETBOARD) continue
                val pictures = question.pictures.map { checkNotNull(question.pictureOf(it)) }
                assertTrue("${shipped.id} ${question.pictures}", pictures.size >= 3 && pictures.toSet().size == pictures.size)
                assertTrue(question.sounding in question.pictures)
            }
        }
    }

    private fun lookOf(question: Question, id: String) = question.skill.item(id).look

    @Test
    fun `a sharp or flat never gives a written note away`() {
        val oneSharp = Lesson("custom", Skill.READING, items = listOf("C", "E", "G", "C#"), ask = Ask.entries, yesNoQuestions = 4)
        for (lesson in shippedLessons.getValue(Skill.READING) + oneSharp) repeat(20) { seed ->
            for (answer in drill(lesson, seed).runAll().answers) {
                val question = answer.question
                val alike = question.options.count { it.look == lookOf(question, question.sounding) }
                when (question) {
                    is Question.Find -> assertEquals("${lesson.id} ${question.pictures}", question.pictures.size, alike)
                    is Question.Choice -> assertTrue("${lesson.id} ${question.sounding}", alike >= 3)
                    is Question.Build -> error("Nothing is built here")
                    is Question.YesNo -> assertEquals(lesson.id, lookOf(question, question.asked), lookOf(question, question.sounding))
                }
            }
        }
    }

    @Test
    fun `the picture to find doesn't stand out if the lesson has others like it`() {
        for (lesson in shippedLessons.values.flatten().filter { it.skill.isSeen && Ask.FIND in it.ask }) repeat(10) { seed ->
            for (question in drill(lesson, seed).runAll().answers.map { it.question }.filterIsInstance<Question.Find>()) {
                val look = lookOf(question, question.sounding)
                if (question.pictures.isEmpty() || lesson.choices(question.sounding).count { it.look == look } < 2) continue
                assertTrue("${lesson.id} ${question.sounding} in ${question.pictures}", question.pictures.count { lookOf(question, it) == look } >= 2)
            }
        }
    }

    private fun build(skill: Skill, item: String, start: Written, play: Play = Play.UP) =
        Question.Build(shippedLessons.getValue(skill).last(), item, Prompt(start.midi, play, start = start))

    @Test
    fun `an interval is one key in the right direction`() {
        val eFlat = Written(30, -1)
        val up = build(Skill.BUILD_INTERVALS, "m3", eFlat)
        assertEquals(mapOf(66 to Written(32, -1)), up.wanted)
        assertTrue(up.isAnswer(setOf(66)))
        assertEquals("M3", up.mistakenFor(setOf(67)))
        assertNull(up.mistakenFor(setOf(60)))
        val down = build(Skill.BUILD_INTERVALS, "m3", Written(37, -1), Play.DOWN)
        assertEquals(setOf(72), down.wanted.keys)
        assertFalse(down.isAnswer(setOf(60)))
        // The same key has two names, and each is right for its own question.
        assertTrue(build(Skill.BUILD_INTERVALS, "A4", Written(28)).isAnswer(setOf(66)))
        assertTrue(build(Skill.BUILD_INTERVALS, "d5", Written(28)).isAnswer(setOf(66)))
    }

    @Test
    fun `a chord needs all of its notes, in any octave`() {
        val minorSeventh = build(Skill.BUILD_CHORDS, "m7", Written(28))
        assertEquals(setOf(60, 63, 67, 70), minorSeventh.wanted.keys)
        assertTrue(minorSeventh.isAnswer(setOf(60, 63, 67, 70)))
        assertTrue(minorSeventh.isAnswer(setOf(72, 60, 75, 67, 70)))
        assertFalse(minorSeventh.isAnswer(setOf(60, 63, 67)))
        assertFalse(minorSeventh.isAnswer(setOf(60, 63, 67, 70, 62)))
        assertEquals("minor", minorSeventh.mistakenFor(setOf(60, 63, 67)))
        assertNull(minorSeventh.mistakenFor(setOf(60, 61)))
    }

    @Test
    fun `whatever has to be built fits on the keys that are shown`() {
        for (skill in listOf(Skill.BUILD_INTERVALS, Skill.BUILD_CHORDS)) for (lesson in shippedLessons.getValue(skill)) repeat(20) { seed ->
            for (question in drill(lesson, seed).runAll().answers.map { it.question as Question.Build }) {
                val what = "${lesson.id} ${question.sounding} ${question.prompt}"
                assertTrue(what, question.prompt.start.midi in question.keys && question.wanted.keys.all { it in question.keys })
                assertEquals(what, question.item.wanted(question.prompt).size, question.wanted.size)
                assertTrue(what, question.wanted.all { (midi, note) -> (note.midi - midi) % 12 == 0 && abs(note.alter) <= 2 })
                assertTrue(what, question.isAnswer(question.wanted.keys))
            }
        }
    }

    @Test
    fun `stars follow the pass mark`() {
        assertEquals(listOf(0, 1, 1, 2, 2, 3), listOf(79, 80, 89, 90, 99, 100).map { starsFor(it, 80) })
    }

    @Test
    fun `mastery needs evidence, forgets old mistakes and fades`() {
        val day = TimeUnit.DAYS.toMillis(1)
        assertEquals(0.2, Mastery().after(true, now = 0).score(0), 1e-9)
        val recovered = (1..20).fold(Mastery().after(false, 0)) { m, _ -> m.after(true, 0) }
        assertEquals(1.0, recovered.score(3 * day), 1e-9)
        assertEquals(0.9, recovered.score(8 * day), 1e-9)
        assertEquals(0.5, recovered.score(400 * day), 1e-9)
    }

    private val checkpoints = shippedLessons.mapValues { (_, path) -> path.filter { it.checkpoint } }

    @Test
    fun `a beginner's placement test is short and passes nothing`() {
        val source = PlacementSource(checkpoints)
        val run = Drill(source).runAll { false }
        assertEquals(2 * Skill.entries.size, run.answers.size)
        assertTrue(source.passed.isEmpty())
    }

    @Test
    fun `an expert's placement test passes every checkpoint`() {
        val source = PlacementSource(checkpoints)
        val run = Drill(source).runAll { true }
        assertEquals(source.length, run.answers.size)
        assertEquals(checkpoints.mapValues { it.value.last() }, source.passed)
    }

    @Test
    fun `placement stops at the first hard checkpoint of each trainer`() {
        val source = PlacementSource(checkpoints)
        val firsts = checkpoints.values.map { it.first() }
        Drill(source).runAll { question -> question.lesson in firsts }
        assertEquals(checkpoints.mapValues { it.value.first() }, source.passed)
    }

    private fun progress(done: Int, mastery: Map<String, Mastery> = emptyMap()) = earLessons.mapValues { (_, path) ->
        SkillProgress(path.take(done), path.getOrNull(done), mastery)
    }

    @Test
    fun `today's session mixes trainers and brings one new sound`() {
        repeat(30) { seed ->
            val topics = planSession(progress(done = 4), now = 0, random = Random(seed))
            assertEquals(20, topics.size)
            assertEquals(earLessons.keys, topics.map { it.lesson.skill }.toSet())
            val fresh = topics.filter { it.item in it.lesson.newItems && it.lesson == shippedLessons.getValue(it.lesson.skill)[4] }
            assertTrue("one lesson at most is new", fresh.map { it.lesson }.toSet().size <= 1)
        }
    }

    @Test
    fun `today's session works for a beginner and at the end of the path`() {
        val first = planSession(progress(done = 0), now = 0)
        assertEquals(20, first.size)
        assertTrue(first.all { it.yesNo })
        val last = planSession(progress(done = 99), now = 0)
        assertEquals(20, last.size)
        assertTrue(planSession(emptyMap(), 0).isEmpty())
        assertNull(Drill(PlannedSource(emptyList())).current)
    }

    @Test
    fun `today's session prefers weak items`() {
        val strong = (1..20).fold(Mastery()) { m, _ -> m.after(true, 1000) }
        val path = shippedLessons.getValue(Skill.NOTES)
        val white = path.indexOfFirst { it.id == "notes-check-white" }
        val known = path[white].items.associateWith { if (it == "11") Mastery().after(false, 1000) else strong }
        val counts = (0 until 40).flatMap { seed ->
            planSession(mapOf(Skill.NOTES to SkillProgress(path.take(white + 1), null, known)), 1000, random = Random(seed))
        }.groupingBy { it.item }.eachCount()
        assertEquals("11", counts.maxBy { it.value }.key)
    }
}
