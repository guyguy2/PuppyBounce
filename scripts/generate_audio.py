#!/usr/bin/env python3
"""
Deterministic 22050 Hz 16-bit mono PCM WAV synthesizer for Puppy Bounce.
Generates:
  - 5 original 16-bit music tracks in app/src/main/assets/music/ (-6.0 dB peak)
  - 20 original 16-bit arcade SFX in app/src/main/assets/sfx/ (-0.7 dB peak)

Run via:
  uv run --no-project --with numpy --with scipy python3 scripts/generate_audio.py
"""

from __future__ import annotations

import os
import wave
import numpy as np
from scipy import signal

SR = 22050
MUSIC_PEAK = 10.0 ** (-6.0 / 20.0)  # ~0.5012 (-6.0 dB)
SFX_PEAK = 10.0 ** (-0.7 / 20.0)    # ~0.9226 (-0.7 dB)

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MUSIC_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "music")
SFX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sfx")


def midi_to_hz(note: float) -> float:
    return 440.0 * (2.0 ** ((note - 69.0) / 12.0))


def t_axis(dur_sec: float) -> np.ndarray:
    n = max(1, int(round(dur_sec * SR)))
    return np.arange(n, dtype=np.float64) / SR


def lowpass(x: np.ndarray, cutoff_hz: float, order: int = 3) -> np.ndarray:
    c = max(40.0, min(cutoff_hz, 0.45 * SR)) / (0.5 * SR)
    sos = signal.butter(order, c, btype="lowpass", output="sos")
    return signal.sosfilt(sos, x)


def highpass(x: np.ndarray, cutoff_hz: float, order: int = 3) -> np.ndarray:
    c = max(40.0, min(cutoff_hz, 0.45 * SR)) / (0.5 * SR)
    sos = signal.butter(order, c, btype="highpass", output="sos")
    return signal.sosfilt(sos, x)


def bandpass(x: np.ndarray, lo_hz: float, hi_hz: float, order: int = 3) -> np.ndarray:
    nyq = 0.5 * SR
    lo = max(30.0, min(lo_hz, nyq - 150.0)) / nyq
    hi = max(lo + 0.01, min(hi_hz, nyq - 60.0) / nyq)
    sos = signal.butter(order, [lo, hi], btype="bandpass", output="sos")
    return signal.sosfilt(sos, x)


def adsr(n: int, attack_s: float, decay_s: float, sustain: float, release_s: float) -> np.ndarray:
    env = np.ones(n, dtype=np.float64) * sustain
    a_n = min(n, max(1, int(round(attack_s * SR))))
    d_n = min(max(0, n - a_n), int(round(decay_s * SR)))
    r_n = min(n, max(1, int(round(release_s * SR))))
    env[:a_n] = np.linspace(0.0, 1.0, a_n)
    if d_n > 0:
        env[a_n : a_n + d_n] = np.linspace(1.0, sustain, d_n)
    env[-r_n:] *= np.linspace(1.0, 0.0, r_n)
    return env


def snes_lead(freq: float, dur: float, bright: float = 1.0) -> np.ndarray:
    t = t_axis(dur)
    vib = 1.0 + 0.004 * np.sin(2.0 * np.pi * 5.6 * t) * np.minimum(1.0, t / 0.12)
    phase = 2.0 * np.pi * np.cumsum(freq * vib) / SR
    # Warm 16-bit pulse + FM overtone
    wave_sig = (
        0.55 * np.sin(phase + 0.35 * bright * np.sin(2.0 * phase))
        + 0.30 * np.sign(np.sin(phase)) * 0.45
        + 0.15 * np.sin(3.0 * phase)
    )
    wave_sig = lowpass(wave_sig, min(0.42 * SR, freq * (4.5 + 2.0 * bright)))
    return wave_sig * adsr(len(t), 0.010, 0.07, 0.55, min(0.06, dur * 0.35))


def snes_celesta(freq: float, dur: float) -> np.ndarray:
    t = t_axis(dur)
    mod = 0.65 * np.exp(-t / 0.045) * np.sin(2.0 * np.pi * (freq * 3.0) * t)
    car = np.sin(2.0 * np.pi * freq * t + mod) + 0.30 * np.sin(2.0 * np.pi * freq * 2.0 * t)
    env = np.exp(-t / max(0.08, dur * 0.55)) * adsr(len(t), 0.004, 0.02, 0.8, 0.04)
    return car * env


