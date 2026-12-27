"""Compone "Alba", pieza original de Dos Cielos. El estallido cae exactamente en el segundo 9.
Compás de 3/4 a 100 pulsos por minuto: cinco compases de 1.8 s antes del amanecer."""
import subprocess, tempfile, wave
from pathlib import Path
import numpy as np

SR, C, ESTALLIDO, DUR = 44100, 1.8, 9.0, 27.0
rng = np.random.default_rng(5)
N = int(SR * DUR)
hz = lambda m: 440 * 2 ** ((m - 69) / 12)


def env(n, a, r):
    e = np.ones(n); a, r = min(int(a * SR), n // 2), min(int(r * SR), n // 2)
    e[:a] = np.linspace(0, 1, a) ** 1.5; e[n - r:] *= np.linspace(1, 0, r) ** 1.5
    return e


def poner(mix, t, s, g, pan=0.0):
    i = int(t * SR); n = min(len(s), N - i)
    if n > 0:
        mix[0, i:i + n] += s[:n] * g * (1 - pan) ** .5; mix[1, i:i + n] += s[:n] * g * (1 + pan) ** .5


def coro(m, d, brillo=1.0):
    t = np.arange(int(d * SR)) / SR; s = 0
    for det in (-.06, .02, .07):
        f = hz(m + det); fase = 2 * np.pi * f * t + .012 * f / 5 * np.sin(2 * np.pi * (4.6 + det) * t)
        for k in range(1, 13):
            if f * k > 9000: break
            formante = np.exp(-((f * k - 620) / 380) ** 2) + .55 * np.exp(-((f * k - 1100) / 420) ** 2) * brillo + .12 * brillo / k
            s = s + formante * np.sin(k * fase + det * 40 * k)
    return s * env(len(t), .35, .7) / 3


def cuerda(m, d, brillo=1.0, a=.18):
    t = np.arange(int(d * SR)) / SR; s = 0
    for det in (-.08, 0, .09):
        f = hz(m + det)
        for k in range(1, 16):
            if f * k > 8000: break
            s = s + np.sin(2 * np.pi * f * k * t + k * det * 30) / k ** (2.1 - .7 * brillo)
    return s * env(len(t), a, .4) / 3


def campana(m, d=2.6):
    t = np.arange(int(d * SR)) / SR; f = hz(m)
    return sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-t * q) for r, a, q in ((1, 1, 1.8), (2.01, .5, 2.6), (2.99, .28, 4), (4.2, .14, 6)))


def timbal(f=62, d=1.8):
    t = np.arange(int(d * SR)) / SR
    return np.sin(2 * np.pi * (f * t + 14 * (1 - np.exp(-t * 22)) / 22)) * np.exp(-t * 3.2) + .25 * rng.normal(size=len(t)) * np.exp(-t * 45)


def platillo(d, sube=False):
    n = int(d * SR); s = np.diff(rng.normal(size=n + 1)); t = np.arange(n) / SR
    return s * ((t / d) ** 3 if sube else np.exp(-t * 1.5)) * .5


ANTES = [(38, (50, 57, 62, 65)), (34, (50, 58, 62, 65)), (31, (50, 55, 62, 67)), (33, (52, 57, 62, 64)), (33, (52, 57, 61, 67))]
DESPUES = [(38, (57, 62, 66, 69, 74)), (43, (59, 62, 67, 71, 74)), (35, (59, 62, 66, 71, 78)), (33, (57, 61, 64, 69, 76)), (42, (57, 62, 66, 69, 74)),
           (43, (59, 62, 67, 71, 79)), (40, (59, 64, 67, 71, 76)), (33, (57, 61, 64, 69, 81)), (38, (57, 62, 66, 69, 74, 78))]
MELODIA = [(0, 78, 2), (2, 81, 1), (3, 83, 2), (5, 79, 1), (6, 78, 1), (7, 74, 2), (9, 76, 3), (12, 81, 2), (14, 78, 1), (15, 83, 1.5), (16.5, 86, 1.5),
           (18, 83, 2), (20, 79, 1), (21, 81, 3), (24, 86, 4)]


