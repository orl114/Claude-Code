"""Pieza original de rock lento para el Heraldo del Alba (requiere numpy, scipy y ffmpeg).
12/8 a 80 pulsos por minuto: cada compás dura 3 s, así que el cuarto empieza en el segundo 9.
Uso: python3 tools/musica_rock.py salida.ogg"""
import subprocess, sys, tempfile, wave
from pathlib import Path
import numpy as np
from scipy.signal import butter, lfilter, sosfilt, fftconvolve

SR, DUR, X, GOLPE = 44100, 28.0, 0.25, 9.0  # X = un tresillo
N = int(SR * DUR)
rng = np.random.default_rng(21)
hz = lambda m: 440 * 2 ** ((m - 69) / 12)
filtro = lambda s, f, tipo, o=2: sosfilt(butter(o, f, tipo, fs=SR, output="sos"), s)


def cuerda(m, d, brillo=.5, sosten=.9965):
    """Cuerda pulsada (Karplus-Strong) con afinación fraccionaria."""
    n = int(d * SR); p = SR / hz(m) - .5; L = int(p); f = p - L
    x = np.zeros(n); k = min(L, n); x[:k] = filtro(rng.uniform(-1, 1, k), 1200 + 5000 * brillo, "low", 1)
    a = np.zeros(L + 3); a[0] = 1
    for i, w in ((L, (1 - f) * .5), (L + 1, .5), (L + 2, f * .5)): a[i] -= w * sosten
    s = lfilter([1], a, x)
    c = min(int(.03 * SR), n); s[-c:] *= np.linspace(1, 0, c)
    return s / (np.abs(s).max() + 1e-9)


def poner(pista, t, s, g=1.0):
    i = int(round(t * SR)); n = min(len(s), len(pista) - i)
    if n > 0: pista[i:i + n] += s[:n] * g


def ampli(s, ganancia):
    s = filtro(s, 110, "high"); s = np.tanh(s * ganancia + .12) - np.tanh(.12)
    s = np.tanh(filtro(s, 900, "low", 1) * 1.1 + s * .55)
    s = filtro(filtro(s, 4300, "low", 4), 85, "high")
    return s + .5 * filtro(s, [1500, 2900], "band")


def bombo():
    t = np.arange(int(.6 * SR)) / SR
    return np.sin(2 * np.pi * (47 * t + 6.5 * (1 - np.exp(-t * 28)))) * np.exp(-t * 6.5) + .35 * filtro(rng.normal(size=len(t)), 3000, "low") * np.exp(-t * 120)


def palmas():
    t = np.arange(int(.35 * SR)) / SR; s = 0
    for r in (0, .011, .019, .031): s = s + np.where(t >= r, np.exp(-(t - r) * (90 if r < .03 else 22)), 0) * rng.normal(size=len(t))
    return filtro(s, [900, 3800], "band") * .8


def caja():
    t = np.arange(int(.4 * SR)) / SR
    return .7 * np.sin(2 * np.pi * (185 * t + 1.2 * (1 - np.exp(-t * 40)))) * np.exp(-t * 17) + filtro(rng.normal(size=len(t)), 1600, "high") * np.exp(-t * 13) * .6


def plato(d, c):
    t = np.arange(int(d * SR)) / SR
    return filtro(rng.normal(size=len(t)), 5200, "high") * np.exp(-t * c) * .5


