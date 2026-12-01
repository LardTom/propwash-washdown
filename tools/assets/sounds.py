import sys
from pathlib import Path

import numpy as np
import soundfile as sf

REPO = Path(__file__).resolve().parents[2]
SOUNDS = REPO / "common/src/main/resources/assets/washdown/sounds"
RATE = 44100
SECONDS = 2.0
SEED = 20261130


def periodic_noise(n, rng, low, high, tilt=0.0):
    spectrum = np.zeros(n // 2 + 1, dtype=complex)
    freqs = np.fft.rfftfreq(n, 1.0 / RATE)
    band = (freqs >= low) & (freqs <= high)
    weight = np.where(band, 1.0, 0.0) * np.power(np.maximum(freqs, 1.0), tilt)
    edge = 0.15
    weight *= np.clip((freqs - low * (1 - edge)) / (low * edge + 1e-9), 0, 1) * np.clip((high * (1 + edge) - freqs) / (high * edge + 1e-9), 0, 1)
    spectrum[:] = weight * np.exp(1j * rng.uniform(0, 2 * np.pi, len(freqs)))
    out = np.fft.irfft(spectrum, n)
    return out / (np.abs(out).max() + 1e-12)


def loop_tone(n, freq, phase=0.0):
    t = np.arange(n) / RATE
    cycles = round(freq * SECONDS)
    return np.sin(2 * np.pi * cycles / SECONDS * t + phase)


def pump(rng):
    n = int(RATE * SECONDS)
    t = np.arange(n) / RATE
    stroke = 72.0
    body = 0.55 * loop_tone(n, stroke) + 0.25 * loop_tone(n, stroke * 2, 0.4) + 0.12 * loop_tone(n, stroke * 3, 1.1)
    motor = 0.3 * loop_tone(n, 24.0) + 0.15 * loop_tone(n, 48.0, 0.7)
    pulse_cycles = round(stroke * SECONDS)
    pulse = 0.5 + 0.5 * np.cos(2 * np.pi * pulse_cycles / SECONDS * t)
    clatter = periodic_noise(n, rng, 600, 4000) * pulse ** 6 * 0.35
    rumble = periodic_noise(n, rng, 40, 400, -0.5) * 0.25
    mix = body * (0.7 + 0.3 * pulse) + motor + clatter + rumble
    return mix / np.abs(mix).max() * 0.7


def jet(rng):
    n = int(RATE * SECONDS)
    t = np.arange(n) / RATE
    hiss = periodic_noise(n, rng, 1200, 11000, -0.3)
    body = periodic_noise(n, rng, 200, 1500, -0.8) * 0.45
    wobble = 1.0 + 0.08 * loop_tone(n, 3.5) + 0.05 * loop_tone(n, 7.0, 0.9)
    mix = (hiss + body) * wobble
    return mix / np.abs(mix).max() * 0.6


def write(name, data):
    SOUNDS.mkdir(parents=True, exist_ok=True)
    path = SOUNDS / f"{name}.ogg"
    sf.write(path, data.astype(np.float32), RATE, format="OGG", subtype="VORBIS")
    back, rate = sf.read(path, dtype="float32", always_2d=True)
    seam = abs(float(back[0, 0] - back[-1, 0]))
    print(f"{path.name}: {len(back)} Proben bei {rate} Hz, mono, Spitze {np.abs(back).max():.2f}, Nahtsprung {seam:.4f}")


def main():
    rng = np.random.default_rng(SEED)
    write("water_pump", pump(rng))
    write("water_jet", jet(rng))
    return 0


if __name__ == "__main__":
    sys.exit(main())
