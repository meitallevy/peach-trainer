package com.peachtrainer.app.sound

import kotlin.math.abs
import kotlin.math.pow

data class NoteEvent(val midi: Int, val startMs: Int, val lengthMs: Int, val volume: Float = 1f)

/** Recorded notes, keyed by the MIDI note each recording sounds. All are mono at [SAMPLE_RATE]. */
class Instrument(private val recordings: Map<Int, ShortArray>) {
    init {
        require(recordings.isNotEmpty())
    }

    fun nearest(midi: Int): Pair<Int, ShortArray> =
        recordings.entries.minBy { abs(it.key - midi) }.toPair()
}

/** Mixes single recorded notes into one sound, shifting the nearest recording to each pitch. */
fun mix(instrument: Instrument, events: List<NoteEvent>): ShortArray {
    if (events.isEmpty()) return ShortArray(0)
    val total = events.maxOf { it.startMs + it.lengthMs + RELEASE_MS }.msToFrames()
    val out = FloatArray(total)
    for (event in events) {
        val (root, recording) = instrument.nearest(event.midi)
        val step = 2.0.pow((event.midi - root) / 12.0)
        val start = event.startMs.msToFrames()
        val hold = event.lengthMs.msToFrames()
        val release = RELEASE_MS.msToFrames()
        for (i in 0 until hold + release) {
            val position = i * step
            val index = position.toInt()
            if (index + 1 >= recording.size) break
            val between = (position - index).toFloat()
            val sample = recording[index] * (1 - between) + recording[index + 1] * between
            val fade = if (i < hold) 1f else 1f - (i - hold).toFloat() / release
            out[start + i] += sample * fade * event.volume
        }
    }
    val peak = out.maxOf { abs(it) }
    val gain = if (peak > MAX_LEVEL) MAX_LEVEL / peak else 1f
    return ShortArray(total) { (out[it] * gain).toInt().toShort() }
}

const val SAMPLE_RATE = 44_100
private const val RELEASE_MS = 120
private const val MAX_LEVEL = 31_000f

private fun Int.msToFrames(): Int = (this.toLong() * SAMPLE_RATE / 1000).toInt()
