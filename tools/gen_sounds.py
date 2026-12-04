"""Synthesises all Project Wilderness sounds (no samples needed) and encodes them to Ogg Vorbis.

Run from the repo root: python3 tools/gen_sounds.py   (requires numpy, scipy and ffmpeg with libvorbis)
"""
import json
import os
import subprocess
import tempfile

import numpy as np
from scipy import signal
from scipy.io import wavfile

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "wilderness", "sounds")
os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(7)


def write_ogg(name, x, quality=4):
    x = np.asarray(x, dtype=np.float64)
    peak = np.max(np.abs(x)) + 1e-9
    x = x / peak * 0.89
    os.makedirs(os.path.dirname(os.path.join(OUT, name)), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        wavfile.write(f.name, SR, (x * 32767).astype(np.int16))
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", f.name, "-ac", "1", "-c:a", "libvorbis", "-q:a", str(quality),
                        os.path.join(OUT, name + ".ogg")], check=True)
        os.unlink(f.name)


def t(sec):
    return np.arange(int(sec * SR)) / SR


def bandpass(x, lo, hi, order=2):
    sos = signal.butter(order, [lo, hi], btype="band", fs=SR, output="sos")
    return signal.sosfilt(sos, x)


def lowpass(x, f, order=2):
    return signal.sosfilt(signal.butter(order, f, btype="low", fs=SR, output="sos"), x)


def highpass(x, f, order=2):
    return signal.sosfilt(signal.butter(order, f, btype="high", fs=SR, output="sos"), x)


def smooth_noise(n, rate_hz, seed):
    r = np.random.default_rng(seed)
    k = max(2, int(n / SR * rate_hz) + 2)
    pts = r.random(k)
    return np.interp(np.linspace(0, k - 1, n), np.arange(k), pts)


def loopable(x, fade=1.5):
    """Crossfade the end into the start so the file loops seamlessly."""
    f = int(fade * SR)
    head, tail = x[:f], x[-f:]
    w = np.linspace(0, 1, f)
    x = x.copy()
    x[:f] = head * w + tail * (1 - w)
    return x[:-f]


def env(n, a, d, sustain=1.0):
    e = np.ones(n) * sustain
    ai = int(a * SR)
    di = int(d * SR)
    e[:ai] = np.linspace(0, 1, ai) if ai else e[:ai]
    if di:
        e[-di:] = np.linspace(sustain, 0, di)
    return e


# --------------------------------------------------------------------------------------------

def wind_trees(seed=1, dur=24.0):
    n = int(dur * SR)
    r = np.random.default_rng(seed)
    base = lowpass(r.standard_normal(n), 500, 2) * 0.8
    gust = smooth_noise(n, 0.25, seed) ** 2 * 0.8 + 0.2
    rustle = bandpass(r.standard_normal(n), 2500, 7000, 2) * (smooth_noise(n, 6, seed + 1) ** 3) * 0.9
    howl = bandpass(r.standard_normal(n), 250, 420, 4) * 0.25
    x = (base + howl) * gust + rustle * gust ** 1.5
    return loopable(x)


def rain_leaves(seed=2, dur=20.0):
    n = int(dur * SR)
    r = np.random.default_rng(seed)
    hiss = bandpass(r.standard_normal(n), 1500, 9000) * 0.4
    drops = np.zeros(n)
    for _ in range(int(dur * 260)):
        i = r.integers(0, n - 2000)
        L = r.integers(200, 900)
        f = r.uniform(1800, 5000)
        tt = np.arange(L) / SR
        drops[i:i + L] += np.sin(2 * np.pi * f * tt) * np.exp(-tt * r.uniform(60, 160)) * r.uniform(0.1, 0.6)
    patter = lowpass(r.standard_normal(n), 300) * 0.3
    return loopable(hiss + drops + patter)


def crickets(seed=3, dur=16.0):
    n = int(dur * SR)
    r = np.random.default_rng(seed)
    x = np.zeros(n)
    for k in range(5):
        f = r.uniform(3800, 5200)
        rate = r.uniform(14, 22)
        pan_vol = r.uniform(0.3, 1.0)
        tt = np.arange(n) / SR
        chirp_env = (np.sin(2 * np.pi * rate * tt + r.uniform(0, 6)) > 0.55).astype(float)
        chirp_env *= (np.sin(2 * np.pi * r.uniform(0.3, 0.6) * tt + r.uniform(0, 6)) > -0.2)
        chirp_env = lowpass(chirp_env, 120)
        x += np.sin(2 * np.pi * f * tt) * chirp_env * pan_vol
    x += bandpass(r.standard_normal(n), 2000, 6000) * 0.03
    return loopable(x)


