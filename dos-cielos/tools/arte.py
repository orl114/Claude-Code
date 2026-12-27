"""Texturas detalladas de Dos Cielos (requiere numpy y Pillow)."""
import numpy as np
from PIL import Image

rng = np.random.default_rng(11)


def _suave(t):
    return t * t * (3 - 2 * t)


def ruido3(p, semilla):
    """Ruido de valor en 3D; al muestrear una esfera no deja costuras."""
    tabla = np.random.default_rng(semilla).random((32, 32, 32))
    i = np.floor(p).astype(int)
    f = _suave(p - i)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (f[..., 0] if dx else 1 - f[..., 0]) * (f[..., 1] if dy else 1 - f[..., 1]) * (f[..., 2] if dz else 1 - f[..., 2])
                out = out + w * tabla[(i[..., 0] + dx) % 32, (i[..., 1] + dy) % 32, (i[..., 2] + dz) % 32]
    return out


def fbm(p, semilla, octavas=5):
    total, amp, s = 0, 0.5, 0
    for o in range(octavas):
        total = total + amp * ruido3(p * 2 ** o + 7.3 * o, semilla + o)
        s += amp
        amp *= 0.55
    return total / s


def rampa(v, paradas):
    xs = [a for a, _ in paradas]
    return np.stack([np.interp(v, xs, [c[k] for _, c in paradas]) for k in range(3)], -1)


def unir(a, b, m):
    return a * (1 - m[..., None]) + np.array(b) * m[..., None]


def planeta(lado=1024, angulo=.68, roto=False):
    """Casquete de una esfera enorme, mirado desde abajo: selvas de musgo, desiertos ocres, mares de vidrio y grietas con luz propia."""
    e = (np.arange(lado) + .5) / lado * 2 - 1
    be, al = np.meshgrid(e * angulo, -e * angulo)
    d = np.stack([np.cos(al) * np.sin(be), -np.cos(al) * np.cos(be), -np.sin(al)], -1)
    v0, dir3 = np.hypot(al, be) / angulo, d
    d = d * 3.7  # más detalle por ángulo: el planeta es inmenso
    p = d * 2.2 + 10
    curva = np.stack([fbm(p + 3, 50, 3), fbm(p + 9, 60, 3), fbm(p + 15, 70, 3)], -1) - .5
    h = fbm(p + curva * 1.6, 1, 7)
    h = (h - h.min()) / (h.max() - h.min())
    humedad = fbm(d * 3 + 20 + curva, 20, 4)
    seco = rampa(h, [(0, (12, 40, 56)), (.36, (22, 84, 96)), (.42, (70, 146, 140)), (.45, (196, 170, 116)), (.62, (168, 116, 66)), (.8, (112, 72, 56)), (1, (214, 190, 170))])
    verde = rampa(h, [(0, (12, 40, 56)), (.36, (22, 84, 96)), (.42, (70, 146, 140)), (.45, (130, 146, 84)), (.62, (62, 104, 66)), (.8, (52, 74, 62)), (1, (196, 204, 190))])
    m = np.clip((humedad - .44) * 9, 0, 1)
    c = seco * (1 - m[..., None]) + verde * m[..., None]
    # Cráteres
    for _ in range(70):
        v = dir3[rng.integers(lado), rng.integers(lado)]
        r = rng.uniform(.012, .06)
        q = np.linalg.norm(dir3 - v, axis=-1) / r
        borde = np.exp(-((q - 1) / .14) ** 2)
        h = h + borde * .06 - np.where(q < 1, (1 - q ** 2) * .07, 0)
        c = unir(c, (44, 40, 44), np.where(q < .92, .35 * (1 - q * .5), 0))
        c = unir(c, (226, 204, 176), borde * .4)
    # Relieve iluminado
    gx = (np.roll(h, -1, 1) - np.roll(h, 1, 1))
    gy = np.gradient(h, axis=0)
    luz = np.clip(1 - (gx * .8 + gy * 1.4) * 17, .5, 1.45)
    c = c * luz[..., None]
    # Nubes finas en espiral
    nubes = fbm(d * np.array([1.6, 4.2, 3.4]) + 40 + curva * 3, 90, 5)
    c = unir(c, (236, 206, 214), np.clip((nubes - .57) * 5, 0, .55))
    # Grietas
    cresta = 1 - np.abs(fbm(d * 4.2 + 60 + curva * 2.2, 120, 4) - .5) * 2
    corte = .955 if roto else .985
    brasa = np.clip((cresta - corte) / (1 - corte) * 1.7, 0, 1)
    if not roto:
        brasa = brasa * np.clip((humedad - .47) * 14, 0, 1)
    halo = np.clip((cresta - corte + .05) / .05, 0, 1) * (.55 if roto else .15)
    c = unir(c, (150, 44, 52), halo)
    c = c * (1 - brasa[..., None]) + rampa(brasa, [(0, (224, 70, 60)), (.6, (255, 138, 98)), (1, (255, 226, 178))]) * brasa[..., None]
    c = unir(c, (176, 80, 106), np.clip((v0 - .62) * 2.6, 0, .85))  # la atmósfera difumina la orilla
    alfa = np.clip(105 * (1 - brasa) - halo * 40, 2, 255)  # alfa bajo = más luz propia
    return Image.fromarray(np.dstack([np.clip(c, 0, 255), alfa]).astype(np.uint8), "RGBA")


