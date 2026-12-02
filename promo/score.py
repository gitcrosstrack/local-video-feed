#!/usr/bin/env python3
"""
Procedural 48kHz Stereo Cinema Trailer Score & UI Foley (8.00s, 150 BPM).
Designed for Local Video Feed 'Warm Obsidian & Champagne' 8s Promo.
100% original synthesis — Apache-2.0 clean.
"""
from pathlib import Path
import array
import json
import math
import random
import wave

ROOT = Path(__file__).parent
TL = json.loads((ROOT / "timeline.json").read_text(encoding="utf-8"))
SR = 48000
DUR = float(TL["duration"])
N = int(round(DUR * SR))
L = [0.0] * N
R = [0.0] * N
rng = random.Random(20261202)

TWO_PI = 2.0 * math.pi


def midi_freq(m: float) -> float:
    return 440.0 * (2.0 ** ((m - 69.0) / 12.0))


def add_stereo(start: float, dur: float, fn, gain: float = 1.0, pan: float = 0.0):
    i0 = max(0, int(start * SR))
    i1 = min(N, int((start + dur) * SR))
    lg = math.sqrt(max(0.0, 1.0 - pan) * 0.5) * gain
    rg = math.sqrt(max(0.0, 1.0 + pan) * 0.5) * gain
    for i in range(i0, i1):
        s = (i - i0) / SR
        val = fn(s, i)
        if isinstance(val, tuple):
            L[i] += val[0] * lg * 1.4142
            R[i] += val[1] * rg * 1.4142
        else:
            L[i] += val * lg
            R[i] += val * rg


def warm_pad_chord(start: float, dur: float, notes, gain: float = 0.09):
    """Lush detuned stereo analog-style cinema chord with gentle low-pass warmth."""
    freqs = [midi_freq(m) for m in notes]
    i0 = max(0, int(start * SR))
    i1 = min(N, int((start + dur) * SR))
    for i in range(i0, i1):
        s = (i - i0) / SR
        env = math.sin(math.pi * min(1.0, s / max(0.28, dur * 0.25)) * 0.5) ** 1.4
        rel = min(1.0, max(0.0, (dur - s) / 0.42))
        amp = env * rel * gain
        l_acc = 0.0
        r_acc = 0.0
        for idx, f in enumerate(freqs):
            detune = 1.0032 if idx % 2 == 0 else 0.9968
            shimmer = 0.5 + 0.5 * math.sin(TWO_PI * (0.45 + idx * 0.17) * s)
            w1 = math.sin(TWO_PI * f * s)
            w2 = math.sin(TWO_PI * f * detune * s + 0.7)
            w3 = 0.28 * shimmer * math.sin(TWO_PI * f * 2.0 * s + idx)
            l_acc += w1 * 0.65 + w2 * 0.35 + w3
            r_acc += w2 * 0.65 + w1 * 0.35 + w3 * 0.9
        norm = 1.0 / max(1, len(freqs))
        L[i] += l_acc * norm * amp
        R[i] += r_acc * norm * amp


def sub_kick(t: float, gain: float = 0.48, punch: float = 1.0):
    """Sculpted modern cinema sub-kick with clean transient click."""
    def fn(s, _):
        # Pitch envelope from 135Hz -> 41Hz
        phase = TWO_PI * (41.0 * s + 94.0 * 0.032 * (1.0 - math.exp(-s / 0.032)) * punch)
        body = math.sin(phase) * math.exp(-s * 14.5) * (1.0 - math.exp(-s * 1600.0))
        click = math.sin(TWO_PI * 1450.0 * s) * math.exp(-s * 260.0) * 0.16 * punch
        return body + click
    add_stereo(t, 0.32, fn, gain, 0.0)


def reese_bass(start: float, dur: float, midi: float, gain: float = 0.18):
    """Deep warm OLED sub-bass foundation."""
    f = midi_freq(midi)
    def fn(s, _):
        env = min(1.0, s / 0.04) * min(1.0, max(0.0, (dur - s) / 0.14))
        sub = math.sin(TWO_PI * f * s) * 0.75
        warm1 = math.tanh(1.6 * math.sin(TWO_PI * f * 1.004 * s)) * 0.28
        warm2 = math.tanh(1.6 * math.sin(TWO_PI * f * 0.996 * s + 0.5)) * 0.28
        return ((sub + warm1) * env, (sub + warm2) * env)
    add_stereo(start, dur, fn, gain, 0.0)


def crystalline_pluck(t: float, midi: float, dur: float = 0.28, gain: float = 0.12, pan: float = 0.0):
    f = midi_freq(midi)
    def fn(s, _):
        atk = 1.0 - math.exp(-s * 1400.0)
        dec = math.exp(-s * (11.5 / max(0.18, dur * 3.0)))
        tone = (
            math.sin(TWO_PI * f * s)
            + 0.32 * math.sin(TWO_PI * f * 2.0 * s) * math.exp(-s * 18.0)
            + 0.12 * math.sin(TWO_PI * f * 3.0 * s) * math.exp(-s * 32.0)
        )
        return atk * dec * tone
    add_stereo(t, dur, fn, gain, pan)


