"""Builds the app's instrument samples.

Piano, cello, clarinet and trumpet come from the CC0 VSCO 2 Community Edition recordings.
The guitar is generated here with the Karplus-Strong plucked-string method.

Usage: python3 tools/make_sounds.py <path to VSCO-2-CE> <output folder>
Needs ffmpeg and numpy. Output files are named after the MIDI note they sound.
"""
import re
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

RATE = 44100
SECONDS = 3.0
KEYS = {name: i for i, name in enumerate(["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"])}


def load(path):
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", str(path), "-t", "6", "-ac", "1",
         "-ar", str(RATE), "-f", "f32le", "-"],
        check=True, capture_output=True).stdout
    return np.frombuffer(raw, dtype="<f4").copy()


def cents_off(audio, midi):
    """How far the recording is from its pitch, in cents, judged from the first overtones together.

    A single partial isn't enough: with vibrato or several players its peak can be half a semitone off.
    """
    part = audio[RATE // 10: RATE // 10 + RATE * 3 // 2]
    part = part * np.hanning(len(part))
    spectrum = np.abs(np.fft.rfft(part, 2 ** 19))
    freqs = np.fft.rfftfreq(2 ** 19, 1 / RATE)
    want = 440 * 2 ** ((midi - 69) / 12)
    cents = np.arange(-160, 161)
    blur = np.exp(-0.5 * (np.arange(-45, 46) / 15) ** 2)
    total = np.zeros(len(cents))
    for overtone in range(1, 6):
        level = np.interp(want * overtone * 2 ** (cents / 1200), freqs, spectrum)
        total += np.convolve(level, blur, "same")
    inside = slice(30, -30)
    return cents[inside][np.argmax(total[inside])]


def save(audio, midi, target):
    start = max(0, int(np.argmax(np.abs(audio) > 0.02 * np.abs(audio).max())) - 60)
    audio = audio[start: start + int(RATE * SECONDS * 1.03)]
    off = cents_off(audio, midi)
    # Retune so every recording is exactly in equal temperament.
    audio = np.interp(np.arange(0, len(audio) - 1, 2 ** (-off / 1200)), np.arange(len(audio)), audio)
    audio = audio[: int(RATE * SECONDS)]
    audio *= 0.11 / np.sqrt(np.mean(audio[: RATE] ** 2))
    audio /= max(1.0, np.abs(audio).max() / 0.95)
    audio[:40] *= np.linspace(0, 1, 40)
    audio[-RATE // 2:] *= np.linspace(1, 0, RATE // 2)
    target.mkdir(parents=True, exist_ok=True)
    with wave.open(str(target / f"{midi}.wav"), "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(RATE)
        out.writeframes((audio * 32767).astype("<i2").tobytes())
    print(f"{target.name} {midi}: was {off:+.1f} cents, now {cents_off(audio, midi):+.1f}, {len(audio) / RATE:.1f} s")


def pluck(midi):
    """A nylon-like string: filtered noise circulating in a delay line that loses its highs."""
    freq = 440 * 2 ** ((midi - 69) / 12)
    size = int(RATE / freq - 0.5)
    noise = np.random.default_rng(midi).uniform(-1, 1, size)
    kernel = np.hanning(9)
    line = np.convolve(np.tile(noise, 3), kernel / kernel.sum(), "same")[size: 2 * size]
    line -= line.mean()
    # Plucking a fifth of the way along the string thins out every fifth overtone.
    line = line - 0.8 * np.roll(line, size // 5)
    loss = 0.5 ** (size / RATE / 1.1)
    out = []
    for _ in range(int(RATE * (SECONDS + 0.3) / size) + 1):
        out.append(line)
        line = loss * 0.5 * (line + np.roll(line, 1))
    return np.concatenate(out)


def main(library, target):
    for midi in range(45, 94, 4):
        save(load(library / f"Keys/Upright Piano/Player_dyn2_rr1_{(midi - 21) // 2:03d}.wav"), midi, target / "piano")
    recordings = [
        ("trumpet", "Brass/Trumpet/sus/*_v1_*.wav"),
        ("clarinet", "Woodwinds/Clarinet/susLong/*_v2_*.wav"),
        ("cello", "Strings/Cello Section/susvib/*_v3_1.wav"),
    ]
    for name, pattern in recordings:
        for path in sorted(library.glob(pattern)):
            key, octave = re.search(r"_([A-G]#?)(\d)_", path.name).groups()
            midi = 12 * (int(octave) + 2) + KEYS[key]  # This library calls middle C "C3".
            # The cello E wavers too much between the players to be a clear pitch; its neighbours cover it.
            if midi >= 41 and (name, midi) != ("cello", 64):
                save(load(path), midi, target / name)
    for midi in range(45, 94, 4):
        save(pluck(midi), midi, target / "guitar")


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