def componer():
    m = np.zeros((2, N)); p = C / 3
    for i, (bajo, ac) in enumerate(ANTES):
        t, g = i * C, .35 + i * .13
        poner(m, t, cuerda(bajo, C + .5, .4), .30 * g); poner(m, t, cuerda(bajo + 12, C + .5, .5), .18 * g)
        for k, x in enumerate(ac): poner(m, t, coro(x, C + .6, .4), .17 * g, (k - 1.5) * .3)
        for q in range(6): poner(m, t + q * p / 2, cuerda(ac[(0, 2, 1, 3, 2, 1)[q]] + 12, .26, .8, .01), .07 * (1 + i * .5), .4 * (-1) ** q)
        poner(m, t, timbal(), .25 + i * .1)
    for q in range(12): poner(m, 7.2 + q * .15, timbal(70), .08 + q * .028)
    poner(m, 6.4, platillo(2.6, True), .20)
    m[:, int(8.86 * SR):int(ESTALLIDO * SR)] *= np.linspace(1, .05, int(ESTALLIDO * SR) - int(8.86 * SR))  # respiro antes del amanecer
    for i, (bajo, ac) in enumerate(DESPUES):
        t = ESTALLIDO + i * C; d = C + .6 if i < 8 else 3.4
        poner(m, t, cuerda(bajo, d, .7), .36); poner(m, t, cuerda(bajo + 12, d, .8), .22)
        for k, x in enumerate(ac):
            pan = (k - 2) * .3; poner(m, t, coro(x, d, 1), .20, pan); poner(m, t, cuerda(x, d, .7), .07, -pan)
        for q in range(6 if i < 8 else 1): poner(m, t + q * p / 2, campana(ac[(0, 2, 4, 3, 1, 2)[q]] + 12), .055, .5 * (-1) ** q)
        poner(m, t, timbal(58), .62)
        if i < 8: poner(m, t + 2 * p, timbal(74), .3)
    for b, nota, largo in MELODIA:
        poner(m, ESTALLIDO + b * p, coro(nota, largo * p + .4, 1.2), .30, .1); poner(m, ESTALLIDO + b * p, cuerda(nota, largo * p + .3, 1), .11, -.1)
    for t, g in ((ESTALLIDO, .5), (ESTALLIDO + 8 * C, .4)): poner(m, t, platillo(4), g)
    for k, x in enumerate((74, 78, 81, 86, 90)): poner(m, ESTALLIDO + k * .05, campana(x, 4), .12, (k - 2) * .3)
    # Reverberación de sala grande
    n = int(2.6 * SR); t = np.arange(n) / SR; out = np.zeros_like(m); L = 1 << int(np.ceil(np.log2(N + n)))
    for c in range(2):
        ir = np.convolve(rng.normal(size=n) * np.exp(-t * 2.5), np.ones(6) / 6, "same"); ir /= np.sqrt((ir ** 2).sum())
        out[c] = m[c] + .42 * np.fft.irfft(np.fft.rfft(m[c], L) * np.fft.rfft(ir, L), L)[:N]
    out[:, -int(1.5 * SR):] *= np.linspace(1, 0, int(1.5 * SR))
    out = np.tanh(out / np.percentile(np.abs(out), 99.7) * 1.05)
    return out / np.abs(out).max() * .89


def guardar(destino):
    destino.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as d:
        w = Path(d) / "a.wav"
        with wave.open(str(w), "wb") as f:
            f.setnchannels(2); f.setsampwidth(2); f.setframerate(SR); f.writeframes((componer().T * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", w, "-c:a", "libvorbis", "-q:a", "4", destino], check=True)


if __name__ == "__main__":
    guardar(Path(__file__).resolve().parent.parent / "RP/sounds/doscielos/alba.ogg")
