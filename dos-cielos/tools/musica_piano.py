"""Pieza original para piano del Heraldo del Alba, en fa mayor (requiere numpy, scipy y ffmpeg).
4/4 a 80 pulsos por minuto: cada compás dura 3 s y el cuarto empieza en el segundo 9.
Uso: python3 tools/musica_piano.py salida.ogg"""
import subprocess, sys, tempfile, wave
from pathlib import Path
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve
from musica import coro, cuerda, campana

SR, DUR, P, LUZ = 44100, 29.0, .75, 9.0
N = int(SR * DUR)
rng = np.random.default_rng(33)
hz = lambda m: 440 * 2 ** ((m - 69) / 12)
filtro = lambda s, f, tipo, o=2: sosfilt(butter(o, f, tipo, fs=SR, output="sos"), s)


def piano(m, d, fuerza):
    """Parciales algo inarmónicos, tres cuerdas por nota, caída doble y golpe suave de martillo."""
    f = hz(m); cola = .5; t = np.arange(int((d + cola) * SR)) / SR; s = np.zeros_like(t)
    B = 1e-4 * 2 ** ((m - 60) / 14); cae = .55 * 2 ** ((m - 60) / 17)
    for k in range(1, 22):
        fk = f * k * np.sqrt(1 + B * k * k)
        if fk > 11000: break
        amp = np.exp(-(k - 1) * (.62 - .32 * fuerza)) / k ** .5 * (abs(np.sin(np.pi * k / 7.3)) + .15)
        caida = .72 * np.exp(-t * cae * (1.5 + .35 * k)) + .28 * np.exp(-t * cae * (.4 + .12 * k))
        for det in (-.35, 0, .4): s += amp * caida * np.sin(2 * np.pi * fk * (1 + det * 4e-4) * t + rng.uniform(0, 6.28)) / 3
    s += filtro(rng.normal(size=len(t)), 900, "low") * np.exp(-t * 70) * .10 * fuerza
    a = int(.004 * SR); s[:a] *= np.linspace(0, 1, a)
    r = int(cola * SR); s[-r:] *= np.linspace(1, 0, r) ** 2
    return s * fuerza


def poner(mix, t, s, g=1.0, pan=0.0):
    i = max(0, int(t * SR)); n = min(s.shape[-1], N - i)
    if n > 0:
        mix[0, i:i + n] += s[:n] * g * np.sqrt((1 - pan) / 2); mix[1, i:i + n] += s[:n] * g * np.sqrt((1 + pan) / 2)


# (bajo, notas del arpegio). La cuarta menor (si bemol menor) da el color de "cielo que se abre"
ANTES = [(41, (60, 67, 69, 72)), (38, (57, 65, 69, 76)), (34, (58, 62, 69, 72))]
DESPUES = [(41, (60, 65, 69, 72)), (40, (60, 64, 69, 72)), (38, (58, 65, 70, 74)), (37, (58, 65, 67, 73)), (36, (60, 65, 69, 72))]
# (pulso, nota, duración en pulsos)
MEL_A = [(0, 81, 1.5), (1.5, 79, .5), (2, 84, 2), (4, 88, 1), (5, 86, .5), (5.5, 84, .5), (6, 81, 2), (8, 82, 1), (9, 86, .5), (9.5, 84, 1.5)]
MEL_B = [(0, 84, 1.5), (1.5, 86, .5), (2, 89, 2), (4, 88, 1), (5, 84, .5), (5.5, 81, 2), (8, 82, 1), (9, 86, 1), (10, 89, 1), (11, 93, 1),
         (12, 91, 1.5), (13.5, 89, .5), (14, 85, 2), (16, 84, 1), (17, 89, 1), (18, 88, 1), (19, 84, 1), (20, 89, 5)]