def snes_pizzicato(freq: float, dur: float) -> np.ndarray:
    t = t_axis(dur)
    sig = (
        0.70 * np.sin(2.0 * np.pi * freq * t)
        + 0.35 * np.sin(2.0 * np.pi * 2.0 * freq * t) * np.exp(-t / 0.05)
        + 0.18 * np.sin(2.0 * np.pi * 3.0 * freq * t) * np.exp(-t / 0.025)
    )
    return sig * np.exp(-t / min(0.16, dur * 0.7)) * adsr(len(t), 0.004, 0.01, 1.0, 0.02)


def snes_bass(freq: float, dur: float) -> np.ndarray:
    t = t_axis(dur)
    tri = 2.0 * np.abs(2.0 * ((freq * t) % 1.0) - 1.0) - 1.0
    sig = 0.65 * np.sin(2.0 * np.pi * freq * t) + 0.35 * tri
    return lowpass(sig, freq * 3.2) * adsr(len(t), 0.006, 0.05, 0.65, 0.03)


def drum_kick(dur: float = 0.12) -> np.ndarray:
    t = t_axis(dur)
    f = 135.0 * ((48.0 / 135.0) ** (t / dur))
    ph = 2.0 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * np.exp(-t / 0.045)


def drum_brush(rng: np.random.Generator, dur: float = 0.07) -> np.ndarray:
    t = t_axis(dur)
    n = rng.standard_normal(len(t))
    return highpass(n, 2600.0) * np.exp(-t / 0.022) * 0.45


def place(buf: np.ndarray, src: np.ndarray, start_sec: float, gain: float = 1.0) -> None:
    idx = int(round(start_sec * SR))
    if idx >= len(buf) or idx + len(src) <= 0:
        return
    src_start = max(0, -idx)
    dst_start = max(0, idx)
    count = min(len(src) - src_start, len(buf) - dst_start)
    if count > 0:
        buf[dst_start : dst_start + count] += gain * src[src_start : src_start + count]


def sine_sweep(f_start: float, f_end: float, dur_sec: float) -> np.ndarray:
    t = t_axis(dur_sec)
    u = t / max(dur_sec, 1e-6)
    freq = f_start * ((f_end / f_start) ** u)
    phase = 2.0 * np.pi * np.cumsum(freq) / SR
    return np.sin(phase)


