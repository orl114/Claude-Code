"""Sintetiza los efectos de sonido originales de Dos Cielos y su sound_definitions.json (requiere numpy, scipy y ffmpeg).
Uso: python3 tools/efectos.py   OJO: reemplaza los .ogg de RP/sounds/doscielos"""
import json, subprocess
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve

SR = 44100
SALIDA = Path(__file__).resolve().parent.parent / "RP/sounds"
rng = np.random.default_rng(8)
T = lambda d: np.arange(int(d * SR)) / SR
ruido = lambda d: rng.normal(size=int(d * SR))
filtro = lambda s, f, tipo, o=2: sosfilt(butter(o, f, tipo, fs=SR, output="sos"), s)
tono = lambda f: np.sin(2 * np.pi * np.cumsum(f) / SR)  # f es una curva de frecuencia


def barrido(d, f0, f1, ancho=.5):
    """Ruido cuyo centro se desliza de f0 a f1."""
    s = ruido(d); t = np.linspace(0, 1, len(s)); out = np.zeros_like(s); cs = np.geomspace(min(f0, f1), max(f0, f1), 9)
    c = f0 * (f1 / f0) ** t
    for q in cs: out += filtro(s, [q * (1 - ancho / 2), min(q * (1 + ancho / 2), 20000)], "band") * np.exp(-(np.log2(c / q) / .45) ** 2)
    return out / np.abs(out).max()


def cristal(d, f, n=9, cae=5):
    t = T(d); return sum(rng.uniform(.4, 1) / (1 + i * .3) * np.sin(2 * np.pi * f * r * t + i) * np.exp(-t * cae * (1 + i * .35)) for i, r in enumerate((1, 1.51, 2.24, 2.76, 3.42, 4.1, 5.43, 6.8, 8.2)[:n]))


def golpe(d, f=45, cae=3):
    t = T(d); return np.sin(2 * np.pi * (f * t + f * .16 * (1 - np.exp(-t * 18)))) * np.exp(-t * cae) + .5 * filtro(ruido(d), 500, "low") * np.exp(-t * cae * 1.6) + .3 * filtro(ruido(d), 3500, "low") * np.exp(-t * 40)


def sala(s, d=1.5, g=.35, agudo=6000):
    t = T(d); ir = filtro(ruido(d), [150, agudo], "band") * np.exp(-t * 4.5 / d); ir /= np.sqrt((ir ** 2).sum())
    out = np.concatenate([s, np.zeros(len(t))]); out[:len(s) + len(t) - 1] += g * fftconvolve(s, ir); return out


def con(base, *capas):
    """Suma capas (segundo, señal, ganancia)."""
    n = max([len(base)] + [int(a * SR) + len(s) for a, s, _ in capas]); out = np.zeros(n); out[:len(base)] = base
    for a, s, g in capas: i = int(a * SR); out[i:i + len(s)] += s * g
    return out


def campana_suave(d, curva): t = T(d); return np.interp(t, *zip(*curva))


def ascenso():
    """Nueve segundos exactos: respiración de aire, zumbido que sube y latidos cada vez más juntos; calla justo antes de la luz."""
    d = 9.0; t = T(d); u = t / d
    s = .35 * barrido(d, 180, 5200, .6) * u ** 1.6
    for r, g in ((1, .3), (1.5, .2), (2.003, .16), (3.01, .09)): s += g * tono(55 * r * 2 ** (u ** 1.7 * 2)) * (.15 + .85 * u ** 1.3) * (1 + .3 * np.sin(2 * np.pi * (2 + 9 * u) * t))
    x = .4
    while x < 8.3: s = con(s, (x, golpe(.7, 48, 7), .3 + .5 * x / d))[:len(t)]; x += 1.25 - x * .105
    for k in range(34): a = 8.3 * (k / 34) ** .7; s = con(s, (a, cristal(.6, 900 * 2 ** (a / 5) * rng.choice([1, 1.25, 1.5]), 5, 7), .015 + .04 * a / d))[:len(t)]
    return s * campana_suave(d, [(0, 0), (.4, 1), (8.55, 1), (8.72, 0), (9, 0)])[:len(s)]


def resplandor():
    d = 4.5; t = T(d); s = golpe(d, 38, 1.1) * 1.1 + .5 * barrido(d, 9000, 300, .7) * np.exp(-t * 1.6)
    for f in (262, 393, 524, 786, 1048, 1572, 2096): s += .11 * np.sin(2 * np.pi * f * t + rng.uniform(0, 6)) * (1 + .4 * np.sin(2 * np.pi * rng.uniform(3, 7) * t)) * np.exp(-t * .75) * np.clip(t / .04, 0, 1)
    for k in range(26): s = con(s, (k * .09 + rng.uniform(0, .05), cristal(1.2, rng.uniform(1400, 4200), 5, 5), .07 * (1 - k / 32)))
    return sala(s, 2.5, .4, 9000)


def rotura():
    s = golpe(.8, 70, 7) * .7 + .8 * filtro(ruido(.8), 2500, "high") * np.exp(-T(.8) * 13)
    for k in range(38): s = con(s, (rng.exponential(.28), cristal(.5, rng.uniform(1500, 6500), 5, 13), rng.uniform(.08, .3)))
    return sala(s[:int(2 * SR)], 1.2, .25, 9000)


def alarma():
    t = T(.9); return sala((tono(np.where(t < .28, 740, 555)) + .4 * tono(np.where(t < .28, 1486, 1117))) * np.exp(-(t % .28) * 5) * np.where(t < .56, 1, .0) * (1 + .5 * np.sin(2 * np.pi * 31 * t)), 1, .3)


