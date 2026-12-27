"""Pieza original para el Heraldo del Alba: ritmo lento y marcado en do menor que amanece en do mayor.
12/8 a 80 pulsos por minuto (compás de 3 s; el cuarto empieza en el segundo 9).
Uso: python3 tools/musica_noche.py salida.ogg   (requiere numpy, scipy y ffmpeg)"""
import subprocess, sys, tempfile, wave
from pathlib import Path
import numpy as np
from scipy.signal import fftconvolve
from musica import coro, cuerda, campana
from musica_piano import piano, poner, filtro, SR, DUR, N, rng
from musica_rock import bombo, palmas, caja, plato, cuerda as pulsada

X, LUZ = .25, 9.0
# Tema propio (tresillo, nota, duración); la versión con luz usa el mismo dibujo en modo mayor
TEMA_1 = [(0, 60, 3), (3, 67, 2), (5, 68, 1), (6, 63, 3), (9, 62, 2), (11, 59, 1)]
TEMA_2 = [(0, 60, 3), (3, 65, 2), (5, 63, 1), (6, 56, 3), (9, 55, 3)]
LUZ_1 = [(0, 72, 3), (3, 79, 2), (5, 81, 1), (6, 76, 3), (9, 74, 2), (11, 71, 1)]
LUZ_2 = [(0, 72, 3), (3, 77, 2), (5, 76, 1), (6, 81, 3), (9, 79, 3)]
LUZ_3 = [(0, 76, 3), (3, 84, 2), (5, 83, 1), (6, 81, 3), (9, 79, 3)]
LUZ_4 = [(0, 74, 3), (3, 79, 3), (6, 81, 3), (9, 83, 3)]
ANTES = [(TEMA_1, (36, 43)), (TEMA_2, (41, 43)), (TEMA_1, (36, 43))]
# (tema, [(tresillo, bajo, acorde)])
DESPUES = [(LUZ_1, [(0, 36, (60, 64, 67, 72)), (9, 43, (59, 62, 67, 71))]), (LUZ_2, [(0, 41, (60, 65, 69, 72)), (9, 40, (60, 64, 67, 72))]),
           (LUZ_3, [(0, 45, (60, 64, 69, 72)), (9, 43, (59, 64, 67, 71))]), (LUZ_2, [(0, 41, (60, 65, 69, 72)), (9, 36, (60, 64, 67, 72))]),
           (LUZ_4, [(0, 38, (62, 65, 69, 74)), (6, 43, (62, 67, 71, 74))])]


