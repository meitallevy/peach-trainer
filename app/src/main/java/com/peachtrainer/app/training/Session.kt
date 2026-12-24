package com.peachtrainer.app.training

import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.music.Skill
import kotlin.random.Random

/** What today's session needs to know about one trainer. */
data class SkillProgress(
    /** Finished or skipped lessons, in path order. */
    val done: List<Lesson>,
    /** The first lesson that isn't done, if any. */
    val next: Lesson?,
    val mastery: Map<String, Mastery>,
)

/**
 * Picks the questions for today's session: about half weak items, a third that haven't been heard
 * for the longest time, and one new sound. Trainers take turns, so no session is about one of them only.
 */
fun planSession(
    progress: Map<Skill, SkillProgress>,
    now: Long,
    length: Int = 20,
    random: Random = Random.Default,
): List<Topic> {
    val newSound = progress.values
        .mapNotNull { state -> state.next?.takeIf { it.newItems.isNotEmpty() } }
        .randomOrNull(random)
    val known = progress.values.map { state ->
        // The latest lesson that teaches an item decides how it is played.
        state.done.flatMap { lesson -> lesson.asked.map { it to lesson } }.toMap()
            .map { (item, lesson) -> Candidate(Topic(lesson, item, yesNo = false), state.mastery[item] ?: Mastery()) }
            // Only one possible answer isn't a question.
            .map { if (it.topic.lesson.asked.size == 1) it.copy(topic = it.topic.copy(yesNo = true)) else it }
    }.filter { it.isNotEmpty() }

    if (known.isEmpty()) {
        // Nothing learned yet: meet the first sounds of every trainer.
        val firsts = progress.values.mapNotNull { it.next }
        if (firsts.isEmpty()) return emptyList()
        return List(length) { i ->
            val lesson = firsts[i % firsts.size]
            Topic(lesson, lesson.asked.random(random), yesNo = true)
        }
    }

    val newCount = if (newSound == null) 0 else length / 5
    val oldCount = length * 3 / 10
    val weak = takeTurns(
        known.map { items ->
            // Only the weakest third, so that they really come up more often than the rest.
            items.shuffled(random).sortedBy { it.mastery.score(now) }.take(maxOf(2, items.size / 3))
        },
        length - newCount - oldCount,
    )
    val old = takeTurns(known.map { items -> items.shuffled(random).sortedBy { it.mastery.lastPracticedAt } }, oldCount)
    val review = (weak + old).shuffled(random).spreadOut()
    if (newSound == null) return review

    // The new sound starts with yes/no questions and is spaced out over the session.
    val items = newSound.newItems
    val fresh = List(newCount) { i -> Topic(newSound, items[i % items.size], yesNo = i < newCount / 2 || newSound.asked.size == 1) }
    val gap = review.size / newCount
    return review.chunked(gap).flatMapIndexed { i, chunk -> chunk + listOfNotNull(fresh.getOrNull(i)) }
}

private data class Candidate(val topic: Topic, val mastery: Mastery)

/** One from each list in turn, starting over when a list runs out. */
private fun takeTurns(lists: List<List<Candidate>>, count: Int): List<Topic> =
    List(count) { i ->
        val list = lists[i % lists.size]
        list[(i / lists.size) % list.size].topic
    }

/** Moves equal neighbours apart where that is possible. */
private fun List<Topic>.spreadOut(): List<Topic> {
    val left = toMutableList()
    val result = mutableListOf<Topic>()
    while (left.isNotEmpty()) {
        val i = left.indexOfFirst { it != result.lastOrNull() }.coerceAtLeast(0)
        result += left.removeAt(i)
    }
    return result
}