def componer():
    pi, coros, cu, br = (np.zeros((2, N)) for _ in range(4))
    hum = lambda: rng.normal() * .009  # pequeñas imprecisiones de una mano real
    # Piano solo
    for c, (b, ac) in enumerate(ANTES):
        t = c * 4 * P; g = .42 + c * .07
        poner(pi, t + abs(hum()), piano(b, 3.2, g), .8, -.3); poner(pi, t + abs(hum()), piano(b + 12, 3.2, g * .7), .5, -.25)
        for q in range(8 if c < 2 else 5):
            poner(pi, t + q * P / 2 + abs(hum()), piano(ac[(0, 1, 2, 3, 2, 1, 2, 3)[q]], 1.5, g * (.62 if q % 2 else .72)), .55, -.05 + q * .03)
        if c: 
            for x in ac: poner(coros, t, coro(x, 3.3, .3), .05 * c)
    for q, m, d in MEL_A: poner(pi, q * P + abs(hum()), piano(m, d * P + .6, .62), .85, .2)
    for k, m in enumerate((72, 74, 77, 79, 82, 84, 86, 89, 91, 94)): poner(pi, 8.1 + k * .085, piano(m, 1, .3 + k * .025), .6, -.3 + k * .07)
    # La luz
    for c, (b, ac) in enumerate(DESPUES):
        t = LUZ + c * 4 * P; g = .9 if c == 0 else .8
        for o in (0, 12): poner(pi, t, piano(b - 12 + o, 3.4, g), .75, -.3)
        for q in range(16):
            esc = ac + tuple(x + 12 for x in ac); n = esc[(0, 1, 2, 3, 4, 5, 6, 7, 6, 5, 4, 3, 4, 3, 2, 1)[q]]
            poner(pi, t + q * P / 4 + abs(hum()) * .5, piano(n, 1.1, .5 if q % 4 else .62), .42, -.3 + .6 * ((n - 57) / 36))
        for k, x in enumerate(ac):
            poner(coros, t, coro(x, 3.5, .9), .22, (k - 1.5) * .4); poner(coros, t, coro(x + 12, 3.5, .7), .10, (1.5 - k) * .4)
            poner(cu, t, cuerda(x, 3.5, .6, .3), .10, (1.5 - k) * .5)
        poner(cu, t, cuerda(b, 3.5, .4, .2), .20)
        for q in range(4): poner(br, t + q * P, campana(ac[(3, 1, 2, 3)[q]] + 24, 3), .05, .6 * (-1) ** q)
    for q, m, d in MEL_B:
        t = LUZ + q * P + abs(hum())
        poner(pi, t, piano(m, d * P + .8, .92), .95, .15); poner(pi, t, piano(m - 12, d * P + .8, .7), .55, .05)
        poner(coros, t, coro(m, d * P + .3, 1), .13, .1)
    # Acorde final
    for k, x in enumerate((29, 41, 48, 53, 57, 60, 65, 69, 72, 77, 81)): poner(pi, 24 + k * .045, piano(x, 4.4, .7), .55, -.5 + k * .1)
    for k, x in enumerate((60, 65, 69, 72, 77, 84)): poner(coros, 24, coro(x, 4.4, .8), .18, (k - 2.5) * .3); poner(cu, 24, cuerda(x, 4.4, .5, .4), .07)
    for k, x in enumerate((89, 93, 96, 101)): poner(br, 24.6 + k * .28, campana(x, 3.5), .05, (k - 1.5) * .4)
    # Sala amplia y luminosa
    t = np.arange(int(3.6 * SR)) / SR; out = pi + coros * .8 + cu * .8 + br * .8
    for c in range(2):
        ir = filtro(rng.normal(size=len(t)), [220, 7000], "band") * np.exp(-t * 1.75) * np.clip(t / .02, 0, 1); ir /= np.sqrt((ir ** 2).sum())
        out[c] += fftconvolve(pi[c] * .30 + coros[c] * .7 + cu[c] * .5 + br[c] * .9, ir)[:N] * .75
    out[:, -int(2.5 * SR):] *= np.linspace(1, 0, int(2.5 * SR)) ** 1.5
    return np.tanh(out / np.abs(out).max() * 1.5) / np.tanh(1.5) * .89


def guardar(destino):
    Path(destino).parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as d:
        w = Path(d) / "a.wav"
        with wave.open(str(w), "wb") as f:
            f.setnchannels(2); f.setsampwidth(2); f.setframerate(SR); f.writeframes((componer().T * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(w), "-c:a", "libvorbis", "-q:a", "5", str(destino)], check=True)


if __name__ == "__main__":
    guardar(sys.argv[1])