# 1. Harmonic Architecture across 8.0s (D minor9 -> Bb Lydian -> Gm9 -> C13sus -> D add9 resolution)
warm_pad_chord(0.02, 1.65, [50, 57, 60, 64, 69], gain=0.11)   # Act I: Dm9 mysterious awakening
warm_pad_chord(1.60, 1.65, [46, 53, 58, 62, 69], gain=0.13)   # Act II: Bbmaj9 luminous morph
warm_pad_chord(3.20, 1.85, [43, 50, 55, 58, 65], gain=0.13)   # Act III: Gm9 kinetic flow
warm_pad_chord(5.00, 1.65, [48, 55, 60, 64, 69], gain=0.14)   # Act IV: C6/9 widescreen expansion
warm_pad_chord(6.60, 1.38, [38, 50, 57, 62, 66, 73], gain=0.16)  # Act V: Dmaj9 warm champagne resolve

reese_bass(0.04, 1.48, 38, gain=0.18)  # D2
reese_bass(1.60, 1.56, 34, gain=0.22)  # Bb1
reese_bass(3.20, 1.76, 31, gain=0.22)  # G1
reese_bass(5.00, 1.56, 36, gain=0.22)  # C2
reese_bass(6.60, 1.32, 38, gain=0.24)  # D2

# 2. 150 BPM Precision Pulse (0.40s beat, 0.10s 16th-note grid)
for beat in range(20):
    bt = beat * 0.40
    # Intentional micro-silence before major transitions (1.48-1.60s and 6.46-6.60s)
    if 1.44 <= bt < 1.60 or bt >= 6.80:
        continue
    if beat in (0, 4, 8, 12):
        sub_kick(bt, gain=0.46, punch=1.1)
    elif beat >= 4 and beat % 2 == 0:
        sub_kick(bt, gain=0.34, punch=0.85)
    elif beat in (6, 10, 11, 14, 15):
        sub_kick(bt + 0.20, gain=0.24, punch=0.75)

    # Crisp snare / rim-glass snap on backbeats during kinetic acts (1.6s - 6.4s)
    if 4 <= beat <= 15 and beat % 2 == 1:
        def rim_fn(s, _):
            n = (rng.random() * 2.0 - 1.0) * math.exp(-s * 55.0)
            body = math.sin(TWO_PI * 240.0 * s) * math.exp(-s * 48.0)
            tick = math.sin(TWO_PI * 1920.0 * s) * math.exp(-s * 220.0)
            return (n * 0.55 + body * 0.30 + tick * 0.22) * (1.0 - math.exp(-s * 2000.0))
        add_stereo(bt, 0.11, rim_fn, gain=0.21, pan=0.05 if beat % 4 == 1 else -0.05)

