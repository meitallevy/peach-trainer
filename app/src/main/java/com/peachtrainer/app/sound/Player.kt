package com.peachtrainer.app.sound

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class Timbre(val label: String, val folder: String) {
    PIANO("Piano", "piano"),
    GUITAR("Guitar", "guitar"),
    CELLO("Cello", "cello"),
    CLARINET("Clarinet", "clarinet"),
    TRUMPET("Trumpet", "trumpet"),
}

interface SoundPlayer {
    /** Plays the notes and returns when they have finished. Cancelling stops the sound. */
    suspend fun play(events: List<NoteEvent>, timbre: Timbre)
}

class SamplePlayer(private val assets: AssetManager) : SoundPlayer {
    private val loaded = mutableMapOf<Timbre, Instrument>()
    private val loading = Mutex()

    override suspend fun play(events: List<NoteEvent>, timbre: Timbre) = withContext(Dispatchers.Default) {
        val sound = mix(instrument(timbre), events)
        if (sound.isEmpty()) return@withContext
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(sound.size * 2)
            .build()
        try {
            track.write(sound, 0, sound.size)
            track.play()
            delay(sound.size * 1000L / SAMPLE_RATE)
        } finally {
            track.release()
        }
    }

    private suspend fun instrument(timbre: Timbre): Instrument = loading.withLock {
        loaded.getOrPut(timbre) { withContext(Dispatchers.IO) { loadInstrument(assets, "sounds/${timbre.folder}") } }
    }
}

fun loadInstrument(assets: AssetManager, folder: String): Instrument = Instrument(
    assets.list(folder).orEmpty().associate { file ->
        val bytes = assets.open("$folder/$file").use { it.readBytes() }
        file.substringBefore('.').toInt() to wavSamples(bytes)
    },
)

/** Reads 16-bit mono samples out of a WAV file. */
fun wavSamples(bytes: ByteArray): ShortArray {
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    var position = 12
    while (position + 8 <= bytes.size) {
        val id = String(bytes, position, 4, Charsets.US_ASCII)
        val size = buffer.getInt(position + 4)
        if (id == "data") {
            buffer.position(position + 8)
            return ShortArray(size / 2) { buffer.short }
        }
        position += 8 + size + size % 2
    }
    error("No sound data in WAV file")
}