def coro(m, d):
    """Voz aguda de aire, "uh" que se abre a "ah"."""
    t = np.arange(int(d * SR)) / SR; s = 0; abre = np.clip(t / d * 1.6, 0, 1)
    for det in (-.09, -.03, .04, .1):
        f = hz(m + det); fase = 2 * np.pi * f * t + .16 * np.clip(t * 2, 0, 1) * np.sin(2 * np.pi * (5.1 + det * 3) * t + det * 50)
        for k in range(1, 8):
            if f * k < 9000: s = s + np.sin(k * fase + det * 90 * k) / k ** 1.5 * (np.exp(-((f * k - 750) / 420) ** 2) + abre * .6 * np.exp(-((f * k - 1500) / 650) ** 2) + .07)
    s = s + .05 * filtro(rng.normal(size=len(t)), [2500, 6500], "band")
    a, r = int(.14 * SR), min(int(.35 * SR), len(t) // 2)
    s[:a] *= np.linspace(0, 1, a); s[-r:] *= np.linspace(1, 0, r)
    return s / 4


# (tresillo, nota, duración). Riff propio en sol menor: salta a la quinta, baja por semitonos y la segunda frase abre a fa mayor
RIFF_A = [(0, 43, 3), (3, 50, 1), (4, 49, 1), (5, 48, 1), (6, 43, 2), (8, 46, 1), (9, 51, 2), (11, 50, 1)]
RIFF_B = [(0, 43, 3), (3, 48, 1), (4, 50, 2), (6, 55, 2), (8, 51, 1), (9, 41, 3), (9, 48, 3), (9, 57, 3)]
# Desde el golpe: raíz por compás; termina en fa mayor
ACORDES = [(43, (0, 12)), (39, (0, 12)), (34, (0, 12)), (41, (0, 12)), (36, (0, 12))]
CORO = [(9, 86, 1.5), (10.5, 82, .75), (11.25, 84, .75), (12, 79, 2.25), (14.25, 82, .75), (15, 86, 2.25), (17.25, 89, .75), (18, 84, 1.5), (19.5, 81, 1.5),
        (21, 79, 1.5), (22.5, 82, .75), (23.25, 79, .75), (24, 77, 3.4), (24, 81, 3.4), (24, 84, 3.4)]


def componer():
    bajo, gi, gd, bat, sala, voz, limpia = (np.zeros(N) for _ in range(7))
    B, P, K = bombo(), palmas(), caja()
    # Antes del amanecer: pisada y palma, con espacio
    for c in range(3):
        t0 = c * 3
        for x, g in ((0, 1), (5, .55), (6, .9)):
            if t0 + x * X < 8.4: poner(bat, t0 + x * X, B, g)
        for x in (3, 9):
            if t0 + x * X < 8.4: poner(bat, t0 + x * X, P, .7); poner(sala, t0 + x * X, P, .5)
        for x, m, d in (RIFF_A, RIFF_B, RIFF_A)[c]:
            t = t0 + x * X
            if t >= 8.4: continue
            d = min(d * X, 8.5 - t)
            if m < 57: poner(bajo, t, cuerda(m - 12 if m > 45 else m, d, .25), .9 if c else .5)
            if c < 2: poner(limpia, t, cuerda(m + 12, d, .45, .997), .8 + .2 * c)  # guitarra casi limpia desde el inicio
            if c == 2: poner(gi, t, cuerda(m, d, .8), .9); poner(gd, t, cuerda(m, d, .7), .9)
    sube = np.arange(int(1.6 * SR)) / SR
    poner(sala, 6.9, filtro(rng.normal(size=len(sube)), 2500, "high") * (sube / 1.6) ** 3, .35)
    # Amanecer
    for c, (raiz, oct_) in enumerate(ACORDES):
        t0 = GOLPE + c * 3
        for x, g in ((0, 1), (2, .5), (5, .7), (6, .95), (8, .5)): poner(bat, t0 + x * X, B, g)
        for x in (3, 9): poner(bat, t0 + x * X, K, .85); poner(bat, t0 + x * X, P, .45); poner(sala, t0 + x * X, K, .5)
        for x in range(12): poner(bat, t0 + x * X, plato(.3 if x % 3 else .7, 16 if x % 3 else 6), .16 if x % 3 else .26)
        if c % 2 == 0: poner(bat, t0, plato(3, 1.5), .5); poner(sala, t0, plato(3, 1.5), .3)
        for x, d in ((0, 5), (5, 1), (6, 3), (9, 3)):
            for o in oct_ + (7, 19):
                poner(gi, t0 + x * X, cuerda(raiz + 12 + o, d * X, .9), .5); poner(gd, t0 + x * X + .012, cuerda(raiz + 12 + o, d * X, .75), .5)
            poner(bajo, t0 + x * X, cuerda(raiz, d * X, .4), 1)
        for x, m, d in (RIFF_A if c % 2 == 0 else RIFF_B):  # el riff sigue una octava arriba
            poner(gi if x % 2 else gd, t0 + x * X, cuerda(m + 12, d * X, 1), .28)
    for x in range(6, 12): poner(bat, 21 + x * X, K, .35 + (x - 6) * .1)
    for o in (0, 7, 12, 16, 19): poner(gi, 24, cuerda(53 + o, 4, .9, .9985), .55); poner(gd, 24.012, cuerda(53 + o, 4, .8, .9985), .55)
    poner(bajo, 24, cuerda(41, 4, .4, .999), 1); poner(bat, 24, B, 1.1); poner(bat, 24, plato(4, 1), .7); poner(sala, 24, K, .6)
    for t, m, d in CORO: poner(voz, t, coro(m, d + .12), 1.0); poner(voz, t, coro(m - 12, d + .12), .45)
    # Mezcla
    bajo = np.tanh(filtro(bajo, 700, "low") * 1.8) * .85 + ampli(bajo, 3) * .12
    gi, gd = ampli(gi, 9), ampli(gd, 7)
    limpia = filtro(np.tanh(limpia * 1.6), [140, 3200], "band")
    seco = limpia * .34 + np.stack([bajo + gi * .38 + gd * .09 + bat * .95, bajo + gd * .38 + gi * .09 + bat * .95])
    voz = filtro(voz, 350, "high")
    t = np.arange(int(2.2 * SR)) / SR; out = np.zeros_like(seco)
    for c in range(2):
        ir = filtro(rng.normal(size=len(t)), [250, 5500], "band") * np.exp(-t * 3); ir /= np.sqrt((ir ** 2).sum())
        envio = voz * .55 + sala * .5 + limpia * .18 + bat * .06 + (gi, gd)[c] * .05
        out[c] = seco[c] + voz * .30 + fftconvolve(envio, ir)[:N] * .5
    g = np.ones(N); a, b = int(8.5 * SR), int(GOLPE * SR); g[a:b] = np.maximum(.02, np.exp(-np.arange(b - a) / SR * 14)); out *= g  # silencio
    g[:] = 1; g[:b] = .8; out *= g
    out[:, -int(2 * SR):] *= np.linspace(1, 0, int(2 * SR)) ** 1.5
    out = np.tanh(out / np.percentile(np.abs(out), 99.7) * 1.25)
    return out / np.abs(out).max() * .89


def guardar(destino):
    with tempfile.TemporaryDirectory() as d:
        w = Path(d) / "a.wav"
        with wave.open(str(w), "wb") as f:
            f.setnchannels(2); f.setsampwidth(2); f.setframerate(SR); f.writeframes((componer().T * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(w), "-c:a", "libvorbis", "-q:a", "5", str(destino)], check=True)


if __name__ == "__main__":
    guardar(Path(sys.argv[1]))