def _bisel(c, grosor, claro, oscuro):
    al, an = c.shape[:2]
    for g in range(min(grosor, al // 2, an // 2)):
        f = 1 - g / grosor
        c[g, g:an - g] += claro * f; c[g:al - g, g] += claro * f
        c[al - 1 - g, g:an - g] -= oscuro * f; c[g:al - g, an - 1 - g] -= oscuro * f
    return c


def placa(ancho, alto, tipo="hierro", remaches=True, semilla=0):
    """Metal cepillado con bisel, óxido, rayones y remaches."""
    g = np.random.default_rng(semilla + 500)
    y, x = np.mgrid[0:alto, 0:ancho].astype(float)
    z = np.zeros_like(x)
    base = {"hierro": (126, 134, 146), "cobre": (190, 104, 66), "oscuro": (70, 76, 90)}[tipo]
    c = np.ones((alto, ancho, 3)) * base
    cepillo = g.normal(0, 1, (alto, 1)) * 5 + g.normal(0, 3.5, (alto, ancho))
    c += cepillo[..., None]
    c += (np.sin((x + y * .6) / max(ancho, 24) * 5 + semilla) * 13)[..., None]  # reflejo diagonal
    mancha = fbm(np.stack([x / 13 + semilla, y / 13, z + 3], -1), 200 + semilla, 4)
    if tipo == "cobre":
        c = unir(c, (88, 162, 142), np.clip((mancha - .55) * 7, 0, .85))
        c = unir(c, (110, 52, 38), np.clip((.40 - mancha) * 6, 0, .6))
    else:
        c = unir(c, (136, 78, 50), np.clip((mancha - .6) * 7, 0, .75))
        c = unir(c, (46, 48, 58), np.clip((.40 - mancha) * 5, 0, .5))
    for _ in range(max(2, ancho * alto // 700)):
        a, b, l = g.integers(0, ancho), g.integers(0, alto), g.integers(3, max(4, ancho // 4))
        for k in range(l):
            if a + k < ancho and 0 <= b + k // 3 < alto:
                c[b + k // 3, a + k] += 38
    c = _bisel(c, max(1, min(ancho, alto) // 9), 52, 58)
    if remaches and min(ancho, alto) >= 20:
        q = min(ancho, alto) // 6
        for cx in (q, ancho - 1 - q):
            for cy in (q, alto - 1 - q):
                r = np.hypot(x - cx, y - cy) / max(1.6, q * .5)
                c = np.where((r < 1)[..., None], np.array(base) * 1.1 - ((x - cx) + (y - cy))[..., None] * 14 / max(1, q * .5), c)
                c = np.where(((r >= 1) & (r < 1.5))[..., None], c * .55, c)
    return np.clip(c, 0, 255)


def faceta(ancho, alto, tono, semilla=0):
    """Cristal tallado: facetas con brillo distinto, vetas internas y filo luminoso. Devuelve color y alfa."""
    g = np.random.default_rng(semilla + 900)
    pal = {"turquesa": [(0, (12, 74, 104)), (.45, (34, 176, 188)), (.8, (120, 240, 226)), (1, (236, 255, 252))],
           "violeta": [(0, (40, 28, 104)), (.45, (104, 92, 220)), (.8, (172, 164, 255)), (1, (244, 240, 255))],
           "alba": [(0, (255, 176, 40)), (.45, (255, 214, 92)), (.8, (255, 242, 176)), (1, (255, 255, 240))],
           "coral": [(0, (96, 14, 40)), (.45, (226, 62, 74)), (.8, (255, 160, 130)), (1, (255, 240, 226))],
           "dorado": [(0, (142, 62, 18)), (.45, (240, 156, 44)), (.8, (255, 218, 122)), (1, (255, 252, 226))]}[tono]
    y, x = np.mgrid[0:alto, 0:ancho].astype(float)
    n = max(4, ancho * alto // 170)
    px, py, val = g.uniform(0, ancho, n), g.uniform(0, alto, n), g.uniform(.2, .72, n)
    dist = np.stack([np.hypot((x - a) * .8 + (y - b) * .4, (y - b) * 1.3) for a, b in zip(px, py)])
    orden = np.sort(dist, 0)
    v = val[np.argmin(dist, 0)] + (y / alto - .5) * -.22
    arista = np.clip(1 - (orden[1] - orden[0]) / 1.1, 0, 1)
    v = v + arista * .32
    b = np.minimum(np.minimum(x, ancho - 1 - x), np.minimum(y, alto - 1 - y))
    v = np.where(b < max(1, min(ancho, alto) // 12), np.maximum(v, .93), v)
    v = np.clip(v + g.normal(0, .02, v.shape), 0, 1)
    return rampa(v, pal), 95 * (1 - v) + 4


class Lienzo:
    """Atlas en unidades de UV; `k` son los píxeles por unidad."""
    def __init__(self, unidades, k):
        self.k, n = k, unidades * k
        self.a = np.zeros((n, n, 4)); self.a[..., 3] = 255

    def poner(self, u, v, w, h, color, alfa=255):
        k = self.k
        x0, y0, x1, y1 = [int(round(q * k)) for q in (u, v, u + w, v + h)]
        self.a[y0:y1, x0:x1, :3] = color
        self.a[y0:y1, x0:x1, 3] = alfa

    def medida(self, w, h):
        return max(1, int(round(w * self.k))), max(1, int(round(h * self.k)))

    def imagen(self):
        return Image.fromarray(np.clip(self.a, 0, 255).astype(np.uint8), "RGBA")


def caras_caja(c):
    """Rectángulos (u, v, ancho, alto) de las seis caras de un cubo con UV de caja."""
    (w, h, d), (u, v) = c["size"], c["uv"]
    return [r for r in [(u + d, v, w, d), (u + d + w, v, w, d), (u, v + d, d, h), (u + d, v + d, w, h),
                        (u + d + w, v + d, d, h), (u + 2 * d + w, v + d, w, h)] if r[2] >= .5 and r[3] >= .5]