def bird(seed, kind):
    r = np.random.default_rng(seed)
    if kind == "warbler":
        notes = []
        for i in range(r.integers(5, 10)):
            d = r.uniform(0.05, 0.12)
            tt = t(d)
            f0 = r.uniform(3000, 5500)
            f1 = f0 * r.uniform(0.7, 1.4)
            f = np.linspace(f0, f1, len(tt))
            ph = 2 * np.pi * np.cumsum(f) / SR
            notes.append(np.sin(ph) * np.sin(np.pi * np.linspace(0, 1, len(tt))) ** 2)
            notes.append(np.zeros(int(r.uniform(0.02, 0.06) * SR)))
        x = np.concatenate(notes)
    elif kind == "thrush":
        parts = []
        for i in range(3):
            tt = t(r.uniform(0.25, 0.4))
            f = 2200 + 600 * np.sin(2 * np.pi * r.uniform(8, 14) * tt) + np.linspace(0, r.uniform(-500, 800), len(tt))
            ph = 2 * np.pi * np.cumsum(f) / SR
            parts.append(np.sin(ph) * np.sin(np.pi * np.linspace(0, 1, len(tt))) + 0.3 * np.sin(2 * ph) * np.sin(np.pi * np.linspace(0, 1, len(tt))))
            parts.append(np.zeros(int(0.12 * SR)))
        x = np.concatenate(parts)
    elif kind == "cuckoo":
        parts = []
        for f in (720, 590):
            tt = t(0.28)
            parts.append((np.sin(2 * np.pi * f * tt) + 0.2 * np.sin(4 * np.pi * f * tt)) * np.sin(np.pi * np.linspace(0, 1, len(tt))) ** 0.6)
            parts.append(np.zeros(int(0.08 * SR)))
        x = np.concatenate(parts * 2)
    elif kind == "crow":
        parts = []
        for _ in range(r.integers(2, 4)):
            tt = t(0.32)
            f = 520 + 80 * np.sin(2 * np.pi * 35 * tt)
            ph = 2 * np.pi * np.cumsum(f) / SR
            saw = signal.sawtooth(ph) + 0.5 * r.standard_normal(len(tt))
            parts.append(bandpass(saw, 400, 2500) * env(len(tt), 0.02, 0.15))
            parts.append(np.zeros(int(0.22 * SR)))
        x = np.concatenate(parts)
    elif kind == "woodpecker":
        parts = []
        for i in range(r.integers(12, 20)):
            tt = t(0.025)
            parts.append(bandpass(r.standard_normal(len(tt)), 600, 3000) * np.exp(-tt * 200))
            parts.append(np.zeros(int(0.045 * SR)))
        x = np.concatenate(parts) * np.linspace(1, 0.6, sum(len(p) for p in parts))
    else:  # owl
        parts = []
        for f, d in ((380, 0.35), (0, 0.25), (360, 0.18), (0, 0.08), (370, 0.5)):
            tt = t(d)
            if f == 0:
                parts.append(np.zeros(len(tt)))
                continue
            fr = f * (1 + 0.04 * np.sin(np.pi * np.linspace(0, 1, len(tt))))
            ph = 2 * np.pi * np.cumsum(fr) / SR
            parts.append((np.sin(ph) + 0.15 * np.sin(2 * ph)) * env(len(tt), 0.06, 0.15))
        x = np.concatenate(parts)
        x = x + lowpass(r.standard_normal(len(x)), 800) * 0.02
    pad = np.zeros(int(0.1 * SR))
    return np.concatenate([pad, x, pad])


