"""Builds the app's piano samples from the CC0 VSCO 2 CE "Upright Piano" recordings.

Usage: python3 tools/make_piano.py <path to "Keys/Upright Piano"> <output folder>
Needs ffmpeg and numpy. Output files are named after the MIDI note they sound.
"""
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

RATE = 44100
SECONDS = 3.5
NOTES = range(45, 94, 4)


def load(path):
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", str(path), "-t", "6", "-ac", "1",
         "-ar", str(RATE), "-f", "f32le", "-"],
        check=True, capture_output=True).stdout
    return np.frombuffer(raw, dtype="<f4").copy()


def cents_off(audio, midi):
    """How far the strongest partial near the expected pitch is from it, in cents."""
    part = audio[RATE // 5: RATE // 5 + RATE * 2] * np.hanning(RATE * 2)
    spectrum = np.abs(np.fft.rfft(part, 2 ** 19))
    freqs = np.fft.rfftfreq(2 ** 19, 1 / RATE)
    want = 440 * 2 ** ((midi - 69) / 12)
    near = (freqs > want / 1.12) & (freqs < want * 1.12)
    return 1200 * np.log2(freqs[near][np.argmax(spectrum[near])] / want)


def main(source, target):
    target.mkdir(parents=True, exist_ok=True)
    for midi in NOTES:
        audio = load(source / f"Player_dyn2_rr1_{(midi - 21) // 2:03d}.wav")
        start = max(0, int(np.argmax(np.abs(audio) > 0.02 * np.abs(audio).max())) - 60)
        audio = audio[start: start + int(RATE * SECONDS)]
        off = cents_off(audio, midi)
        # Retune so every key is exactly in equal temperament.
        ratio = 2 ** (-off / 1200)
        audio = np.interp(np.arange(0, len(audio) - 1, ratio), np.arange(len(audio)), audio)
        rms = np.sqrt(np.mean(audio[: RATE] ** 2))
        audio *= 0.11 / rms
        audio /= max(1.0, np.abs(audio).max() / 0.95)
        audio[:40] *= np.linspace(0, 1, 40)
        audio[-RATE // 2:] *= np.linspace(1, 0, RATE // 2)
        with wave.open(str(target / f"{midi}.wav"), "wb") as out:
            out.setnchannels(1)
            out.setsampwidth(2)
            out.setframerate(RATE)
            out.writeframes((audio * 32767).astype("<i2").tobytes())
        print(f"{midi}: was {off:+.1f} cents, now {cents_off(audio, midi):+.1f}, peak {np.abs(audio).max():.2f}")


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
