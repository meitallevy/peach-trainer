package com.peachtrainer.app.training

import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/** How well one sound is known, from its latest answers. */
data class Mastery(
    /** The newest answer is the lowest bit; 1 means correct. */
    val history: Int = 0,
    /** How many answers [history] holds, at most [WINDOW]. */
    val answers: Int = 0,
    val lastPracticedAt: Long = 0,
) {
    fun after(correct: Boolean, now: Long) = Mastery(
        history = ((history shl 1) or (if (correct) 1 else 0)) and WINDOW_MASK,
        answers = min(answers + 1, WINDOW),
        lastPracticedAt = now,
    )

    /** From 0 to 1. A sound needs a few answers before it can score high, and fades when unused. */
    fun score(now: Long): Double {
        if (answers == 0) return 0.0
        val accuracy = Integer.bitCount(history).toDouble() / max(answers, ENOUGH_ANSWERS)
        val daysAway = TimeUnit.MILLISECONDS.toDays(max(0, now - lastPracticedAt))
        val fading = max(LOWEST_FADE, 1 - FADE_PER_DAY * max(0, daysAway - DAYS_BEFORE_FADING))
        return accuracy * fading
    }

    companion object {
        const val WINDOW = 20
        private const val WINDOW_MASK = (1 shl WINDOW) - 1
        private const val ENOUGH_ANSWERS = 5
        private const val DAYS_BEFORE_FADING = 3
        private const val FADE_PER_DAY = 0.02
        private const val LOWEST_FADE = 0.5
    }
}