# Stereo 16th-note clockwork hi-hat & arpeggiated champagne motif
arp_scale = [62, 65, 69, 72, 74, 76, 81]
for step in range(80):
    st = step * 0.10
    if st >= 6.55 or (1.42 <= st < 1.60):
        continue
    pan = (-0.32 if step % 2 == 0 else 0.32)
    hat_gain = 0.045 if step % 4 != 2 else 0.085
    if st >= 1.60:
        add_stereo(
            st,
            0.032,
            lambda s, _: (rng.random() * 2.0 - 1.0) * math.exp(-s * 165.0) * (1.0 - math.exp(-s * 2800.0)),
            gain=hat_gain,
            pan=pan,
        )
    if 1.60 <= st < 6.40 and step % 2 == 0:
        note = arp_scale[(step // 2) % len(arp_scale)]
        crystalline_pluck(st, note, dur=0.19, gain=0.068, pan=pan * 0.7)

# 3. Choreographed Visual Foley Synced to timeline.json
for ev in TL["events"]:
    t = float(ev["time"])
    kind = ev["kind"]

    if kind == "flare_ignite":
        # Silky optical shimmer sweep
        def shimmer(s, _):
            f = 660.0 + 980.0 * (s / 0.55)
            return math.sin(TWO_PI * f * s) * math.sin(math.pi * s / 0.55) * 0.45
        add_stereo(t, 0.55, shimmer, gain=0.11, pan=-0.2)

    elif kind == "spin_up":
        # Precision NVMe / platter servo harmonic rise
        def servo(s, _):
            f = 110.0 + 380.0 * (s ** 1.5)
            return (math.sin(TWO_PI * f * s) + 0.35 * math.sin(TWO_PI * f * 1.5 * s)) * math.sin(math.pi * s / 1.15)
        add_stereo(t, 1.15, servo, gain=0.075, pan=0.18)

    elif kind == "data_tick":
        idx = int(t * 10) % 4
        crystalline_pluck(t, 79 + idx * 2, dur=0.11, gain=0.13, pan=0.15)

    elif kind == "riser_short":
        def riser(s, _):
            u = s / 0.28
            noise = (rng.random() * 2.0 - 1.0) * (u ** 2.2) * 0.45
            sweep = math.sin(TWO_PI * (180.0 + 900.0 * u * u) * s) * (u ** 1.8) * 0.55
            return noise + sweep
        add_stereo(t, 0.28, riser, gain=0.22, pan=0.0)

    elif kind == "morph_impact":
        sub_kick(t, gain=0.62, punch=1.35)
        for j, m in enumerate([50, 58, 62, 69, 74, 81]):
            crystalline_pluck(t + j * 0.014, m, dur=0.45, gain=0.11, pan=(j - 2.5) * 0.14)

    elif kind == "card_cascade":
        for j in range(4):
            crystalline_pluck(t + j * 0.035, 74 + j * 3, dur=0.12, gain=0.075, pan=(j - 1.5) * 0.22)

    elif kind == "deck_enter":
        sub_kick(t, gain=0.48, punch=1.15)
        crystalline_pluck(t + 0.01, 67, dur=0.32, gain=0.12, pan=0.15)

    elif kind == "swipe_3d":
        # Aerodynamic spatial card flip whoosh
        pan_dir = 0.28 if int(t * 10) % 2 == 0 else -0.28
        def whoosh(s, _):
            env = math.sin(math.pi * s / 0.18) ** 1.8
            tone = math.sin(TWO_PI * (280.0 + 520.0 * (s / 0.18)) * s) * 0.35
            air = (rng.random() * 2.0 - 1.0) * 0.65
            return (tone + air) * env
        add_stereo(t - 0.04, 0.18, whoosh, gain=0.16, pan=pan_dir)
        crystalline_pluck(t + 0.02, 79, dur=0.14, gain=0.09, pan=pan_dir)

    elif kind == "heart_burst":
        # Double-tap spark burst + champagne chime
        sub_kick(t, gain=0.32, punch=0.9)
        for j, m in enumerate([74, 78, 81, 86, 90]):
            crystalline_pluck(t + j * 0.018, m, dur=0.38, gain=0.105, pan=(j - 2) * 0.18)

    elif kind == "cinema_expand":
        # Widescreen cinema reveal impact + deep air bloom
        sub_kick(t, gain=0.58, punch=1.25)
        def bloom(s, _):
            env = math.sin(math.pi * min(1.0, s / 0.42))
            return ((rng.random() * 2.0 - 1.0) * 0.35 + math.sin(TWO_PI * 196.0 * s) * 0.65) * env
        add_stereo(t, 0.42, bloom, gain=0.18, pan=0.0)
        for j, m in enumerate([60, 64, 67, 72, 76]):
            crystalline_pluck(t + j * 0.016, m, dur=0.45, gain=0.10, pan=(j - 2) * 0.16)

    elif kind == "vernier_scroll":
        # Leica 35mm vernier mechanical micro-detent clicks
        for k in range(11):
            ct = t + k * 0.055
            add_stereo(
                ct,
                0.014,
                lambda s, _: math.sin(TWO_PI * 2650.0 * s) * math.exp(-s * 420.0),
                gain=0.075,
                pan=-0.2 + k * 0.04,
            )

    elif kind == "finale_resolve":
        # Iconic warm champagne finale chord
        sub_kick(t, gain=0.56, punch=1.2)
        for j, m in enumerate([50, 57, 62, 66, 69, 74, 78, 86]):
            crystalline_pluck(t + j * 0.022, m, dur=1.18 - j * 0.06, gain=0.115, pan=(j - 3.5) * 0.13)

# 4. Master Envelope, Micro-Breath Ducking & Soft Saturation Limiter
for i in range(N):
    t = i / SR
    fade_in = min(1.0, t / 0.03)
    fade_out = min(1.0, max(0.0, (DUR - t) / 0.26))
    breath = 1.0
    if 1.48 < t < 1.59:
        breath = 0.22
    elif 6.48 < t < 6.59:
        breath = 0.32
    env = fade_in * fade_out * breath
    L[i] = math.tanh(L[i] * env * 1.15)
    R[i] = math.tanh(R[i] * env * 1.15)

peak = max(max(map(abs, L)), max(map(abs, R)), 1e-4)
scale = 0.72 / peak
pcm = array.array("h")
for l_val, r_val in zip(L, R):
    pcm.append(int(max(-32767, min(32767, l_val * scale * 32767))))
    pcm.append(int(max(-32767, min(32767, r_val * scale * 32767))))

out_wav = ROOT / "score.wav"
with wave.open(str(out_wav), "wb") as wf:
    wf.setnchannels(2)
    wf.setsampwidth(2)
    wf.setframerate(SR)
    wf.writeframes(pcm.tobytes())

print(f"Generated {DUR:.2f}s stereo cinema soundtrack -> {out_wav.name}")