def save_wav(path: str, samples: np.ndarray, target_peak: float) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    # Remove DC offset, apply tiny edge fade first, then peak-normalize cleanly
    sig = samples.astype(np.float64) - np.mean(samples)
    fade = min(len(sig) // 10, int(0.004 * SR))
    if fade > 1:
        sig[:fade] *= np.linspace(0.0, 1.0, fade)
        sig[-fade:] *= np.linspace(1.0, 0.0, fade)
    peak = float(np.max(np.abs(sig)))
    if peak < 1e-9:
        sig = np.zeros_like(sig)
    else:
        sig = sig * (target_peak / peak)
    pcm = np.clip(np.round(sig * 32767.0), -32768, 32767).astype(np.int16)
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(pcm.tobytes())


# ---------------- 5 Original 16-Bit Music Tracks (-6.0 dB peak) ----------------

def build_title_meadow() -> np.ndarray:
    # Bright, cheerful 8-bar storybook meadow theme in C major at 128 BPM
    beat = 60.0 / 128.0
    total_beats = 32
    buf = np.zeros(int(round(total_beats * beat * SR)), dtype=np.float64)
    rng = np.random.default_rng(10)

    # Bar chords: C, F, G7, C, Am, F, G, C
    bass_roots = [48, 48, 53, 53, 55, 55, 48, 48, 45, 45, 53, 53, 55, 55, 48, 55]
    for i, root in enumerate(bass_roots):
        t0 = i * 2.0 * beat
        place(buf, snes_bass(midi_to_hz(root), 0.36), t0, 0.55)
        place(buf, snes_bass(midi_to_hz(root + 7), 0.28), t0 + beat, 0.42)
        place(buf, drum_kick(), t0, 0.38)
        place(buf, drum_brush(rng), t0 + beat, 0.25)

    melody = [
        (0.0, 72, 0.5), (0.5, 76, 0.5), (1.0, 79, 1.0), (2.0, 76, 0.5), (2.5, 74, 0.5), (3.0, 72, 1.0),
        (4.0, 77, 0.5), (4.5, 81, 0.5), (5.0, 79, 1.0), (6.0, 76, 0.5), (6.5, 74, 0.5), (7.0, 72, 1.0),
        (8.0, 74, 0.5), (8.5, 77, 0.5), (9.0, 79, 1.0), (10.0, 77, 0.5), (10.5, 76, 0.5), (11.0, 74, 1.0),
        (12.0, 72, 1.5), (13.5, 74, 0.5), (14.0, 76, 1.5), (15.5, 79, 0.5),
        (16.0, 81, 0.5), (16.5, 79, 0.5), (17.0, 76, 1.0), (18.0, 79, 0.5), (18.5, 76, 0.5), (19.0, 72, 1.0),
        (20.0, 77, 0.5), (20.5, 76, 0.5), (21.0, 74, 1.0), (22.0, 76, 0.5), (22.5, 74, 0.5), (23.0, 72, 1.0),
        (24.0, 74, 0.5), (24.5, 79, 0.5), (25.0, 83, 1.0), (26.0, 81, 0.5), (26.5, 79, 0.5), (27.0, 77, 1.0),
        (28.0, 76, 0.5), (28.5, 79, 0.5), (29.0, 84, 1.5), (30.5, 79, 0.5), (31.0, 72, 0.9),
    ]
    for b, note, dur_b in melody:
        place(buf, snes_lead(midi_to_hz(note), dur_b * beat * 0.92, 0.9), b * beat, 0.45)
        place(buf, snes_celesta(midi_to_hz(note + 12), dur_b * beat * 0.75), b * beat, 0.16)
    return buf


def build_tarantella_bounce(fast: bool = False) -> np.ndarray:
    # Original lively 6/8 Italian folk-inspired tarantella bounce theme (A minor / C major joyful swing)
    eighth = 0.145 if not fast else 0.125
    bars = 16
    total_steps = bars * 6
    buf = np.zeros(int(round(total_steps * eighth * SR)), dtype=np.float64)
    rng = np.random.default_rng(20 if not fast else 30)

    # 6/8 bounce accompaniment (oom-pah-pah oom-pah-pah)
    chords = [
        (45, [57, 60, 64]), (45, [57, 60, 64]),
        (48, [60, 64, 67]), (55, [59, 62, 67]),
        (53, [57, 60, 65]), (48, [60, 64, 67]),
        (52, [59, 64, 68]), (45, [57, 60, 64]),
        (48, [60, 64, 67]), (55, [59, 62, 67]),
        (53, [57, 60, 65]), (48, [60, 64, 67]),
        (50, [57, 62, 65]), (52, [59, 64, 68]),
        (45, [57, 60, 64]), (52, [59, 64, 68]),
    ]
    for bar, (bass_n, triad) in enumerate(chords):
        s0 = bar * 6
        place(buf, snes_bass(midi_to_hz(bass_n), eighth * 1.4), s0 * eighth, 0.56)
        place(buf, drum_kick(0.09), s0 * eighth, 0.35)
        for st in (s0 + 1, s0 + 2, s0 + 4, s0 + 5):
            for cn in triad:
                place(buf, snes_pizzicato(midi_to_hz(cn), eighth * 0.85), st * eighth, 0.15)
        place(buf, snes_bass(midi_to_hz(bass_n + 7), eighth * 1.1), (s0 + 3) * eighth, 0.45)
        place(buf, drum_brush(rng, 0.05), (s0 + 3) * eighth, 0.25)

    # Bouncy 6/8 original tarantella melody phrases
    phrase_a = [69, 72, 76, 77, 76, 72, 74, 76, 72, 71, 69, 67]
    phrase_b = [72, 76, 79, 81, 79, 76, 77, 79, 76, 74, 72, 71]
    phrase_c = [76, 79, 84, 83, 81, 79, 77, 79, 81, 79, 76, 72]
    phrase_d = [74, 77, 76, 74, 72, 71, 69, 72, 76, 79, 76, 72]
    full_seq = phrase_a + phrase_b + phrase_c + phrase_d + phrase_b + phrase_a + phrase_c + phrase_d

    for idx, note in enumerate(full_seq):
        t0 = idx * eighth
        n = note + (12 if (fast and idx >= 48) else 0)
        place(buf, snes_lead(midi_to_hz(n), eighth * 0.88, 1.15 if fast else 0.95), t0, 0.44)
        if idx % 3 == 0:
            place(buf, snes_celesta(midi_to_hz(n + 12), eighth * 1.5), t0, 0.16)
    return buf


def build_stage_clear_fanfare() -> np.ndarray:
    buf = np.zeros(int(round(2.4 * SR)), dtype=np.float64)
    notes = [
        (0.00, 72, 0.15), (0.14, 76, 0.15), (0.28, 79, 0.15),
        (0.42, 84, 0.42), (0.86, 79, 0.18), (1.06, 84, 0.95),
    ]
    for t0, n, d in notes:
        place(buf, snes_lead(midi_to_hz(n), d, 1.25), t0, 0.50)
        place(buf, snes_celesta(midi_to_hz(n + 12), d * 0.9), t0, 0.25)
        place(buf, snes_bass(midi_to_hz(n - 24), d), t0, 0.35)
    for chord_n in (60, 64, 67, 72):
        place(buf, snes_celesta(midi_to_hz(chord_n), 1.1), 1.06, 0.18)
    return buf


def build_naptime_lullaby() -> np.ndarray:
    # Cozy music-box & celesta lullaby in F major
    beat = 60.0 / 88.0
    buf = np.zeros(int(round(16.0 * beat * SR)), dtype=np.float64)
    melody = [
        (0.0, 69, 1.0), (1.0, 72, 1.0), (2.0, 77, 1.5), (3.5, 76, 0.5),
        (4.0, 74, 1.0), (5.0, 72, 1.0), (6.0, 69, 2.0),
        (8.0, 70, 1.0), (9.0, 74, 1.0), (10.0, 79, 1.5), (11.5, 77, 0.5),
        (12.0, 76, 1.0), (13.0, 72, 1.0), (14.0, 69, 2.0),
    ]
    for b, n, d in melody:
        place(buf, snes_celesta(midi_to_hz(n), d * beat * 1.1), b * beat, 0.55)
        place(buf, snes_pizzicato(midi_to_hz(n - 12), d * beat), b * beat, 0.22)
    return buf


# ---------------- 20 Original 16-Bit Arcade SFX (-0.7 dB peak) ----------------

def sfx_boing(base_hz: float, wide: bool = False) -> np.ndarray:
    dur = 0.28 if not wide else 0.34
    t = t_axis(dur)
    # Elastic cartoon spring twang + pitch hop
    freq = base_hz * (0.72 + 0.55 * (1.0 - np.exp(-t / 0.055))) * (1.0 + 0.07 * np.sin(2.0 * np.pi * 24.0 * t))
    ph = 2.0 * np.pi * np.cumsum(freq) / SR
    body = np.sin(ph) + 0.35 * np.sin(2.0 * ph)
    env = adsr(len(t), 0.004, 0.04, 0.55, 0.09)
    sig = body * env
    if wide:
        place(sig, snes_celesta(base_hz * 1.5, 0.24), 0.03, 0.45)
    return sig


def env_sweep(
    f_start: float,
    f_end: float,
    dur_sec: float,
    attack_s: float = 0.004,
    decay_s: float = 0.02,
    sustain: float = 0.5,
    release_s: float = 0.03,
) -> np.ndarray:
    sw = sine_sweep(f_start, f_end, dur_sec)
    return sw * adsr(len(sw), attack_s, decay_s, sustain, release_s)


def sfx_pup_window_hop() -> np.ndarray:
    return env_sweep(380.0, 680.0, 0.16, 0.005, 0.03, 0.4, 0.06)


def sfx_pup_happy_yip() -> np.ndarray:
    buf = np.zeros(int(round(0.24 * SR)), dtype=np.float64)
    y1 = env_sweep(520.0, 880.0, 0.075, 0.004, 0.02, 0.5, 0.03)
    y2 = env_sweep(640.0, 1080.0, 0.095, 0.004, 0.02, 0.5, 0.04)
    place(buf, y1, 0.0, 0.85)
    place(buf, y2, 0.095, 1.0)
    return buf


def sfx_wagon_snuggle_chime() -> np.ndarray:
    buf = np.zeros(int(round(0.36 * SR)), dtype=np.float64)
    for idx, n in enumerate((72, 76, 79, 84)):
        place(buf, snes_celesta(midi_to_hz(n), 0.22), idx * 0.045, 0.65)
    return buf


def sfx_mama_cheer_chord() -> np.ndarray:
    buf = np.zeros(int(round(0.45 * SR)), dtype=np.float64)
    for n in (60, 64, 67, 72, 76):
        place(buf, snes_lead(midi_to_hz(n), 0.38, 1.0), 0.0, 0.25)
        place(buf, snes_celesta(midi_to_hz(n + 12), 0.35), 0.02, 0.22)
    return buf


def sfx_combo_up_sparkle() -> np.ndarray:
    buf = np.zeros(int(round(0.32 * SR)), dtype=np.float64)
    for idx, n in enumerate((76, 79, 83, 88, 91)):
        place(buf, snes_celesta(midi_to_hz(n), 0.16), idx * 0.038, 0.55)
    return buf


def sfx_stage_clear_bark() -> np.ndarray:
    buf = np.zeros(int(round(0.38 * SR)), dtype=np.float64)
    place(buf, env_sweep(420.0, 760.0, 0.08, 0.003, 0.02, 0.5, 0.02), 0.0, 0.7)
    place(buf, env_sweep(500.0, 920.0, 0.09, 0.003, 0.02, 0.5, 0.03), 0.11, 0.85)
    place(buf, snes_celesta(midi_to_hz(84), 0.20), 0.18, 0.65)
    return buf


def sfx_flower_cushion_poof(rng: np.random.Generator) -> np.ndarray:
    # Soft pillowy low thump + gentle dandelion chime (100% cozy, zero harshness)
    dur = 0.28
    t = t_axis(dur)
    thump_raw = sine_sweep(210.0, 95.0, 0.14)
    thump = thump_raw * np.exp(-t[: len(thump_raw)] / 0.05)
    poof_noise = bandpass(rng.standard_normal(len(t)), 500.0, 1800.0) * np.exp(-t / 0.065) * 0.45
    buf = poof_noise.copy()
    place(buf, thump, 0.0, 0.90)
    place(buf, snes_celesta(midi_to_hz(79), 0.20), 0.03, 0.40)
    return buf


def sfx_pup_giggle_squeak() -> np.ndarray:
    buf = np.zeros(int(round(0.28 * SR)), dtype=np.float64)
    for idx, f0 in enumerate((620.0, 740.0, 860.0)):
        sw = env_sweep(f0, f0 * 1.28, 0.065, 0.004, 0.015, 0.45, 0.025)
        place(buf, sw, idx * 0.075, 0.75)
    return buf


def sfx_pup_scamper_paws(rng: np.random.Generator) -> np.ndarray:
    buf = np.zeros(int(round(0.30 * SR)), dtype=np.float64)
    for i in range(5):
        t = t_axis(0.035)
        tap = bandpass(rng.standard_normal(len(t)), 900.0, 2600.0) * np.exp(-t / 0.010)
        place(buf, tap, i * 0.055, 0.75)
    return buf


def sfx_cozy_yawn_zzz() -> np.ndarray:
    dur = 0.48
    sw = env_sweep(580.0, 290.0, dur, 0.04, 0.10, 0.45, 0.16)
    place(sw, snes_celesta(midi_to_hz(69), 0.35), 0.08, 0.28)
    return sw


def sfx_balloon_toss_whoosh(rng: np.random.Generator) -> np.ndarray:
    dur = 0.26
    t = t_axis(dur)
    noise = bandpass(rng.standard_normal(len(t)), 400.0, 2200.0)
    env = np.sin(np.pi * t / dur)
    return noise * env + 0.35 * sine_sweep(340.0, 720.0, dur) * env


def sfx_balloon_volley_bonk() -> np.ndarray:
    dur = 0.22
    t = t_axis(dur)
    # Hollow rubbery party-balloon boink!
    f = 320.0 + 210.0 * np.exp(-t / 0.03)
    ph = 2.0 * np.pi * np.cumsum(f) / SR
    return (np.sin(ph) + 0.25 * np.sin(2.5 * ph)) * np.exp(-t / 0.065)


def sfx_confetti_pop_cheer(rng: np.random.Generator) -> np.ndarray:
    buf = np.zeros(int(round(0.55 * SR)), dtype=np.float64)
    pop_t = t_axis(0.08)
    pop = sine_sweep(420.0, 90.0, 0.08) * np.exp(-pop_t / 0.025)
    burst_t = t_axis(0.22)
    burst = highpass(rng.standard_normal(len(burst_t)), 1200.0) * np.exp(-burst_t / 0.05)
    place(buf, pop, 0.0, 0.85)
    place(buf, burst, 0.01, 0.50)
    for idx, n in enumerate((72, 76, 79, 84, 88, 91)):
        place(buf, snes_celesta(midi_to_hz(n), 0.22), 0.04 + idx * 0.045, 0.42)
    return buf


def sfx_squeaky_bone_pickup() -> np.ndarray:
    buf = np.zeros(int(round(0.32 * SR)), dtype=np.float64)
    s1 = env_sweep(880.0, 1480.0, 0.07, 0.003, 0.015, 0.5, 0.02)
    s2 = env_sweep(1040.0, 1760.0, 0.09, 0.003, 0.015, 0.5, 0.03)
    place(buf, s1, 0.0, 0.75)
    place(buf, s2, 0.085, 0.85)
    place(buf, snes_celesta(midi_to_hz(84), 0.20), 0.14, 0.55)
    return buf


def sfx_lane_snap_tick() -> np.ndarray:
    t = t_axis(0.045)
    return sine_sweep(680.0, 460.0, 0.045) * np.exp(-t / 0.014)


def sfx_ui_tap_pop() -> np.ndarray:
    t = t_axis(0.065)
    return sine_sweep(520.0, 880.0, 0.065) * np.exp(-t / 0.022)


def main() -> None:
    rng = np.random.default_rng(77)

    music_tracks = {
        "title_meadow.wav": build_title_meadow(),
        "tarantella_bounce.wav": build_tarantella_bounce(fast=False),
        "rally_rush.wav": build_tarantella_bounce(fast=True),
        "stage_clear_fanfare.wav": build_stage_clear_fanfare(),
        "naptime_lullaby.wav": build_naptime_lullaby(),
    }
    for fname, samples in music_tracks.items():
        save_wav(os.path.join(MUSIC_DIR, fname), samples, MUSIC_PEAK)

    sfx_clips = {
        "boing_arc_1.wav": sfx_boing(midi_to_hz(72)),  # C5
        "boing_arc_2.wav": sfx_boing(midi_to_hz(76)),  # E5
        "boing_arc_3.wav": sfx_boing(midi_to_hz(79)),  # G5
        "marshmallow_wide_boing.wav": sfx_boing(midi_to_hz(74), wide=True),
        "pup_window_hop.wav": sfx_pup_window_hop(),
        "pup_happy_yip.wav": sfx_pup_happy_yip(),
        "wagon_snuggle_chime.wav": sfx_wagon_snuggle_chime(),
        "mama_cheer_chord.wav": sfx_mama_cheer_chord(),
        "combo_up_sparkle.wav": sfx_combo_up_sparkle(),
        "stage_clear_bark.wav": sfx_stage_clear_bark(),
        "flower_cushion_poof.wav": sfx_flower_cushion_poof(rng),
        "pup_giggle_squeak.wav": sfx_pup_giggle_squeak(),
        "pup_scamper_paws.wav": sfx_pup_scamper_paws(rng),
        "cozy_yawn_zzz.wav": sfx_cozy_yawn_zzz(),
        "balloon_toss_whoosh.wav": sfx_balloon_toss_whoosh(rng),
        "balloon_volley_bonk.wav": sfx_balloon_volley_bonk(),
        "confetti_pop_cheer.wav": sfx_confetti_pop_cheer(rng),
        "squeaky_bone_pickup.wav": sfx_squeaky_bone_pickup(),
        "lane_snap_tick.wav": sfx_lane_snap_tick(),
        "ui_tap_pop.wav": sfx_ui_tap_pop(),
    }
    for fname, samples in sfx_clips.items():
        save_wav(os.path.join(SFX_DIR, fname), samples, SFX_PEAK)

    print(f"Generated {len(music_tracks)} music tracks and {len(sfx_clips)} SFX clips.")


if __name__ == "__main__":
    main()