def metal():
    t = T(1.1); s = sum(g * np.sin(2 * np.pi * f * t) * np.exp(-t * c) for f, g, c in ((187, 1, 6), (412, .8, 7), (683, .7, 8), (1094, .5, 10), (1721, .4, 13), (2890, .25, 18)))
    return sala(s + golpe(1.1, 80, 16) + .5 * filtro(ruido(1.1), 2000, "high") * np.exp(-t * 60), 1, .25)


def rumor():
    d = 3.4; t = T(d); s = filtro(ruido(d), 110, "low", 4); s /= np.abs(s).max(); q = filtro(ruido(d), [90, 420], "band") * (np.abs(filtro(ruido(d), 9, "low")) * 60) ** 2
    return (s + .5 * q / np.abs(q).max() + .4 * tono(34 + 5 * np.sin(2 * np.pi * .6 * t))) * np.sin(np.pi * t / d) ** .7


EFECTOS = {
    "rumor": rumor,
    "choque": lambda: sala(con(golpe(3, 34, 1.4), (0, barrido(3, 2500, 90, .8) * np.exp(-T(3) * 1.7), .8), (.12, golpe(2, 52, 3), .6)), 2.2, .4, 3000),
    "aros_giran": lambda: barrido(2.2, 400, 3800, .4) * T(2.2) / 2.2 * (.55 + .45 * np.sin(2 * np.pi * np.cumsum(3 + 12 * T(2.2)) / SR)) * campana_suave(2.2, [(0, 1), (2, 1), (2.2, 0)]),
    "aro_lanza": lambda: sala(barrido(.8, 700, 5200, .6) * np.sin(np.pi * T(.8) / .8) ** .8 + .25 * con(np.zeros(int(.8 * SR)), (.05, cristal(.7, 880, 6, 6), 1))[:int(.8 * SR)], .9, .25, 8000),
    "aro_crece": lambda: sala(golpe(.9, 60, 6) + .3 * tono(180 * 2 ** (T(.9) * 1.3)) * np.exp(-T(.9) * 4) + .12 * cristal(.9, 660, 7, 4), 1.2, .3),
    "aro_encaja": lambda: sala(cristal(1.4, 1175, 9, 4) * .5 + golpe(1.4, 120, 25) * .4, 1.4, .35, 9000),
    "aro_rompe": rotura, "alarma": alarma, "metal": metal,
    "meteoro": lambda: (barrido(2.6, 2600, 240, .7) * (.7 + .3 * filtro(ruido(2.6), 25, "low") * 12) + .4 * filtro(ruido(2.6), 160, "low")) * campana_suave(2.6, [(0, 0), (.5, .7), (1.8, 1), (2.6, 0)]),
    "gravedad_aviso": lambda: tono(70 + 45 * (T(2.1) / 2.1) ** 2) * (.6 + .4 * np.sin(2 * np.pi * np.cumsum(4 + 7 * T(2.1)) / SR)) * campana_suave(2.1, [(0, 0), (1.9, 1), (2.1, 0)]) + .25 * barrido(2.1, 200, 1500) * T(2.1) / 2.1 * campana_suave(2.1, [(0, 1), (2, 1), (2.1, 0)]),
    "gravedad_pulso": lambda: sala(tono(150 * np.exp(-T(1.6) * 2.4) + 30) * np.exp(-T(1.6) * 2) + .5 * barrido(1.6, 3000, 120, .8) * np.exp(-T(1.6) * 4), 1.4, .3, 3000),
    "elegido": lambda: sala(con(np.zeros(SR * 2), *[(i * .16, cristal(1.6, f, 6, 3), .4) for i, f in enumerate((440, 660, 990, 1320))]), 2, .45, 9000),
    "ascenso": ascenso, "resplandor": resplandor,
    "empuje": lambda: sala(con(golpe(1.8, 42, 2.4), (0, barrido(1.8, 160, 1900, .8) * np.sin(np.pi * T(1.8) / 1.8), .7)), 1.5, .3, 4000),
    "expulsion": lambda: (.5 * barrido(3, 120, 6500, .7) + .5 * tono(48 * 2 ** (T(3) * .9)) + .25 * tono(72.2 * 2 ** (T(3) * .9))) * (.25 + .75 * (T(3) / 3) ** 1.4) * campana_suave(3, [(0, 0), (.1, 1), (2.93, 1), (3, 0)]),
    "calma": lambda: sala(con(golpe(5, 36, 1.2) * .9 + barrido(5, 5000, 180, .7) * np.exp(-T(5) * .9) * .5, *[(.5 + k * .13 + rng.uniform(0, .1), cristal(1.5, rng.choice([1047, 1319, 1568, 2093, 2637]), 5, 4), .09) for k in range(24)]), 2.5, .4, 9000),
}


def guardar_todo():
    carpeta = SALIDA / "doscielos"; carpeta.mkdir(parents=True, exist_ok=True)
    def escribir(par):
        n, s = par; s = s - s.mean(); s = np.tanh(s / np.abs(s).max() * 1.4); s *= .89 / np.abs(s).max(); f = min(300, len(s)); s[-f:] *= np.linspace(1, 0, f)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", str(carpeta / f"{n}.ogg")], input=(s * 32767).astype("<i2").tobytes(), check=True)
    with ThreadPoolExecutor(4) as ex: list(ex.map(escribir, [(n, f()) for n, f in EFECTOS.items()]))
    (SALIDA / "sound_definitions.json").write_text(json.dumps({"format_version": "1.14.0", "sound_definitions": {
        f"doscielos.{n}": {"category": "player", "min_distance": 200.0, "max_distance": 400.0, "sounds": [f"sounds/doscielos/{n}"]} for n in EFECTOS}}, indent=2) + "\n")


if __name__ == "__main__":
    guardar_todo()