def creak(seed):
    r = np.random.default_rng(seed)
    dur = r.uniform(1.2, 2.4)
    tt = t(dur)
    f = 70 + 40 * smooth_noise(len(tt), 3, seed) + np.linspace(0, r.uniform(-20, 30), len(tt))
    # stick-slip friction: pulse train with jittered frequency
    ph = np.cumsum(f / SR)
    pulses = (np.diff(np.floor(ph), prepend=0) > 0).astype(float)
    pulses *= 0.6 + 0.4 * r.random(len(pulses))
    body = signal.lfilter([1], [1, -1.6 * np.cos(2 * np.pi * 420 / SR), 0.8], pulses)
    body += signal.lfilter([1], [1, -1.7 * np.cos(2 * np.pi * 900 / SR), 0.86], pulses) * 0.6
    return body * env(len(tt), 0.15, 0.4) * (0.5 + 0.5 * smooth_noise(len(tt), 2, seed + 4))


def tree_fall(seed):
    r = np.random.default_rng(seed)
    dur = 3.2
    n = int(dur * SR)
    x = np.zeros(n)
    # leaves swooshing
    swoosh = bandpass(r.standard_normal(n), 800, 6000) * np.exp(-((np.arange(n) / SR - 0.8) ** 2) / 0.3) * 0.5
    x += swoosh
    # heavy thump
    i0 = int(1.0 * SR)
    tt = t(1.5)
    thump = np.sin(2 * np.pi * (45 + 30 * np.exp(-tt * 8)) * tt) * np.exp(-tt * 4) * 1.4
    thump += lowpass(r.standard_normal(len(tt)), 200) * np.exp(-tt * 5) * 1.2
    x[i0:i0 + len(tt)] += thump
    # branches cracking
    for _ in range(40):
        i = int(r.uniform(0.95, 1.9) * SR)
        L = int(r.uniform(0.01, 0.05) * SR)
        x[i:i + L] += highpass(r.standard_normal(L), 1200) * np.exp(-np.arange(L) / SR * 90) * r.uniform(0.2, 0.9)
    # settling rustle
    x += bandpass(r.standard_normal(n), 2000, 7000) * np.clip((np.arange(n) / SR - 1.0), 0, 1) * np.exp(-np.clip(np.arange(n) / SR - 1.0, 0, 9) * 1.5) * 0.4
    return x


def branch_snap(seed):
    r = np.random.default_rng(seed)
    n = int(0.6 * SR)
    x = np.zeros(n)
    for _ in range(r.integers(2, 5)):
        i = int(r.uniform(0.0, 0.25) * SR)
        L = int(r.uniform(0.02, 0.08) * SR)
        x[i:i + L] += bandpass(r.standard_normal(L), 900, 5000) * np.exp(-np.arange(L) / SR * 60)
    x += lowpass(r.standard_normal(n), 300) * np.exp(-np.arange(n) / SR * 12) * 0.3
    return x


def chop(seed):
    r = np.random.default_rng(seed)
    n = int(0.35 * SR)
    tt = np.arange(n) / SR
    knock = np.sin(2 * np.pi * r.uniform(180, 260) * tt) * np.exp(-tt * 30)
    knock += bandpass(r.standard_normal(n), 400, 3500) * np.exp(-tt * 45) * 0.8
    return knock


def animal(kind, seed):
    r = np.random.default_rng(seed)
    if kind == "deer_call":
        tt = t(0.9)
        f = 900 * np.exp(-tt * 1.2) + 380
        ph = 2 * np.pi * np.cumsum(f) / SR
        x = (np.sin(ph) + 0.4 * np.sin(2 * ph) + 0.2 * np.sin(3 * ph)) * env(len(tt), 0.04, 0.4)
        return bandpass(x + 0.1 * r.standard_normal(len(tt)), 250, 4000)
    if kind == "deer_hurt":
        tt = t(0.4)
        f = 1200 - 600 * tt
        ph = 2 * np.pi * np.cumsum(f) / SR
        return np.sin(ph) * env(len(tt), 0.01, 0.25) + bandpass(r.standard_normal(len(tt)), 500, 3000) * 0.3 * env(len(tt), 0.01, 0.3)
    if kind == "bear_growl":
        tt = t(1.8)
        f = 60 + 25 * smooth_noise(len(tt), 8, seed)
        ph = 2 * np.pi * np.cumsum(f) / SR
        src = signal.sawtooth(ph) * (0.6 + 0.4 * smooth_noise(len(tt), 20, seed + 1))
        src += r.standard_normal(len(tt)) * 0.3
        x = bandpass(src, 80, 900, 3) * env(len(tt), 0.2, 0.5)
        return x
    if kind == "bear_roar":
        tt = t(2.2)
        f = 110 + 60 * np.sin(np.pi * tt / 2.2) + 15 * smooth_noise(len(tt), 10, seed)
        ph = 2 * np.pi * np.cumsum(f) / SR
        src = signal.sawtooth(ph) + r.standard_normal(len(tt)) * 0.6
        return bandpass(src, 90, 2200, 3) * env(len(tt), 0.15, 0.7)
    raise ValueError(kind)