def componer():
    pi, bajo, bat, sala, coros, cu, br = (np.zeros((2, N)) for _ in range(7))
    B, P, K = bombo(), palmas(), caja()
    for c, (tema, bajos) in enumerate(ANTES):
        t0 = c * 3
        for x, m, d in tema:
            t = t0 + x * X
            if t >= 8: continue
            d = min(d * X, 8.3 - t); g = .62 + .08 * c
            poner(pi, t, piano(m, d + .5, g), .9, .1); poner(pi, t, piano(m - 12, d + .5, g), .8, -.2)
            if c == 2: poner(pi, t, piano(m + 12, d + .5, .5), .4, .3)
        for x, m in ((0, bajos[0]), (6, bajos[0]), (9, bajos[1])):
            if t0 + x * X < 8: poner(pi, t0 + x * X, piano(m - 12, 1.2, .8), .7, -.3); poner(bajo, t0 + x * X, pulsada(m, .7 if x else 1.3, .25), .6 + .15 * c)
        for x, g in ((0, 1), (5, .5), (6, .9)):
            if t0 + x * X < 8: poner(bat, t0 + x * X, B, g * (.8 + .1 * c))
        for x in (3, 9):  # el golpe seco que marca el paso
            if t0 + x * X < 8: poner(bat, t0 + x * X, P, .55 + .1 * c); poner(sala, t0 + x * X, P, .5)
        if c: 
            for m in (48, 55, 60): poner(cu, t0, cuerda(m, 3 if c == 1 else 2.2, .3, .6), .06 * c)
    for c, (tema, acordes) in enumerate(DESPUES):
        t0 = LUZ + c * 3
        for x, m, d in tema:
            t = t0 + x * X
            poner(pi, t, piano(m, d * X + .8, .95), .85, .15); poner(pi, t, piano(m - 12, d * X + .8, .85), .7, -.05); poner(pi, t, piano(m + 12, d * X + .8, .6), .3, .3)
            poner(coros, t, coro(m, d * X + .3, 1), .20, .1); poner(coros, t, coro(m + 12, d * X + .3, .8), .05, -.2)
        for i, (x, b, ac) in enumerate(acordes):
            fin = acordes[i + 1][0] if i + 1 < len(acordes) else 12; d = (fin - x) * X
            for k, n in enumerate(ac):
                poner(pi, t0 + x * X, piano(n, d + .5, .75), .4, (k - 1.5) * .25); poner(coros, t0 + x * X, coro(n, d + .4, .9), .17, (k - 1.5) * .45); poner(cu, t0 + x * X, cuerda(n, d + .4, .6, .15), .09, (1.5 - k) * .5)
            for y in range(x, fin, 3): poner(bajo, t0 + y * X, pulsada(b, .75, .35), .95)
            for o in (-12, 0): poner(pi, t0 + x * X, piano(b + o, d + .5, .9), .6, -.3)
            poner(br, t0 + x * X, campana(ac[3] + 12, 3), .07, .4 * (-1) ** c)
        for x, g in ((0, 1.05), (5, .55), (6, 1)): poner(bat, t0 + x * X, B, g)
        for x in (3, 9): poner(bat, t0 + x * X, K, .7); poner(bat, t0 + x * X, P, .5); poner(sala, t0 + x * X, K, .5)
        for x in range(0, 12, 3): poner(bat, t0 + x * X, plato(.6, 7), .16)
        if c in (0, 2, 4): poner(bat, t0, plato(3.5, 1.3), .5)
    for k, n in enumerate((24, 36, 43, 48, 55, 60, 64, 67, 72, 76, 84)): poner(pi, 24 + k * .03, piano(n, 4.4, .8), .55, -.5 + k * .1)
    for k, n in enumerate((60, 64, 67, 72, 79, 84)): poner(coros, 24, coro(n, 4.4, .8), .18, (k - 2.5) * .3); poner(cu, 24, cuerda(n, 4.4, .5, .3), .08)
    for k, n in enumerate((84, 88, 91, 96)): poner(br, 24.75 + k * .25, campana(n, 3.4), .06, (k - 1.5) * .4)
    poner(bat, 24, B, 1.1); poner(bat, 24, plato(4, 1), .5); poner(bajo, 24, pulsada(36, 4, .3, .999), 1)
    bajo = np.tanh(filtro(bajo, 600, "low") * 1.6)
    t = np.arange(int(3.2 * SR)) / SR; out = pi * .9 + bajo * .6 + bat * .8 + coros * .85 + cu * .8 + br * .7
    for c in range(2):
        ir = filtro(rng.normal(size=len(t)), [220, 6500], "band") * np.exp(-t * 2) * np.clip(t / .015, 0, 1); ir /= np.sqrt((ir ** 2).sum())
        out[c] += fftconvolve(pi[c] * .28 + coros[c] * .6 + cu[c] * .4 + br[c] * .8 + sala[c] * .45, ir)[:N] * .7
    g = np.ones(N); a, b = int(8.1 * SR), int(LUZ * SR)
    g[:b] = .85; g[a:b] *= np.maximum(.03, np.exp(-np.arange(b - a) / SR * 3.2)); out *= g  # se apaga antes de la luz
    out[:, -int(2.5 * SR):] *= np.linspace(1, 0, int(2.5 * SR)) ** 1.5
    return np.tanh(out / np.percentile(np.abs(out), 99.8) * 1.2) / np.tanh(1.6) * .85


def guardar(destino):
    m = componer(); m *= .89 / np.abs(m).max()
    with tempfile.TemporaryDirectory() as d:
        w = Path(d) / "a.wav"
        with wave.open(str(w), "wb") as f:
            f.setnchannels(2); f.setsampwidth(2); f.setframerate(SR); f.writeframes((m.T * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(w), "-c:a", "libvorbis", "-q:a", "5", str(destino)], check=True)


if __name__ == "__main__":
    guardar(Path(sys.argv[1]))