def drink(seed):
    r = np.random.default_rng(seed)
    parts = []
    for _ in range(3):
        tt = t(0.18)
        f = r.uniform(300, 500) * (1 + tt * 3)
        ph = 2 * np.pi * np.cumsum(f) / SR
        parts.append(np.sin(ph) * env(len(tt), 0.01, 0.1) + bandpass(r.standard_normal(len(tt)), 600, 3000) * 0.2 * env(len(tt), 0.01, 0.1))
        parts.append(np.zeros(int(0.12 * SR)))
    return np.concatenate(parts)


def main():
    sounds = {}

    def reg(event, files, subtitle=None, stream=False):
        entry = {"sounds": [{"name": f"wilderness:{f}", "stream": stream} if stream else f"wilderness:{f}" for f in files]}
        if subtitle:
            entry["subtitle"] = f"subtitles.wilderness.{subtitle}"
        sounds[event] = entry

    write_ogg("ambient/wind_trees", wind_trees(), 3)
    write_ogg("ambient/rain_leaves", rain_leaves(), 3)
    write_ogg("ambient/crickets", crickets(), 3)
    reg("ambient.wind_trees", ["ambient/wind_trees"], stream=True)
    reg("ambient.rain_leaves", ["ambient/rain_leaves"], stream=True)
    reg("ambient.crickets", ["ambient/crickets"], stream=True)

    birds = []
    for i, k in enumerate(["warbler", "warbler", "thrush", "thrush", "cuckoo", "crow", "woodpecker"]):
        name = f"ambient/bird_{k}_{i}"
        write_ogg(name, bird(100 + i, k))
        birds.append(name)
    reg("ambient.bird", birds, "bird")
    write_ogg("ambient/owl_0", bird(200, "owl"))
    write_ogg("ambient/owl_1", bird(201, "owl"))
    reg("ambient.owl", ["ambient/owl_0", "ambient/owl_1"], "owl")
    for i in range(3):
        write_ogg(f"ambient/creak_{i}", creak(300 + i))
        write_ogg(f"ambient/branch_snap_{i}", branch_snap(310 + i))
        write_ogg(f"tree/chop_{i}", chop(320 + i))
    reg("ambient.tree_creak", [f"ambient/creak_{i}" for i in range(3)], "tree_creak")
    reg("ambient.branch_snap", [f"ambient/branch_snap_{i}" for i in range(3)], "branch_snap")
    reg("tree.chop", [f"tree/chop_{i}" for i in range(3)], "chop")
    reg("tree.creak", [f"ambient/creak_{i}" for i in range(3)], "tree_creak")
    write_ogg("tree/fall_0", tree_fall(400))
    write_ogg("tree/fall_1", tree_fall(401))
    reg("tree.fall", ["tree/fall_0", "tree/fall_1"], "tree_fall")

    write_ogg("entity/deer_call", animal("deer_call", 500))
    write_ogg("entity/deer_hurt", animal("deer_hurt", 501))
    write_ogg("entity/bear_growl_0", animal("bear_growl", 502))
    write_ogg("entity/bear_growl_1", animal("bear_growl", 503))
    write_ogg("entity/bear_roar", animal("bear_roar", 504))
    reg("entity.deer.ambient", ["entity/deer_call"], "deer")
    reg("entity.deer.hurt", ["entity/deer_hurt"], "deer_hurt")
    reg("entity.bear.ambient", ["entity/bear_growl_0", "entity/bear_growl_1"], "bear")
    reg("entity.bear.angry", ["entity/bear_roar"], "bear_roar")
    write_ogg("player/drink", drink(600))
    reg("player.drink", ["player/drink"], "drink")

    with open(os.path.join(OUT, "..", "sounds.json"), "w") as f:
        json.dump(sounds, f, indent=2)
    print("sounds:", len(sounds))


if __name__ == "__main__":
    main()
