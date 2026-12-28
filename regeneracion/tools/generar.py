"""Genera los JSON, texturas y sonidos de Regeneración y empaqueta dist/. Requiere pillow, numpy, scipy y ffmpeg.
OJO: sobrescribe lo que hayas editado a mano. Para solo empaquetar: python3 tools/generar.py empaquetar"""
import json, subprocess, sys, zipfile
from pathlib import Path

R = Path(__file__).resolve().parent.parent
BP, RP, NS, V = R / "BP", R / "RP", "regeneracion:", [0, 8, 0]
U = "b2d64c10-7e3f-4a58-9d21-5c0e8f7a1b0"


def esc(ruta, d):
    ruta.parent.mkdir(parents=True, exist_ok=True); ruta.write_text(json.dumps(d, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def generar():
    import numpy as np
    from PIL import Image, ImageDraw
    from scipy.signal import butter, sosfilt
    rng = np.random.default_rng(4)
    cab = lambda n, d, u: {"name": n, "description": d, "uuid": U + u, "version": V, "min_engine_version": MOTOR}
    esc(BP / "manifest.json", {"format_version": 2, "header": cab("Regeneración (comportamiento)", "Pierde partes y vuelve a crecerlas. Contiene sangre.", "1"),
        "modules": [{"type": "data", "uuid": U + "2", "version": V}, {"type": "script", "language": "javascript", "uuid": U + "3", "version": V, "entry": "scripts/main.js"}],
        "dependencies": [{"uuid": U + "4", "version": V}, {"module_name": "@minecraft/server", "version": API}]})
    esc(RP / "manifest.json", {"format_version": 2, "header": cab("Regeneración (recursos)", "Modelos, animaciones, partículas y sonidos", "4"), "modules": [{"type": "resources", "uuid": U + "5", "version": V}]})
    ITEMS = {"pulso": ("Pulso Vital", "Regenerarse"), "brazo": ("Brazo Arrojadizo", "Lanzar brazo"), "garra": ("Garra", "Arrancar")}
    for i_, (nombre, boton) in ITEMS.items():
        esc(BP / f"items/{i_}.json", {"format_version": "1.21.60", "minecraft:item": {"description": {"identifier": NS + i_, "menu_category": {"category": "equipment"}}, "components": {
            "minecraft:display_name": {"value": nombre}, "minecraft:icon": NS + i_, "minecraft:max_stack_size": 1, "minecraft:allow_off_hand": False,
            "minecraft:can_destroy_in_creative": False, "minecraft:interact_button": boton, "minecraft:hand_equipped": i_ == "brazo"}}})
    esc(RP / "textures/item_texture.json", {"resource_pack_name": "regeneracion", "texture_name": "atlas.items", "texture_data": {NS + i_: {"textures": f"textures/items/regeneracion_{i_}"} for i_ in ITEMS}})
    n_ = lambda lim, de: {"type": "int", "range": [0, lim], "default": de, "client_sync": True}
    COLOR = {NS + "steve": {"type": "bool", "default": False, "client_sync": True}, NS + "mini": {"type": "bool", "default": False, "client_sync": True}, NS + "piel": n_(9, 3), NS + "color": n_(15, 1), NS + "color2": n_(15, 2)}
    esc(BP / "entities/parte.json", {"format_version": "1.21.60", "minecraft:entity": {"description": {"identifier": NS + "parte", "is_spawnable": False, "is_summonable": True,
        "properties": {NS + "tipo": {"type": "int", "range": [0, 16], "default": 0, "client_sync": True},
            **COLOR}}, "components": {
        "minecraft:type_family": {"family": ["inanimate", "regeneracion"]}, "minecraft:collision_box": {"width": 0.3, "height": 0.3}, "minecraft:health": {"value": 1, "max": 1},
        "minecraft:damage_sensor": {"triggers": [{"cause": "all", "deals_damage": "no"}]}, "minecraft:physics": {}, "minecraft:fire_immune": {},
        "minecraft:pushable": {"is_pushable": False, "is_pushable_by_piston": True}, "minecraft:transient": {}}}})

    esc(BP / "entities/herida.json", {"format_version": "1.21.60", "minecraft:entity": {"description": {"identifier": NS + "herida", "is_spawnable": False, "is_summonable": True,
        "properties": {NS + "parte": {"type": "int", "range": [0, 17], "default": 0, "client_sync": True}, **COLOR, NS + "vaiven": {"type": "float", "range": [0.0, 1.0], "default": 0.0, "client_sync": True}, NS + "crece": {"type": "bool", "default": False, "client_sync": True}}}, "components": {
        "minecraft:type_family": {"family": ["inanimate", "regeneracion"]}, "minecraft:collision_box": {"width": 0, "height": 0}, "minecraft:health": {"value": 1, "max": 1},
        "minecraft:damage_sensor": {"triggers": [{"cause": "all", "deals_damage": "no"}]}, "minecraft:physics": {"has_gravity": False, "has_collision": False}, "minecraft:fire_immune": {},
        "minecraft:pushable": {"is_pushable": False, "is_pushable_by_piston": False}, "minecraft:transient": {}}}})
    # Modelos con tres huesos: "piel" y "tinte" cambian de color; "fijo" es herida, hueso, zapato y ojos
    CARAS = ("north", "south", "east", "west", "up", "down")
    LISO, FIBRA, HUESO, ZAPATO, OJO, OSCURO, TENDON, GRASA, TRIPA = [0, 0, 32, 32], [0, 0, 16, 16], [16, 0, 8, 8], [0, 16, 8, 8], [24, 0, 8, 8], [16, 16, 16, 8], [16, 24, 16, 8], [16, 8, 8, 8], [24, 8, 8, 8]
    r3 = lambda q: [round(float(x), 3) for x in q]
    def cubos(l):
        out = []
        for o, s, z, *g_ in l:
            q = {"origin": r3(o), "size": r3(s), "uv": {k: {"uv": z[:2], "uv_size": z[2:]} for k in CARAS}}
            if g_: q["pivot"], q["rotation"] = r3([o[i] + s[i] / 2 for i in range(3)]) if len(g_) == 1 else r3(g_[1]), r3(g_[0])
            out.append(q)
            if z is HUESO and not g_ and min(s) >= .7:  # más redondo
                e_ = int(np.argmax(s)); q2 = json.loads(json.dumps(q)); f_ = [1 if i == e_ else .84 for i in range(3)]
                q2["origin"] = r3([o[i] + s[i] * (1 - f_[i]) / 2 for i in range(3)]); q2["size"] = r3([s[i] * f_[i] for i in range(3)])
                q2["pivot"] = r3([o[i] + s[i] / 2 for i in range(3)]); q2["rotation"] = [45 if i == e_ else 0 for i in range(3)]; out.append(q2)
        return out
    def corte_en(x, d):
        """Corte irregular en el extremo x de una parte acostada; d es hacia dónde apunta (1 o -1)."""
        l = [([x - .25, .15, -1.85], [.5, 3.7, 3.7], FIBRA)]
        for k in range(12):  # orilla de piel y grasa, rota a distintas alturas
            q = 2 * np.pi * k / 12; y, z = 2 + 1.85 * np.clip(1.35 * np.sin(q), -1, 1), 1.85 * np.clip(1.35 * np.cos(q), -1, 1); n = rng.uniform(.3, 1.2)
            l.append(([x - .2 if d > 0 else x - n + .2, y - .3, z - .45], [n, .6, .9], GRASA, [rng.uniform(-12, 12), rng.uniform(-14, 14), 0]))
        for _ in range(11):  # salpicaduras y escurrimientos sobre la superficie
            n, w, lado, r_ = rng.uniform(.8, 4.2), rng.uniform(.35, 1), rng.integers(0, 4), rng.uniform(-1.9, 1)
            c = [([4.12, r_], [.12, w]), ([-.12, r_], [.12, w]), ([r_ + 2, 2.12], [w, .12]), ([r_ + 2, -2.24], [w, .12])][lado]
            l.append(([x - n if d > 0 else x, *c[0]], [n, *c[1]], OSCURO if rng.random() < .5 else FIBRA))
        for _ in range(3):  # venas
            l.append(([x if d > 0 else x - 1.5, rng.uniform(.6, 3), rng.uniform(-1.5, 1.2)], [1.5, .4, .4], TRIPA, [0, rng.uniform(-25, 25), rng.uniform(-20, 20)]))
        for _ in range(20):  # músculo desgarrado, cada tira de distinto largo
            y, z, w, n = rng.uniform(.1, 3.2), rng.uniform(-1.9, 1.2), rng.uniform(.5, .95), rng.uniform(.4, 1.9)
            l.append(([x if d > 0 else x - n, y, z], [n, w, w], FIBRA if rng.random() < .6 else OSCURO, [0, rng.uniform(-16, 16), rng.uniform(-20, 14)]))
        for _ in range(7):  # tendones que cuelgan
            y, z, n = rng.uniform(.5, 3), rng.uniform(-1.6, 1.3), rng.uniform(1.8, 3.2)
            l.append(([x if d > 0 else x - n, y, z], [n, .28, .28], TENDON, [0, rng.uniform(-22, 22), rng.uniform(-30, 5) * d], [x, y, z]))
        for k, (n, w) in enumerate(((2.6, 1.3), (3.3, .8), (2.9, .5))):  # hueso astillado
            l.append(([x if d > 0 else x - n, 1.4 + k * .35, -.65 + k * .3], [n, w, w], HUESO, [0, 0, (k - 1) * 7 * d], [x, 2, 0]))
        l.append(([x + 2.5 if d > 0 else x - 2.9, 1.75, -.3], [.4, .6, .6], OSCURO))  # médula
        return l
    def geo(n, piel=(), tinte=(), fijo=(), steve=None, acostar=0):
        huesos = [{"name": "raiz", "pivot": [0, 2, 0]}, {"name": "parte", "parent": "raiz", "pivot": [0, 2, 0]}]
        huesos += [{"name": h, "parent": "parte", "pivot": [0, 2, 0], "rotation": [acostar, 0, 0], "cubes": cubos(l)} for h, l in (("piel", piel), ("tinte", tinte), ("fijo", [q for q in fijo if q[2] is not OJO and not (q[2] is ZAPATO)]), ("rasgos", [q for q in fijo if q[2] is OJO or q[2] is ZAPATO])) if l]
        if steve:  # distribución estándar de skins, en unidades de 32 para una textura de 64
            cajas, giro = steve; cs = []
            for o, s, (u, v) in (cajas if isinstance(cajas, list) else [cajas]):
                w, h, d = s
                caras = {"east": (u, v + d, d, h), "north": (u + d, v + d, w, h), "west": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h), "up": (u + d, v, w, d), "down": (u + d + w, v, w, d)}
                cs.append({"origin": o, "size": s, "uv": {k: {"uv": [q[0] / 2, q[1] / 2], "uv_size": [q[2] / 2, q[3] / 2]} for k, q in caras.items()}})
            huesos.append({"name": "steve", "parent": "parte", "pivot": [0, 2, 0], "rotation": [acostar, 0, giro], "cubes": cs})
        return {"description": {"identifier": f"geometry.regeneracion.{n}", "texture_width": 32, "texture_height": 32, "visible_bounds_width": 2, "visible_bounds_height": 2, "visible_bounds_offset": [0, 0.5, 0]}, "bones": huesos}
    def pedazo():
        l = []
        for _ in range(16):
            s = rng.uniform(.6, 2.4, 3); l.append((rng.uniform(-2, .6, 3) * [1, .5, 1] + [0, .9, 0], s, (FIBRA, FIBRA, FIBRA, OSCURO, OSCURO, GRASA)[rng.integers(6)], rng.uniform(-30, 30, 3)))
        return l + [([-2.6, 1.1, -.4], [4.8, .8, .8], HUESO, [0, 20, 12])]
    cuello = [([-3.4, -.35, -3.4], [6.8, .5, 6.8], FIBRA)] + [([x, -n, z], [w, n, w], FIBRA if rng.random() < .6 else OSCURO, [rng.uniform(-14, 14), 0, rng.uniform(-14, 14)])
        for x, z, w, n in zip(rng.uniform(-3, 2, 18), rng.uniform(-3, 2, 18), rng.uniform(.6, 1.2, 18), rng.uniform(.5, 2.2, 18))] + [([-.7, -1.4 - 1.3 * k, -.7], [1.4, 1, 1.4], HUESO, [0, 25 * k, 5]) for k in range(3)]
    def cintura(y, d):
        """Corte de lado a lado del torso: d = 1 mira hacia arriba (piernas), -1 hacia abajo (mitad que cae)."""
        hacia = lambda n: y if d > 0 else y - n
        l = [([-3.9, y - .25, -1.9], [7.8, .5, 3.8], FIBRA)]
        for k in range(20):
            q = 2 * np.pi * k / 20; n = rng.uniform(.4, 1.3); x, z = 3.85 * np.clip(1.3 * np.cos(q), -1, 1), 1.85 * np.clip(1.3 * np.sin(q), -1, 1)
            l.append(([x - .5, hacia(n), z - .3], [1, n, .6], GRASA, [rng.uniform(-14, 14), 0, rng.uniform(-14, 14)]))
        for _ in range(34):
            n, w = rng.uniform(.4, 2), rng.uniform(.5, 1.1)
            l.append(([rng.uniform(-3.7, 2.7), hacia(n), rng.uniform(-1.8, .8)], [w, n, w], FIBRA if rng.random() < .6 else OSCURO, [rng.uniform(-16, 16), 0, rng.uniform(-16, 16)]))
        for k in range(3): l.append(([-.8, y + d * (.9 + k * 1.15) - .5, .3], [1.6, .95, 1.5], HUESO, [0, 14 * k, 4 * k]))  # columna rota
        x, z, yy_ = -2.6, -.9, y + d * .7
        for k in range(17):  # intestinos: un tubo que serpentea y se derrama por delante
            l.append(([x - .55, yy_ - .5, z - .5], [1.35, 1, 1], TRIPA, [rng.uniform(-20, 20), rng.uniform(-45, 45), rng.uniform(-25, 25)]))
            x += .95 * (1 if (k // 6) % 2 == 0 else -1); z -= .13; yy_ -= .16 if d > 0 else -.05
        return l
    salpicado = [([rng.uniform(-3.8, 2.6), -8, -2.14 if k % 2 else 2.02], [rng.uniform(.4, 1.2), rng.uniform(1, 5), .12], OSCURO if k % 3 else FIBRA) for k in range(14)]
    MITAD = geo("mitad", [([-4, 4, -4], [8, 8, 8], LISO), ([-8, -8, -2], [4, 8, 4], LISO), ([4, -8, -2], [4, 8, 4], LISO)],
        [([-4, -8, -2], [8, 12, 4], LISO), ([-8.15, 0, -2.15], [4.15, 4.15, 4.3], LISO), ([4, 0, -2.15], [4.15, 4.15, 4.3], LISO)],
        cintura(-8, -1) + salpicado + [([-4.2, 10.6, -4.2], [8.4, 1.8, 8.4], ZAPATO), ([-2.6, 6.6, -4.1], [1, 1.6, .2], OJO), ([1.6, 6.6, -4.1], [1, 1.6, .2], OJO)],
        ([([-4, -8, -2], [8, 12, 4], (16, 16)), ([-4, 4, -4], [8, 8, 8], (0, 0)), ([-8, -8, -2], [4, 12, 4], (40, 16)), ([4, -8, -2], [4, 12, 4], (32, 48))], 0), acostar=-90)
    MITAD["description"].update(visible_bounds_width=4, visible_bounds_height=3)
    esc(RP / "models/entity/regeneracion.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [
        geo("brazo", [([-6, 0, -2], [8, 4, 4], LISO)], [([1.9, -.15, -2.15], [4, 4.3, 4.3], LISO)], corte_en(6, 1), (([-2, -4, -2], [4, 12, 4], (40, 16)), 90)),
        geo("pierna", (), [([-6, 0, -2], [9, 4, 4], LISO)], [([3, -.15, -2.15], [3, 4.3, 4.3], ZAPATO)] + corte_en(-6, -1), (([-2, -4, -2], [4, 12, 4], (0, 16)), -90)),
        geo("cabeza", [([-4, 0, -4], [8, 8, 8], LISO)], [([-4.2, 6.6, -4.2], [8.4, 1.8, 8.4], LISO), ([-4.2, 3.4, 2], [8.4, 3.3, 2.3], LISO)],
            [([-2.6, 2.6, -4.1], [1, 1.6, .2], OJO), ([1.6, 2.6, -4.1], [1, 1.6, .2], OJO)] + cuello + [([1, 2.9, -4.15], [2, 1.2, .25], OSCURO), ([1.8, 1.3, -4.35], [.3, 1.9, .3], TENDON, [0, 0, 8]), ([1.4, .3, -5], [1.1, 1.1, 1.1], HUESO), ([1.65, .55, -5.1], [.6, .6, .2], OSCURO)], (([-4, 0, -4], [8, 8, 8], (0, 0)), 0)),
        geo("trozo", (), (), pedazo()), MITAD]})  # vertical y diagonal se agregan abajo

    # Heridas sobre el cuerpo, en las coordenadas del modelo del jugador. "hueso" y "musculo" crecen desde el corte.
    def herida(n, x, y, largo, d, ancho=4):
        """d = -1 crece hacia abajo (brazos y piernas); 1 hacia arriba (cabeza)."""
        m = ancho / 2; hacia = lambda n_: y if d > 0 else y - n_
        mu = [([x - m + .15, y - .25, -1.85], [ancho - .3, .5, 3.7], FIBRA)]
        for _ in range(24):
            w, n_ = rng.uniform(.5, 1), rng.uniform(.4, 1.8)
            mu.append(([x + rng.uniform(-m + .1, m - 1.1), hacia(n_), rng.uniform(-1.9, .9)], [w, n_, w], FIBRA if rng.random() < .6 else OSCURO, [rng.uniform(-14, 14), 0, rng.uniform(-14, 14)]))
        mu += [([x + (m - .1) * np.cos(q) - .45, hacia(.8), (m - .15) * np.sin(q) - .3], [.9, rng.uniform(.5, 1.1), .6], GRASA, [rng.uniform(-14, 14), 0, rng.uniform(-14, 14)]) for q in np.linspace(0, 5.7, 11)]
        mu += [([x + rng.uniform(-1.4, 1), hacia(3), rng.uniform(-1.4, 1)], [.28, 3, .28], TENDON, [rng.uniform(-16, 16), 0, rng.uniform(-16, 16)]) for _ in range(3)]
        mu.append(([x - .6, hacia(2.4), -.6], [1.2, 2.4, 1.2], HUESO, [0, 0, 5]))
        gr = [1.5, largo * .46, 1.5]; hu = [([x - .75, hacia(gr[1]), -.75], gr, HUESO), ([x - 1.05, y + d * largo * .5 - .7, -1.05], [2.1, 1.4, 2.1], HUESO)]
        if n == "cabeza": hu.append(([x - 3, y + 2, -3], [6, 5.4, 6], HUESO))
        else: hu += [([x + q, y + d * largo * .97 if d < 0 else y + largo * .5, -.45], [.8, largo * .46, .9], HUESO) for q in (-.95, .2)]
        lm = lambda e_: largo * e_
        car = [([x + m * .58 * np.cos(q) - .75, hacia(lm(.98)), m * .58 * np.sin(q) - .75], [1.5, lm(.98), 1.5], FIBRA if k % 2 else OSCURO, [3 * np.sin(q), 0, -3 * np.cos(q)]) for k, q in enumerate(np.linspace(0, 2 * np.pi, 8, endpoint=False))]
        piv = [x, y, 0]
        return {"description": {"identifier": f"geometry.regeneracion.herida_{n}", "texture_width": 32, "texture_height": 32, "visible_bounds_width": 3, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1, 0]},
                "bones": [{"name": "munon", "pivot": piv, "cubes": cubos(mu)}, {"name": "hueso", "pivot": piv, "cubes": cubos(hu)}, {"name": "musculo", "pivot": piv, "cubes": cubos(car)}]}
    CEREBRO, PULMON, HIGADO = [8, 16, 8, 8], [0, 24, 8, 8], [8, 24, 8, 8]
    # ---------- Cuerpo cortado ----------
    # Cajas del jugador en coordenadas de su modelo: origen, tamaño y lugar en la skin
    CAJA = {"cabeza": ([-4, 24, -4], [8, 8, 8], (0, 0)), "torso": ([-4, 12, -2], [8, 12, 4], (16, 16)), "brazo_d": ([-8, 12, -2], [4, 12, 4], (40, 16)),
            "brazo_i": ([4, 12, -2], [4, 12, 4], (32, 48)), "pierna_d": ([-4, 0, -2], [4, 12, 4], (0, 16)), "pierna_i": ([0, 0, -2], [4, 12, 4], (16, 48))}
    def recorte(caja, lo=None, hi=None, mover=(0, 0, 0)):
        """Pedazo de una caja del jugador que conserva su lugar en la skin."""
        o, s, (u, v) = CAJA[caja]; lo, hi = lo or o, hi or [o[i] + s[i] for i in range(3)]; w, h, d = s
        X0, X1, Z0, Z1 = lo[0] - o[0], hi[0] - o[0], lo[2] - o[2], hi[2] - o[2]; vt, dx, dy, dz = o[1] + h - hi[1], hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2]
        q = {"north": (u + d + X0, v + d + vt, dx, dy), "south": (u + 2 * d + 2 * w - X1, v + d + vt, dx, dy), "east": (u + d - Z1, v + d + vt, dz, dy), "west": (u + d + w + Z0, v + d + vt, dz, dy),
             "up": (u + d + X0, v + d - Z1, dx, dz), "down": (u + d + w + X0, v + Z0, dx, dz)}
        return {"origin": r3([lo[i] + mover[i] for i in range(3)]), "size": r3([dx, dy, dz]), "uv": {k: {"uv": r3([c[0] / 2, c[1] / 2]), "uv_size": r3([c[2] / 2, c[3] / 2])} for k, c in q.items()}}
    def capas(trozos):
        """Los mismos pedazos en versión Steve y en versión de colores lisos."""
        r_ = {"steve": [], "piel": [], "tinte": [], "tinte2": []}
        for t_ in trozos:
            c = recorte(*t_); r_["steve"].append(c); liso_ = {**c, "uv": {k: {"uv": [0, 0], "uv_size": [32, 32]} for k in CARAS}}
            r_[{"cabeza": "piel", "torso": "tinte", "brazo_d": "piel", "brazo_i": "piel"}.get(t_[0], "tinte2")].append(liso_)
        return {k: l for k, l in r_.items() if l}
    def armar(nombre, huesos, piv=(0, 12, 0), giro=None, alza=0, caja=(4, 4)):
        base = [{"name": "raiz", "pivot": list(piv)}, {"name": "parte", "parent": "raiz", "pivot": list(piv), "rotation": giro}] if giro else []
        def sube(l): return [{**c, "origin": [c["origin"][0], round(c["origin"][1] + alza, 3), c["origin"][2]], **({"pivot": [c["pivot"][0], round(c["pivot"][1] + alza, 3), c["pivot"][2]]} if "pivot" in c else {})} for c in l]
        return {"description": {"identifier": f"geometry.regeneracion.{nombre}", "texture_width": 32, "texture_height": 32, "visible_bounds_width": caja[0], "visible_bounds_height": caja[1], "visible_bounds_offset": [0, 1, 0]},
                "bones": base + [{"name": k, "pivot": list(piv), **({"parent": "parte"} if giro else {}), "cubes": sube(l)} for k, l in huesos.items()]}
    def interior(d):
        """Corte de la cabeza a la entrepierna, en el plano x = 0. d es hacia dónde mira la cara cortada."""
        l = []
        def pon(y, z, h, dz, grueso, tex, giro=None):  # placa o bulto sobre el plano
            l.append(([0 if d > 0 else -grueso, y, z], [grueso, h, dz], tex, *([giro] if giro else [])))
        for y, z, h, dz in ((24, -4, 8, 8), (12, -2, 12, 4)): pon(y + .1, z + .1, h - .2, dz - .2, .12, OSCURO)
        def orilla(y, z, h, dz):  # piel y grasa alrededor
            for k in range(int(h / .8)):
                for z_ in (z, z + dz - .5): pon(y + k * .8, z_, .75, .5, rng.uniform(.2, .6), GRASA, [0, rng.uniform(-10, 10), 0])
            for k in range(int(dz / .8)):
                for y_ in (y, y + h - .45): pon(y_, z + k * .8, .45, .75, rng.uniform(.2, .5), GRASA)
        orilla(24, -4, 8, 8); orilla(12, -2, 12, 4)
        # Cabeza: cráneo, cerebro con pliegues, cavidad de la nariz, dientes y lengua
        for y, z, h, dz in ((31, -3.4, .5, 6.8), (27, 2.9, 4.2, .5), (27.6, -3.4, 3.6, .5), (27.1, -3, .4, 5.8)): pon(y, z, h, dz, .5, HUESO)
        for k in range(16): pon(27.6 + (k // 4) * .8, -2.8 + (k % 4) * 1.4, .95, 1.5, rng.uniform(.5, 1), CEREBRO, [rng.uniform(-25, 25), 0, 0])
        pon(26.1, -3, .8, 2.2, .2, OSCURO); pon(25, -2.9, .7, 2.6, .55, TRIPA)
        for k in range(3): pon(25.7, -3.4 + k * .75, .45, .5, .5, HUESO); pon(24.65, -3.4 + k * .75, .4, .5, .5, HUESO)
        # Columna de arriba abajo, con la médula
        for k in range(12): pon(12.3 + k * 1.15, .55, .9, 1.05, .6, HUESO, [0, rng.uniform(-6, 6), 0]); pon(12.4 + k * 1.15, .95, .6, .3, .7, OSCURO)
        # Pecho y vientre
        for k in range(6): pon(17.4 + k * .98, -1.75, .5, .6, .7, HUESO)
        for k in range(8): pon(18.4 + (k // 2) * 1.15, -1 + (k % 2) * .75, 1.25, .85, rng.uniform(.4, .8), PULMON)
        pon(18.7, -1.25, 1.9, 1.5, 1.25, HIGADO, [18, 0, 0]); pon(20.3, -.8, 1.1, .5, 1, FIBRA)  # corazón y arteria
        pon(17.1, -1.5, .4, 2, .5, FIBRA); pon(15.9, -1.4, 1.2, 1.8, .8, HIGADO)
        for k in range(15): pon(12.4 + (k // 5) * 1.1, -1.75 + (k % 5) * .46, 1, .75, .7 + .5 * np.sin(k * 1.9) ** 2, TRIPA, [rng.uniform(-35, 35), rng.uniform(-15, 15), 0])
        for k in range(4): pon(14.5 - k * 1.3, -2.3 - k * .22, 1.5, .7, .9, TRIPA, [rng.uniform(-22, 22), 0, 0])  # se derraman
        for _ in range(26):  # fibras sueltas en las orillas
            pon(rng.uniform(12, 31), rng.choice([-1.9, 1.3]), rng.uniform(.4, 1.6), .5, rng.uniform(.4, 1.5), FIBRA if rng.random() < .6 else OSCURO, [rng.uniform(-20, 20), rng.uniform(-20, 20), 0])
        return cubos(l)
    ALTURA = [.7 + k * 1.45 for k in range(8)]  # lo que queda en pie de cada columna del torso en el corte diagonal
    def escalon(d):
        """Superficie del corte diagonal; d = 1 en lo que queda de pie, -1 en lo que cae."""
        l = []; hacia = lambda y, n: y if d > 0 else y - n
        for k, h in enumerate(ALTURA):
            x, y = -4 + k, 12 + h
            l.append(([x + .05, y - .1, -1.9], [.95, .2, 3.8], OSCURO))
            for z in (-2.1, 1.6): n = rng.uniform(.3, 1); l.append(([x, hacia(y, n), z], [1, n, .5], GRASA, [rng.uniform(-14, 14), 0, 0]))
            for _ in range(5): n, w = rng.uniform(.5, 1.9), rng.uniform(.4, .8); l.append(([x + rng.uniform(-.2, .4), hacia(y, n), rng.uniform(-1.7, 1)], [w, n, w], FIBRA if rng.random() < .6 else OSCURO, [rng.uniform(-18, 18), 0, rng.uniform(-28, 0)]))
            if k >= 3: l += [([x + .2, hacia(y, .9), z], [.6, .9, .55], HUESO, [0, 0, -20]) for z in (-1.6, 1.05)]  # costillas cortadas
            if k in (3, 4): l += [([x + .1, hacia(y, 1.3), .2], [1, 1.3, 1.3], HUESO, [0, 0, 8]), ([x + .3, hacia(y, 1.5), .6], [.5, 1.5, .5], OSCURO)]
            if k in (5, 6): l.append(([x - .1, hacia(y, 1.5), -.9], [1.2, 1.5, 1.7], PULMON))
            if k in (1, 2): l.append(([x - .1, hacia(y, 1.1), -.9], [1.2, 1.1, 1.8], HIGADO))
        for k in range(12): l.append(([-3.8 + (k % 5) * .85, 12.6 - k * .17 * (1 if d > 0 else -.6), -1.5 - k * .13], [1.25, .95, .95], TRIPA, [rng.uniform(-20, 20), rng.uniform(-45, 45), rng.uniform(-25, 25)]))
        l.append(([-.5, hacia(18.2, 1.8), -1.4], [1.5, 1.8, 1.4], HIGADO, [0, 0, 20]))  # corazón
        return cubos(l)
    # ---------- Órganos sueltos ----------
    giro = lambda q: rng.uniform(-q, q, 3)
    def organo(n, l): return armar(n, {"fijo": cubos(l)}, piv=(0, 2, 0), giro=[0, 0, 0], caja=(2, 2))
    def corazon():
        return [([-1.5, .3, -1.2], [3, 2.6, 2.5], HIGADO, [0, 0, 16]), ([-1, -.1, -.9], [2, 1.6, 1.9], HIGADO, [0, 0, 32]), ([.2, 1.6, -1.35], [1.6, 1.7, 1.5], HIGADO), ([-1.7, 1.8, -.6], [1.4, 1.4, 1.5], FIBRA),
                ([-.5, 2.8, -.5], [.9, 1.8, .9], FIBRA, [0, 0, -10]), ([-.4, 4.1, -.45], [1.9, .8, .8], FIBRA, [0, 0, -14]), ([.7, 2.9, 0], [.6, 1.5, .6], TRIPA, [10, 0, 14]), ([-1.5, 2.9, .1], [.5, 1.3, .5], TRIPA, [-12, 0, 12])]
    def cerebro():
        l = [([-1.9 if k_ else .1, .5, -2.5], [1.8, 2.7, 5], CEREBRO) for k_ in (0, 1)] + [([-.6, -.5, .9], [1.2, 1.4, 1.2], TENDON), ([-1.3, .1, 1.5], [2.6, 1.2, 1.3], FIBRA)]
        return l + [([sx * 1.05 - .75 + rng.uniform(-.2, .2), y, z], [1.5, .8, 1.45], CEREBRO, giro(16)) for sx in (-1, 1) for y, z in ((2.7, -2.3), (2.9, -.9), (2.7, .6), (1.6, -2.8), (1.4, 1.5))]
    def pulmon():
        return [([-1.4, .2, -1.4], [2.8, 2.6, 2.6], PULMON), ([-1.1, 2.4, -1.1], [2.2, 1.8, 2.1], PULMON, [0, 0, 7]), ([-.7, 3.8, -.8], [1.5, 1, 1.4], PULMON, [0, 0, 12]), ([-1.7, -.1, -1], [1.6, 1.8, 2.2], PULMON, [0, 0, -10]),
                ([1.2, 2.2, -.3], [2, .7, .7], TENDON, [0, 0, 24]), ([2.6, 2.8, -.35], [.8, 1.7, .8], TENDON, [0, 0, 8]), ([1.1, 1.3, -.2], [1.2, .5, .5], FIBRA, [0, 0, -18])]
    def higado():
        return [([-2.4, .3, -1.4], [3, 2.1, 2.9], HIGADO, [0, 0, 6]), ([.2, .3, -1.2], [2.3, 1.5, 2.4], HIGADO, [0, 0, -8]), ([-2, 1.9, -1], [2.4, .8, 2.1], HIGADO, [0, 0, 10]), ([-.6, -.2, -1.7], [.9, 1, 1.1], ([12, 24, 4, 4])), ([-.2, 1.8, .4], [.5, 1.3, .5], FIBRA, [20, 0, 0])]
    def intestino():
        l = []
        for k in range(30):  # montón enrollado con una punta suelta
            q, r_ = k * .62, 2.3 - (k % 10) * .13
            l.append(([r_ * np.cos(q) - .6, .15 + (k // 10) * .8, r_ * .85 * np.sin(q) - .5], [1.4, .95, 1], TRIPA, [0, -np.degrees(q) + 90, rng.uniform(-10, 10)]))
        return l + [([2 + k * .95, .1, 1 + .8 * np.sin(k)], [1.2, .85, .85], TRIPA, [0, 30 * np.cos(k), 0]) for k in range(5)] + [([6.6, .2, .4], [.5, .7, .7], OSCURO)]
    # ---------- Lo que cuelga ----------
    def cadena(c, x, y, z, eslabones):
        """Cadena de huesos que se balancea. Cada eslabón: (largo, [(dx, dy, dz, ancho, alto, fondo, textura)])."""
        out, alto = [], y
        for k, (largo_, piezas) in enumerate(eslabones):
            out.append({"name": f"cuelga{c}_{k}", "pivot": r3([x, alto, z]), **({"parent": f"cuelga{c}_{k-1}"} if k else {}),
                        "cubes": cubos([([x + dx - w / 2, alto - dy - h, z + dz - f_ / 2], [w, h, f_], tx, [0, rng.uniform(-14, 14), rng.uniform(-7, 7)]) for dx, dy, dz, w, h, f_, tx in piezas])})
            alto -= largo_
        return out
    tubo = lambda n, x_=0: (n, [(x_ + .35 * np.sin(q * 1.7), q * .8, 0, 1, 1, 1, TRIPA) for q in range(max(1, round(n / .8)))])
    lazo = (2.4, [(-.55, 0, 0, .95, 2.2, .95, TRIPA), (.55, 0, 0, .95, 2.2, .95, TRIPA), (0, 1.9, 0, 1.9, .95, .95, TRIPA)])
    tendon = lambda n: (n, [(0, 0, 0, .3, n + .1, .3, TENDON)])
    peso = lambda tx, w=1.9, h=1.7: (h, [(0, -.1, 0, w, h, w * .85, tx), (.3, h * .5, .1, w * .7, h * .6, w * .8, tx)])
    COLGANTES = {
        "brazo_d": [cadena(0, -6.6, 22.4, -.6, [tendon(1.5), tendon(1.4), peso(FIBRA, 1, 1)]), cadena(1, -5.2, 22.4, .7, [tendon(1.2), tendon(1.1)])],
        "pierna_d": [cadena(0, -2.6, 11.4, -.8, [tendon(1.6), tendon(1.5), peso(OSCURO, 1.1, 1.1)]), cadena(1, -1.3, 11.4, .6, [tendon(1.4), tendon(1)])],
        "torso": [cadena(0, -2, 12, -2.6, [tubo(2.4), tubo(2.4), lazo]), cadena(1, .6, 12, -2.7, [tubo(1.6), lazo]), cadena(2, 2.8, 12, -2.6, [tendon(1.7), tendon(1.3), peso(HIGADO)]), cadena(3, 1, 12, 2.5, [tendon(1.8), tendon(1.4), peso(FIBRA, 1.2, 1.3)])],
        "vertical": [cadena(0, -.9, 14.5, -1.2, [tubo(2.4), tubo(2.4), tubo(1.6), lazo]), cadena(1, -1, 19.3, -.4, [tendon(1.7), tendon(1.2), peso(HIGADO, 1.8, 1.8)]), cadena(2, -.9, 27.8, -1.4, [tendon(1.4), peso(CEREBRO, 1.7, 1.4)]), cadena(3, -.8, 13, .9, [tubo(1.6), tubo(1.6)])],
        "diagonal": [cadena(0, -2.8, 12.8, -2.6, [tubo(2.4), tubo(2.4), lazo]), cadena(1, -.9, 15.2, -2.6, [tendon(1.6), tendon(1.2), peso(HIGADO)]), cadena(2, 1.6, 19.2, -2.6, [tendon(1.5), peso(PULMON, 2.1, 2.1)])],
        "vientre": [cadena(0, -1.4, 14.4, -2.7, [tubo(2.4), tubo(2.4), lazo]), cadena(1, .5, 14.2, -2.8, [tubo(1.6), lazo]), cadena(2, 1.9, 15, -2.7, [tendon(1.5), tendon(1), peso(HIGADO, 1.7, 1.5)])]}
    for n, de in (("brazo_i", "brazo_d"), ("pierna_i", "pierna_d")):  # reflejo para el otro lado
        COLGANTES[n] = json.loads(json.dumps(COLGANTES[de]))
        for q in (b_ for c_ in COLGANTES[n] for b_ in c_):
            q["pivot"][0] *= -1
            for c in q["cubes"]: c["origin"][0] = round(-c["origin"][0] - c["size"][0], 3); c["pivot"][0] *= -1; c["rotation"][1] *= -1; c["rotation"][2] *= -1
    def herida_vientre():
        """Vientre abierto: una rajada al frente del torso; no oculta nada del jugador."""
        l = [([-2.7, 13.4, -2.12], [5.4, 3.6, .2], OSCURO), ([-3.3, 14.2, -2.1], [6.6, 1.9, .15], OSCURO)]
        for k in range(18):
            q = 2 * np.pi * k / 18; l.append(([3 * np.cos(q) - .5, 15.2 + 1.95 * np.sin(q) - .35, -2.55], [1, .7, .6], GRASA if k % 3 else FIBRA, [0, 0, np.degrees(q) + 90 + rng.uniform(-18, 18)]))
        for k in range(14): l.append(([-2.3 + (k % 5) * .95, 13.7 + (k // 5) * .95, -2.75], [1.2, .95, .95], TRIPA, giro(24)))
        for k in range(12): l.append(([rng.uniform(-3.6, 3), rng.uniform(9, 13.2), -2.16], [rng.uniform(.3, .8), rng.uniform(.8, 3), .12], OSCURO if k % 2 else FIBRA))
        return armar("herida_vientre", {"munon": cubos(l)}, piv=(0, 15.2, -2), caja=(3, 4))
    # ---------- Cabeza con columna, mano, pie y costillar ----------
    def columna(y0, n=15):
        """Columna que sale del cuello: vértebras con sus alas, discos, médula, nervios y restos de costilla."""
        l, y, z = [([-2.6, y0 - .5, -2.4], [5.2, .7, 4.8], FIBRA)], y0, .4
        for k in range(n):
            e_ = .82 + k * .022; z = .4 + .9 * np.sin(k * .42); g_ = [8 * np.cos(k * .42), 0, 3 * np.sin(k)]; y -= 1.12 * e_
            l += [([-.85 * e_, y, z - .7 * e_], [1.7 * e_, .82 * e_, 1.5 * e_], HUESO, g_), ([-.6 * e_, y - .28, z - .5 * e_], [1.2 * e_, .3, 1.1 * e_], TENDON if k % 3 else FIBRA, g_),
                  ([-1.75 * e_, y + .2, z + .1], [3.5 * e_, .38, .55], HUESO, g_), ([-.25, y - .1, z + .7 * e_], [.5, .5, 1.25 * e_], HUESO, [g_[0] + 28, 0, 0])]
            if k < 9:
                for sx in (-1, 1): h_ = rng.uniform(.8, 2.3); l.append(([sx * 1.3 * e_ - .14, y - h_ + .2, z + rng.uniform(-.3, .4)], [.28, h_, .28], TENDON if k % 2 else FIBRA, [rng.uniform(-22, 22), 0, sx * rng.uniform(12, 42)]))
            if 3 <= k <= 7:
                for sx in (-1, 1): h_ = rng.uniform(1, 2.4); l.append(([sx * 1.6 if sx > 0 else -1.6 - h_, y + .15, z], [h_, .45, .5], HUESO, [0, sx * 22, -sx * 14]))
            if k % 2 == 0: l.append(([rng.uniform(-1, .3), y - .2, z - .95 * e_], [rng.uniform(.5, .9), 1.1, .35], FIBRA if k % 4 else OSCURO, giro(12)))
        l.append(([-.18, y - 2.6, z - .1], [.36, 2.8, .36], TENDON, [12, 0, 8])); l.append(([-.6, y0 - 3.4, -1.9], [1.2, 3.4, 1.1], TENDON, [6, 0, 5])); l.append(([-.75, y0 - 3.9, -2], [1.5, .8, 1.3], FIBRA, [6, 0, 5]))  # tráquea
        for _ in range(16): h_ = rng.uniform(.6, 2.6); l.append(([rng.uniform(-2.7, 2), y0 - h_, rng.uniform(-2.6, 1.9)], [rng.uniform(.4, .9), h_, rng.uniform(.4, .8)], FIBRA if rng.random() < .6 else OSCURO, giro(16)))
        return l
    ROSTRO = [([-3, 27.2, -4.12], [2, 1.5, .2], OJO), ([1, 27.2, -4.12], [2, 1.5, .2], OJO), ([-2, 24.8, -4.12], [4, .9, .2], OJO)]
    def cabeza_columna(n, rot, piv, alza):
        q = armar(n, {**capas([("cabeza",)]), "fijo": cubos(columna(24) + [([-4.05 + rng.uniform(0, 7), 24, -4.1 if k % 2 else 4], [rng.uniform(.4, 1), rng.uniform(.6, 2.6), .1], OSCURO) for k in range(12)]), "rasgos": cubos(ROSTRO)}, piv=piv, giro=rot, alza=alza, caja=(4, 5))
        return q
    def corto(n, caja_, lo, hi, mover, rot, x, d, suela=None):
        q = geo(n, (), (), corte_en(x, d)); s_ = capas([(caja_, lo, hi, mover)])
        q["bones"] += [{"name": k, "parent": "parte", "pivot": [0, 2, 0], "rotation": [0, 0, rot], "cubes": l} for k, l in s_.items()]; return q
    def costillar():
        l = [([-.6, .2, -2.6], [1.2, .7, 5.4], HUESO)]
        for k in range(5):
            z = -2.4 + k * 1.15
            for sx in (-1, 1): l += [([.5 if sx > 0 else -3, .5, z], [2.5, .5, .55], HUESO, [0, 0, sx * 16]), ([2.7 if sx > 0 else -3.2, .9, z], [.5, 1.9, .55], HUESO, [0, 0, -sx * 8])]
        return l + [([rng.uniform(-2.8, 1.6), rng.uniform(.1, 1), rng.uniform(-2.6, 2)], rng.uniform(.6, 1.7, 3), (FIBRA, OSCURO, GRASA)[k % 3], giro(28)) for k in range(16)]
    # ---------- Más heridas ----------
    def herida_pecho():
        l = [([-3, 17, -2.12], [6, 6.2, .2], OSCURO), ([-1.4, 18.6, -2.75], [2.6, 2.4, 1.3], HIGADO, [0, 0, 16]), ([-.6, 20.6, -2.6], [.8, 1.9, .8], FIBRA, [0, 0, -10])]
        for k in range(5):
            for sx in (-1, 1): l.append(([1.2 if sx > 0 else -4, 17.6 + k * 1.05, -2.7], [2.8, .5, .55], HUESO, [0, sx * (30 + k * 4), sx * 6]))  # costillas abiertas hacia afuera
        l += [([-2.7 if sx < 0 else 1.2, 18, -2.35], [1.5, 3.6, .5], PULMON) for sx in (-1, 1)]
        for k in range(24): q = 2 * np.pi * k / 24; l.append(([3.3 * np.cos(q) - .5, 20.1 + 3.2 * np.sin(q) - .35, -2.5], [1, .7, .5], GRASA if k % 3 else FIBRA, [0, 0, np.degrees(q) + 90 + rng.uniform(-18, 18)]))
        for k in range(12): l.append(([rng.uniform(-3.6, 3), rng.uniform(12.2, 16), -2.14], [rng.uniform(.3, .8), rng.uniform(1, 4), .1], OSCURO if k % 2 else FIBRA))
        return armar("herida_pecho", {"munon": cubos(l)}, piv=(0, 20, -2), caja=(3, 4))
    def herida_espalda():
        l = [([-2.4, 13.4, 1.95], [4.8, 10, .2], OSCURO)] + [([-.8, 13.7 + k * 1.05, 2], [1.6, .78, .9], HUESO) for k in range(9)] + [([-1.6, 13.95 + k * 1.05, 2.1], [3.2, .35, .5], HUESO) for k in range(9)]
        l += [([rng.uniform(-2.5, 1.6), rng.uniform(13.4, 22), 2.05], [rng.uniform(.5, .9), rng.uniform(1, 3), rng.uniform(.3, .8)], FIBRA if k % 3 else OSCURO, giro(10)) for k in range(26)]
        for k in range(30): q = 2 * np.pi * k / 30; l.append(([2.6 * np.cos(q) - .45, 18.4 + 5.1 * np.sin(q) - .35, 2], [.9, .7, .55], GRASA, [0, 0, np.degrees(q) + 90 + rng.uniform(-18, 18)]))
        return armar("herida_espalda", {"munon": cubos(l)}, piv=(0, 18.4, 2), caja=(3, 4))
    def piernas():
        hu = [p_ for q in (-2, 2) for p_ in (([q - .65, 5.8, -.65], [1.3, 6.2, 1.3], HUESO), ([q - 1, 5.2, -.9], [2, 1.3, 1.8], HUESO), ([q - .75, .4, -.45], [.7, 5.2, .9], HUESO), ([q + .15, .4, -.4], [.5, 5.2, .7], HUESO), ([q - .9, 0, -1.8], [1.8, .8, 3], HUESO))]
        mu = [([q + 1.05 * np.cos(r_) - .7, .3, 1.05 * np.sin(r_) - .7], [1.4, 11.6, 1.4], FIBRA if k % 2 else OSCURO) for q in (-2, 2) for k, r_ in enumerate(np.linspace(0, 5.2, 6))]
        return hu, mu
    def monton(r_, n, alto):
        return [([q[0] - q[2] / 2, max(0, alto * (1 - np.hypot(q[0], q[1]) / r_) * rng.uniform(.3, 1)), q[1] - q[2] / 2], [q[2], rng.uniform(.4, 1.5), q[2]], (FIBRA, OSCURO, FIBRA, GRASA, TRIPA, HUESO)[k % 6], giro(26))
                for k in range(n) for q in [(*(r_ * np.sqrt(rng.random()) * f(2 * np.pi * rng.random()) for f in (np.cos, np.sin)), rng.uniform(.7, 1.9))]]
    def herida_todo(n, quemado=False):
        hu, mu = esqueleto(); h2, m2 = piernas(); hu, mu = h2 + hu, m2 + mu
        if quemado:  # cáscara de carbón alrededor del esqueleto
            mz = [([o[i] - .14 for i in range(3)], [s[i] + .28 for i in range(3)], ZAPATO if k % 7 else FIBRA, *r_) for k, (o, s, _t, *r_) in enumerate(hu)] + [([rng.uniform(-3.6, 2.6), rng.uniform(12, 22), rng.uniform(-1.8, .8)], rng.uniform(.6, 1.8, 3), ZAPATO, giro(30)) for _ in range(26)]
        else: mz = monton(6.5, 70, 4)
        return armar("herida_" + n, {"munon": cubos(mz), "hueso": cubos(hu), "musculo": cubos(mu)}, piv=(0, 0, 0), caja=(4, 4))
    def herida_aplastado():
        return armar("herida_aplastado", {"munon": cubos([(o, [s[0] * 1.3, min(s[1], .8), s[2] * 1.3], t, r_) for o, s, t, r_ in monton(11, 90, 1.6)])}, piv=(0, 0, 0), caja=(5, 3))
    ARM_F = (3.9, 0, -4.1)  # la mitad vertical cae con el brazo al frente
    CORTADAS = [
        armar("vertical", {**capas([("cabeza", None, [0, 32, 4]), ("torso", None, [0, 24, 2]), ("pierna_d",), ("brazo_d", None, None, ARM_F)]), "fijo": interior(1)}, piv=(0, 0, 0), giro=[0, 0, -90], alza=-16, caja=(4, 3)),
        armar("diagonal", {**capas([("cabeza",), ("brazo_d",)] + [("torso", [-4 + k, 12 + h, -2], [-3 + k, 24, 2]) for k, h in enumerate(ALTURA)]), "fijo": escalon(-1)}, piv=(0, 2, 0), giro=[-90, 0, 0], alza=-20, caja=(4, 3)),
        organo("corazon", corazon()), organo("cerebro", cerebro()), organo("pulmon", pulmon()), organo("higado", higado()), organo("intestino", intestino()),
        cabeza_columna("columna", [-90, 0, 0], (0, 2, 0), -24), cabeza_columna("columna_pie", [0, 0, 0], (0, 0, 0), -24),
        corto("mano", "brazo_d", [-8, 12, -2], [-4, 15.6, 2], (6, -16, 0), 90, -2.4, 1), corto("pie", "pierna_d", [-4, 0, -2], [0, 3.6, 2], (2, -4, 0), -90, 2.4, -1), organo("costillar", costillar())]
    CORTADAS[0]["bones"][1]["pivot"] = [0, 0, 0]
    def lado_derecho(l): return [q for q in l if q[0][0] + q[1][0] / 2 < 0]
    def herida_vertical():
        hu, mu = esqueleto(); an = lambda x0, l: [(o, s, *r_) for o, s, *r_ in l]
        pie = [([-2.6, 5.8, -.6], [1.3, 6, 1.3], HUESO), ([-2.9, .2, -.5], [.7, 5.6, .9], HUESO), ([-1.8, .2, -.5], [.7, 5.6, .9], HUESO), ([-2.9, 0, -1.8], [1.8, .8, 3], HUESO)]
        car = [([-2 + 1.05 * np.cos(r_) - .7, .3, 1.05 * np.sin(r_) - .7], [1.4, 11.6, 1.4], FIBRA if k % 2 else OSCURO) for k, r_ in enumerate(np.linspace(0, 5.2, 6))]
        return armar("herida_vertical", {"munon": interior(-1), "hueso": cubos(lado_derecho(hu) + pie), "musculo": cubos(lado_derecho(mu) + car)}, piv=(0, 16, 0), caja=(3, 4))
    def herida_diagonal():
        hu, mu = esqueleto()
        queda = [("torso", [-4 + k, 12, -2], [-3 + k, 12 + h, 2]) for k, h in enumerate(ALTURA)] + [("brazo_i",)]
        return armar("herida_diagonal", {**capas(queda), "munon": escalon(1), "hueso": cubos(hu), "musculo": cubos(mu)}, caja=(3, 4))
    def esqueleto():
        hu = [([-.8, 12 + k * 1.2, .2], [1.6, 1, 1.6], HUESO, [0, 9 * (k % 2), 0]) for k in range(11)]  # columna
        for k in range(6):  # costillas
            an = (3.1, 3.5, 3.7, 3.6, 3.3, 2.7)[k]; y = 16 + k * 1.3
            hu += [([-an, y, 1.1], [an * 2, .55, .5], HUESO), ([-an, y - .3, -1.7], [.5, .6, 3], HUESO, [8, 0, 0]), ([an - .5, y - .3, -1.7], [.5, .6, 3], HUESO, [8, 0, 0]),
                   ([-an, y - .5, -1.9], [an - .9, .5, .5], HUESO, [0, 0, -7]), ([.9, y - .5, -1.9], [an - .9, .5, .5], HUESO, [0, 0, 7])]
        hu += [([-.7, 16.5, -2], [1.4, 6.4, .5], HUESO), ([-5.5, 23, -.8], [11, .8, .9], HUESO), ([-3.4, 11.8, -1.2], [6.8, 1.6, 2.6], HUESO), ([-3, 25.6, -3], [6, 5.2, 6], HUESO), ([-2, 24.3, -2.7], [4, 1.5, 4], HUESO),
               ([-2.2, 27.4, -3.1], [1.5, 1.5, .3], OSCURO), ([.7, 27.4, -3.1], [1.5, 1.5, .3], OSCURO)]
        for q in (-6, 6): hu += [([q - .6, 18, -.6], [1.2, 5.4, 1.2], HUESO), ([q - .85, 12.6, -.4], [.6, 5.2, .8], HUESO), ([q + .25, 12.6, -.4], [.6, 5.2, .8], HUESO)]
        mu = [([-3.7 + k * .94, 12, -1.8 if j_ else 1.1], [.88, 11.7, .7], FIBRA if (k + j_) % 3 else OSCURO, [0, 0, (k - 3.5) * .5]) for k in range(8) for j_ in (0, 1)]
        mu += [([-3.7 if j_ else 3.1, 12, -1.3 + k * .95], [.6, 11.6, .85], FIBRA if k % 2 else OSCURO) for k in range(3) for j_ in (0, 1)]
        mu += [([q + 1.05 * np.cos(r_) - .7, 12.4, 1.05 * np.sin(r_) - .7], [1.4, 11.2, 1.4], FIBRA if k % 2 else OSCURO) for q in (-6, 6) for k, r_ in enumerate(np.linspace(0, 5.2, 6))]
        mu += [([-3.3 + k * 1.35, 24.6, -3.3], [1.25, 6.6, 6.6], FIBRA if k % 2 else OSCURO, [0, 0, (k - 2) * 2]) for k in range(5)]
        return hu, mu
    def herida_torso():
        hu, mu = esqueleto(); return armar("herida_torso", {"munon": cubos(cintura(11.8, 1)), "hueso": cubos(hu), "musculo": cubos(mu)}, caja=(3, 4))
    HER = ("brazo_d", "brazo_i", "pierna_d", "pierna_i", "cabeza", "torso", "vertical", "diagonal", "vientre", "mano_d", "mano_i", "pie_d", "pie_i", "pecho", "espalda", "reventar", "calcinado", "aplastado")
    esc(RP / "models/entity/regeneracion_heridas.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [
        herida("brazo_d", -6, 23, 10.6, -1), herida("brazo_i", 6, 23, 10.6, -1), herida("pierna_d", -1.95, 11.8, 11, -1), herida("pierna_i", 1.95, 11.8, 11, -1), herida("cabeza", 0, 24, 6.8, 1, 5), herida_torso(), herida_vertical(), herida_diagonal(), herida_vientre(),
        herida("mano_d", -6, 15.3, 3.3, -1), herida("mano_i", 6, 15.3, 3.3, -1), herida("pie_d", -1.95, 3.6, 3.3, -1), herida("pie_i", 1.95, 3.6, 3.3, -1), herida_pecho(), herida_espalda(), herida_todo("reventar"), herida_todo("calcinado", True), herida_aplastado()]})
    todo = json.loads((RP / "models/entity/regeneracion_heridas.geo.json").read_text())
    for q in todo["minecraft:geometry"]:
        for c_ in COLGANTES.get(q["description"]["identifier"].split("herida_")[1], []): q["bones"] += c_
    esc(RP / "models/entity/regeneracion_heridas.geo.json", todo)

    todo = json.loads((RP / "models/entity/regeneracion.geo.json").read_text()); todo["minecraft:geometry"] += CORTADAS; esc(RP / "models/entity/regeneracion.geo.json", todo)

    # Animaciones: cada parte del jugador se encoge a cero y luego rebrota
    anim = {}
    for parte, h in {"brazo_d": "rightArm", "brazo_i": "leftArm", "pierna_d": "rightLeg", "pierna_i": "leftLeg", "cabeza": "head"}.items():
        anim[f"animation.regeneracion.{parte}.falta"] = {"loop": True, "animation_length": 1.0, "bones": {h: {"scale": 0.0}}}
        # La piel cubre el músculo a partir de 0.6 s, estirándose desde el corte en tres tirones
        anim[f"animation.regeneracion.{parte}.crece"] = {"animation_length": 1.3, "bones": {h: {
            "scale": {"0.0": [0, 0, 0], "0.55": [0, 0, 0], "0.6": [.9, .15, .9], "0.7": [1.04, .42, 1.04], "0.76": [.98, .4, .98], "0.86": [1.05, .75, 1.05], "0.92": [1, .72, 1], "1.03": [1.12, 1.1, 1.12], "1.12": [.97, .97, .97], "1.3": [1, 1, 1]},
            "rotation": {"0.0": [0, 0, 0], "0.6": [0, 0, 0], "0.7": [-9, 0, 5], "0.86": [7, 0, -5], "1.03": [-12, 0, 0], "1.3": [0, 0, 0]}}}}
    ARR = ("body", "rightArm", "leftArm", "head")
    anim["animation.regeneracion.torso.falta"] = {"loop": True, "animation_length": 1.0, "bones": {h: {"scale": 0.0} for h in ARR}}
    def brota(t0, *ks): return {"scale": {"0.0": [0, 0, 0], f"{t0:.2f}": [0, 0, 0], **{f"{t0 + a_:.2f}": q for a_, q in ks}, "2.2": [1, 1, 1]}}
    lento = ((.06, [.95, .2, .95]), (.16, [1.04, .55, 1.04]), (.24, [1, .52, 1]), (.38, [1.06, 1.07, 1.06]), (.5, [1, 1, 1]))
    def cuerpo(t0):  # el torso crece desde la cintura: su pivote está en el cuello, así que se compensa con la posición
        b_ = brota(t0, *lento); b_["position"] = {k_: [0, round(-12 * (1 - q[1]), 3), 0] for k_, q in b_["scale"].items()}; return b_
    anim["animation.regeneracion.torso.crece"] = {"animation_length": 2.2, "bones": {"body": cuerpo(1.0), "rightArm": brota(1.4, *lento), "leftArm": brota(1.46, *lento), "head": brota(1.58, *lento)}}
    for c_ in ("falta", "crece"): anim[f"animation.regeneracion.diagonal.{c_}"] = anim[f"animation.regeneracion.torso.{c_}"]
    # Vertical: el cuerpo se angosta a la mitad izquierda (conserva tu skin) y el lado derecho desaparece
    ES, PO = [.5, 1, 1], [2, 0, 0]
    anim["animation.regeneracion.vertical.falta"] = {"loop": True, "animation_length": 1.0, "bones": {"root": {"scale": ES, "position": PO}, "rightArm": {"scale": 0.0}, "rightLeg": {"scale": 0.0}, "leftArm": {"scale": [2, 1, 1]}, "leftLeg": {"scale": [2, 1, 1]}}}
    marcas = ((0, .5), (1.0, .5), (1.12, .72), (1.2, .7), (1.34, .94), (1.42, .92), (1.55, 1.04), (1.65, 1), (2.2, 1))
    anim["animation.regeneracion.vertical.crece"] = {"animation_length": 2.2, "bones": {
        "root": {"scale": {f"{a_:.2f}": [q, 1, 1] for a_, q in marcas}, "position": {f"{a_:.2f}": [round(4 * (1 - q), 3), 0, 0] for a_, q in marcas}},
        **{h: {"scale": {f"{a_:.2f}": [round(1 / q, 3), 1, 1] for a_, q in marcas}} for h in ("leftArm", "leftLeg")}, "rightArm": brota(1.5, *lento), "rightLeg": brota(1.42, *lento)}}
    # Manos y pies: la extremidad se acorta y queda rígida, para que la herida no se despegue
    for x_, h, s_ in (("mano_d", "rightArm", .7), ("mano_i", "leftArm", .7), ("pie_d", "rightLeg", .72), ("pie_i", "leftLeg", .72)):
        anim[f"animation.regeneracion.{x_}.falta"] = {"loop": True, "animation_length": 1.0, "override_previous_animation": True, "bones": {h: {"scale": [1, s_, 1], "rotation": [0, 0, 0]}}}
        anim[f"animation.regeneracion.{x_}.crece"] = {"animation_length": 1.3, "override_previous_animation": True, "bones": {h: {"rotation": [0, 0, 0], "scale": {"0.0": [1, s_, 1], "0.6": [1, s_, 1], "0.75": [1.06, .86, 1.06], "0.82": [1, .84, 1], "1.0": [1.08, 1.06, 1.08], "1.1": [1, 1, 1], "1.3": [1, 1, 1]}}}}
    for x_ in ("pecho", "espalda"):
        for c_ in ("falta", "crece", "listo"): anim[f"animation.regeneracion.{x_}.{c_}"] = {"animation_length": 0.05, "bones": {"root": {"position": [0, 0, 0]}}}
    for x_ in ("reventar", "calcinado"):  # todo el cuerpo desaparece y vuelve a levantarse desde los pies
        anim[f"animation.regeneracion.{x_}.falta"] = {"loop": True, "animation_length": 1.0, "bones": {"root": {"scale": 0.0}}}
        anim[f"animation.regeneracion.{x_}.crece"] = {"animation_length": 2.2, "bones": {"root": brota(1.15, (.08, [.96, .2, .96]), (.22, [1.04, .5, 1.04]), (.32, [1, .48, 1]), (.5, [1.04, .82, 1.04]), (.58, [1, .8, 1]), (.74, [1.05, 1.06, 1.05]), (.86, [1, 1, 1]))}}
    anim["animation.regeneracion.aplastado.falta"] = {"loop": True, "animation_length": 1.0, "bones": {"root": {"scale": [1.55, .09, 1.55]}}}
    anim["animation.regeneracion.aplastado.crece"] = {"animation_length": 2.2, "bones": {"root": {"scale": {"0.0": [1.55, .09, 1.55], "0.35": [1.5, .14, 1.5], "0.55": [1.2, .5, 1.2], "0.7": [1.3, .38, 1.3], "0.95": [.92, .95, .92], "1.1": [1.08, .8, 1.08], "1.35": [.94, 1.14, .94], "1.55": [1.03, .96, 1.03], "1.8": [1, 1, 1], "2.2": [1, 1, 1]}}}}
    anim["animation.regeneracion.mob.sin_cabeza"] = {"loop": True, "animation_length": 1.0, "bones": {"head": {"scale": 0.0}}}
    anim["animation.regeneracion.mob.normal"] = {"animation_length": 0.05, "bones": {"head": {"scale": 1.0}}}
    for x_ in ("brazo_d", "brazo_i", "cabeza", "pierna_d", "pierna_i", "mano_d", "mano_i", "pie_d", "pie_i"): anim[f"animation.regeneracion.{x_}.listo"] = {"animation_length": 0.05, "bones": {"root": {"position": [0, 0, 0]}}}
    paso = lambda t0, d: f"math.clamp((variable.t - {t0}) / {d}, 0.0, 1.0)"
    anim["animation.regeneracion.herida"] = {"loop": True, "bones": {
        "munon": {"scale": f"(1.0 + math.sin(query.life_time * 420.0) * 0.03) * (1.0 - {paso(.75, .2)})"},
        "hueso": {"scale": [f"math.min(1.0, {paso(0, .06)}) * (variable.t < 1.0)", f"{paso(0, .3)} * (1.0 + math.sin({paso(0, .42)} * 180.0) * 0.12)", f"math.min(1.0, {paso(0, .06)}) * (variable.t < 1.0)"]},
        "musculo": {"scale": [f"{paso(.22, .3)} * (variable.t < 1.12) * (0.92 + math.sin(variable.t * 1500.0) * 0.05)", paso(.22, .42), f"{paso(.22, .3)} * (variable.t < 1.12) * (0.92 + math.cos(variable.t * 1500.0) * 0.05)"],
                    "rotation": [0, f"(1.0 - {paso(.22, .45)}) * 70.0", 0]}}}
    anim["animation.regeneracion.parte"] = {"loop": True, "bones": {"parte": {"rotation": [0, "query.is_on_ground ? 0.0 : query.life_time * (query.property('regeneracion:tipo') == 4 ? 70.0 : 500.0)", "query.is_on_ground ? 0.0 : query.life_time * (query.property('regeneracion:tipo') == 4 ? 0.0 : 760.0)"]}}}
    for c_ in ("falta", "crece", "listo"): anim[f"animation.regeneracion.vientre.{c_}"] = {"animation_length": 0.05, "bones": {"root": {"position": [0, 0, 0]}}}  # no oculta nada
    vaiven = f"query.property('{NS}vaiven')"
    def balanceo():
        """Ondea siempre un poco; al moverte se separa del cuerpo y tiembla. Al regenerarte, se recoge."""
        r_ = {}
        for c_ in range(4):
            for k in range(4):
                f_, a_ = c_ * 70 + k * 45, 3 + k * 2.5
                r_[f"cuelga{c_}_{k}"] = {"rotation": [f"-{2 + k} - math.abs(math.sin(query.life_time * {95 + c_ * 17}.0 + {f_})) * {a_} - {vaiven} * ({14 + k * 7}.0 + math.sin(query.life_time * {520 + c_ * 60}.0 + {f_}) * {9 + k * 3}.0)", 0,
                                                       f"math.sin(query.life_time * {120 + c_ * 23}.0 + {f_}) * ({a_} + {vaiven} * 13.0)"]}
            r_[f"cuelga{c_}_0"]["scale"] = [f"1.0 - {paso(.35, .25)}", f"1.0 - {paso(.1, .45)}", f"1.0 - {paso(.35, .25)}"]
        return r_
    anim["animation.regeneracion.herida"]["bones"].update(balanceo())
    for x_ in ("steve", "piel", "tinte"): anim["animation.regeneracion.herida"]["bones"][x_] = {"scale": "variable.t < 0.84"}  # la piel nueva ya la cubre
    vis = f"math.min(1.0, {paso(0, .06)}) * (variable.t < 1.0)"
    anim["animation.regeneracion.herida_vertical"] = {"loop": True, "bones": {
        "munon": {"scale": [f"(1.0 + math.sin(query.life_time * 420.0) * 0.06) * (variable.t < 0.72)", "variable.t < 0.72", "variable.t < 0.72"]},
        "hueso": {"scale": [f"{paso(0, .3)} * (1.0 + math.sin({paso(0, .42)} * 180.0) * 0.12) * (variable.t < 1.0)", vis, vis]},
        "musculo": {"scale": [f"{paso(.22, .42)} * (variable.t < 1.12)", f"{paso(.22, .3)} * (variable.t < 1.12) * (0.96 + math.sin(variable.t * 1500.0) * 0.02)", f"{paso(.22, .3)} * (variable.t < 1.12) * 0.95"]}}}
    anim["animation.regeneracion.herida_vertical"]["bones"].update(balanceo())
    # El corazón sigue latiendo un rato
    anim["animation.regeneracion.parte"]["bones"]["fijo"] = {"scale": f"query.property('{NS}tipo') == 7 ? 1.0 + math.max(0.0, math.sin(query.life_time * 480.0)) * 0.16 * math.clamp(1.0 - query.life_time / 12.0, 0.0, 1.0) : 1.0"}
    esc(RP / "animations/regeneracion.animation.json", {"format_version": "1.8.0", "animations": anim})
    formas = {"arrays": {"geometries": {"Array.formas": [f"Geometry.{x}" for x in ("brazo", "pierna", "cabeza", "trozo", "mitad", "vertical", "diagonal", "corazon", "cerebro", "pulmon", "higado", "intestino", "columna", "columna_pie", "mano", "pie", "costillar")]}}, "geometry": f"Array.formas[query.property('{NS}tipo')]", "materials": [{"*": "Material.default"}]}
    def capa(hueso, n=0, herida_=False):
        c = json.loads(json.dumps(formas))
        if herida_: c["arrays"]["geometries"] = {"Array.formas": [f"Geometry.{x}" for x in HER]}; c["geometry"] = f"Array.formas[query.property('{NS}parte')]"; c["part_visibility"] = [{"*": False}, {("rasgos" if hueso == "rasgos" else hueso): True if hueso == "fijo" else f"{'' if hueso == 'steve' else '!'}query.property('{NS}steve')"}]; c["textures"] = ["Texture.steve" if hueso == "steve" else "Texture.default"]
        if n:
            c["arrays"]["textures"] = {"Array.tonos": [f"Texture.{hueso.rstrip('2')}{i}" for i in range(n)]}
            c["textures"] = [f"Array.tonos[query.property('{NS}{ {'piel': 'piel', 'tinte': 'color', 'tinte2': 'color2'}[hueso]}')]"]
        return c
    esc(RP / "render_controllers/regeneracion.render_controllers.json", {"format_version": "1.8.0", "render_controllers": {
        "controller.render.regeneracion.fijo": capa("fijo"), "controller.render.regeneracion.steve": capa("steve"), "controller.render.regeneracion.rasgos": capa("rasgos"),
        "controller.render.regeneracion.tinte2": capa("tinte2", 16), **{f"controller.render.regeneracion.h_{x}": capa(x, q, True) for x, q in (("steve", 0), ("piel", 10), ("tinte", 16))},
        "controller.render.regeneracion.herida": {"part_visibility": [{"*": True}, {"steve": False}, {"piel": False}, {"tinte": False}], "arrays": {"geometries": {"Array.formas": [f"Geometry.{x}" for x in HER]}}, "geometry": f"Array.formas[query.property('{NS}parte')]", "materials": [{"*": "Material.default"}], "textures": ["Texture.default"]}, "controller.render.regeneracion.piel": capa("piel", 10), "controller.render.regeneracion.tinte": capa("tinte", 16)}})
    esc(RP / "entity/parte.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {"identifier": NS + "parte", "materials": {"default": "entity"},
        "textures": {"default": "textures/entity/regeneracion/fijo", "steve": "textures/entity/steve", **{f"piel{i}": f"textures/entity/regeneracion/piel{i}" for i in range(10)}, **{f"tinte{i}": f"textures/entity/regeneracion/tinte{i}" for i in range(16)}},
        "geometry": {x: f"geometry.regeneracion.{x}" for x in ("brazo", "pierna", "cabeza", "trozo", "mitad", "vertical", "diagonal", "corazon", "cerebro", "pulmon", "higado", "intestino", "columna", "columna_pie", "mano", "pie", "costillar")}, "animations": {"girar": "animation.regeneracion.parte"}, "scripts": {"scale": f"query.property('{NS}mini') ? 0.72 : 1.0", "animate": ["girar"]},
        "render_controllers": [f"controller.render.regeneracion.{x}" for x in ("piel", "tinte", "tinte2", "steve", "rasgos", "fijo")]}}})
    esc(RP / "entity/herida.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {"identifier": NS + "herida", "materials": {"default": "entity"},
        "textures": {"default": "textures/entity/regeneracion/fijo", "steve": "textures/entity/steve", **{f"piel{i}": f"textures/entity/regeneracion/piel{i}" for i in range(10)}, **{f"tinte{i}": f"textures/entity/regeneracion/tinte{i}" for i in range(16)}}, "geometry": {x: f"geometry.regeneracion.herida_{x}" for x in HER}, "animations": {"mover": "animation.regeneracion.herida", "mover_v": "animation.regeneracion.herida_vertical"},
        "scripts": {"scale": "0.9375", "animate": [{"mover": f"query.property('{NS}parte') != 6"}, {"mover_v": f"query.property('{NS}parte') == 6"}], "initialize": ["variable.t = 0.0;"], "pre_animation": [f"variable.t = query.property('{NS}crece') ? variable.t + query.delta_time * (query.property('{NS}parte') >= 5 && query.property('{NS}parte') <= 7 || query.property('{NS}parte') >= 15 ? 0.6 : 1.0) : 0.0;"]},
        "render_controllers": ["controller.render.regeneracion.herida"] + [f"controller.render.regeneracion.h_{x}" for x in ("steve", "piel", "tinte")]}}})

    # Partículas
    def part(n, comp, color, mat="particles_alpha"):
        esc(RP / f"particles/{n}.particle.json", {"format_version": "1.10.0", "particle_effect": {"description": {"identifier": NS + n, "basic_render_parameters": {"material": mat, "texture": "textures/particle/regeneracion"}},
            "components": {"minecraft:emitter_lifetime_once": {"active_time": .1}, "minecraft:particle_appearance_tinting": {"color": color}, "minecraft:particle_appearance_lighting": {}, **comp}}})
    uv = lambda x: {"texture_width": 32, "texture_height": 8, "uv": [x, 0], "uv_size": [8, 8]}
    def salpica(n, cant, tam, grav, vel, u, color, vida="math.random(0.7, 1.3)"):
        part(n, {"minecraft:emitter_rate_instant": {"num_particles": cant}, "minecraft:emitter_shape_sphere": {"radius": .08, "direction": "outwards"},
            "minecraft:particle_lifetime_expression": {"max_lifetime": vida}, "minecraft:particle_initial_speed": vel,
            "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, grav, 0], "linear_drag_coefficient": .8},
            "minecraft:particle_motion_collision": {"collision_drag": 12, "coefficient_of_restitution": .05, "collision_radius": .03},
            "minecraft:particle_appearance_billboard": {"size": [tam, tam], "facing_camera_mode": "lookat_xyz", "uv": uv(u)}}, color)
    salpica("gota", 7, "math.random(0.035, 0.085)", -11, "math.random(1.5, 4.0)", 0, ["math.random(0.5, 0.72)", .03, .05, 1])
    salpica("polvo", 5, "math.random(0.06, 0.13)", -1.6, "math.random(0.8, 2.0)", 16, [.96, .93, .85, 1], "math.random(1.2, 2.2)")
    salpica("brote", 9, "math.random(0.05, 0.09)", .8, "math.random(0.5, 1.4)", 24, [1.0, .55, .5, 1])
    salpica("vapor", 2, "math.random(0.1, 0.22)", 1.6, "math.random(0.3, 0.9)", 16, [1, .95, .93, .55], "math.random(0.4, 0.8)")
    salpica("tajo", 5, "math.random(0.04, 0.1)", -9, "math.random(3.0, 6.0)", 0, ["math.random(0.55, 0.8)", .03, .05, 1])
    salpica("humo", 5, "math.random(0.14, 0.3)", 1.3, "math.random(0.2, 0.7)", 16, [.14, .13, .13, .8], "math.random(1.0, 2.0)")
    part("charco", {"minecraft:emitter_rate_instant": {"num_particles": 9}, "minecraft:emitter_shape_disc": {"radius": .5, "plane_normal": "y", "direction": "outwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(12.0, 16.0)"}, "minecraft:particle_initial_speed": 0,
        "minecraft:particle_appearance_billboard": {"size": ["(0.2 + variable.particle_random_1 * 0.35) * math.min(1.0, 0.25 + variable.particle_age * 0.5)"] * 2, "facing_camera_mode": "emitter_transform_xz", "uv": uv(8)}},
        [.36, .015, .03, "variable.particle_age > variable.particle_lifetime - 2.0 ? (variable.particle_lifetime - variable.particle_age) / 2.0 : 1.0"], "particles_blend")
    part("mancha", {"minecraft:emitter_rate_instant": {"num_particles": 3}, "minecraft:emitter_shape_disc": {"radius": .55, "plane_normal": "y", "direction": "outwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(7.0, 11.0)"}, "minecraft:particle_initial_speed": 0,
        "minecraft:particle_appearance_billboard": {"size": ["0.14 + variable.particle_random_1 * 0.24"] * 2, "facing_camera_mode": "emitter_transform_xz", "uv": uv(8)}},
        [.42, .02, .04, "variable.particle_age > variable.particle_lifetime - 1.5 ? (variable.particle_lifetime - variable.particle_age) / 1.5 : 1.0"], "particles_blend")

    # Texturas: piel y tela lisas con grano leve, y la fija con herida, hueso, zapato y ojo
    ENT = RP / "textures/entity/regeneracion"; ENT.mkdir(parents=True, exist_ok=True)
    def liso(rgb, grano, lado=32):
        q = np.repeat(np.repeat(rng.normal(0, grano, (lado // 2, lado // 2, 1)), 2, 0), 2, 1)
        return np.clip(np.array(rgb, float) + q, 0, 255).astype(np.uint8)
    PIEL = [(244, 208, 184), (226, 178, 146), (200, 146, 110), (160, 108, 76), (112, 74, 52), (72, 48, 36), (92, 128, 78), (152, 130, 92), (74, 130, 122), (204, 128, 120)]
    TINTE = [(232, 234, 236), (156, 158, 154), (82, 86, 90), (32, 32, 38), (112, 72, 42), (168, 42, 38), (232, 122, 34), (240, 194, 58), (122, 186, 44), (78, 108, 32), (28, 138, 144), (70, 168, 212), (52, 62, 156), (118, 46, 166), (186, 70, 176), (238, 142, 172)]
    for i, q in enumerate(PIEL): Image.fromarray(liso(q, 4)).save(ENT / f"piel{i}.png")
    for i, q in enumerate(TINTE): Image.fromarray(liso(q, 7)).save(ENT / f"tinte{i}.png")
    # Textura de heridas a 8 píxeles por unidad. Cada zona se oscurece en la orilla: como cubre una cara completa, las piezas se ven redondeadas.
    def ruido(h, w, *esc_):
        """Ruido suave de varias escalas, entre 0 y 1."""
        out, tot = np.zeros((h, w)), 0
        for k, e_ in enumerate(esc_):
            gr = rng.random((h // e_ + 3, w // e_ + 3)); y, x = np.mgrid[0:h, 0:w] / e_; i, j_ = y.astype(int), x.astype(int); fy, fx = y - i, x - j_; fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
            out += ((gr[i, j_] * (1 - fx) + gr[i, j_ + 1] * fx) * (1 - fy) + (gr[i + 1, j_] * (1 - fx) + gr[i + 1, j_ + 1] * fx) * fy) / 2 ** k; tot += 1 / 2 ** k
        return out / tot
    def rampa(v, *cs): xs = np.linspace(0, 1, len(cs)); return np.stack([np.interp(v, xs, [c_[k] for c_ in cs]) for k in range(3)], -1)
    def relieve(alt, f_=1.0):
        """Luz desde arriba a la izquierda y brillo húmedo en las crestas."""
        gy, gx = np.gradient(alt); return np.clip(1 - (gx + gy) * 3.2 * f_, .45, 1.6)[..., None], (np.clip(-(gx + gy) * 6 * f_ - .35, 0, 1) ** 2)[..., None]
    def zona(alt, colores, f_=1.0, brillo=150, orilla=.5):
        h, w = alt.shape; luz, br = relieve(alt, f_); y, x = np.mgrid[0:h, 0:w]; b_ = np.minimum(np.minimum(x, w - 1 - x) / w, np.minimum(y, h - 1 - y) / h)
        return np.clip((rampa(alt, *colores) * luz + br * brillo) * (orilla + (1 - orilla) * np.clip(b_ / .16, 0, 1) ** .7)[..., None], 0, 255)
    t = np.zeros((256, 256, 3)); Y, X_ = np.mgrid[0:128, 0:128].astype(float)
    ond = X_ + 7 * ruido(128, 128, 34, 17) * 2; fib = .5 + .5 * np.sin(ond * .82); haz_ = .5 + .5 * np.sin(ond * .2 + 1)  # haces de músculo con fibras finas
    t[:128, :128] = zona(np.clip(fib * .4 + haz_ * .4 + ruido(128, 128, 16, 6, 3) * .3, 0, 1), ((58, 2, 10), (128, 12, 22), (184, 36, 40), (222, 92, 84)), 1.1)
    vena = np.abs(X_ - 40 - 14 * np.sin(Y * .05)) < 1.6; t[:128, :128][vena] = (74, 22, 60)
    y6, x6 = np.mgrid[0:64, 0:64].astype(float)
    poro = ruido(64, 64, 14, 6, 3); hu_ = zona(poro * .5 + .45, ((150, 118, 82), (206, 184, 142), (232, 220, 190), (246, 240, 220)), .8, 60, .55); hu_[ruido(64, 64, 4, 2) > .78] = (112, 58, 44)
    gri = np.abs(x6 - 30 - 9 * ruido(64, 64, 12, 5) * 2 + 9) < .8; hu_[gri] = (120, 84, 60); t[:64, 128:192] = hu_ * .88 + np.array((150, 30, 30)) * .12 * (ruido(64, 64, 20, 9) > .5)[..., None] + hu_ * .12 * (ruido(64, 64, 20, 9) <= .5)[..., None]
    t[:64, 192:] = (24, 16, 20)
    cel = np.min([np.hypot(x6 - a_, y6 - b_) for a_, b_ in rng.uniform(0, 64, (70, 2))], 0); t[64:128, 128:192] = zona(np.clip(1 - cel / 6, 0, 1), ((120, 30, 32), (188, 92, 74), (222, 146, 112), (238, 184, 150)), .6, 110)
    tb = np.sin(np.pi * y6 / 63) ** .8; t[64:128, 192:] = zona(np.clip(tb * .75 + .12 * np.sin(x6 * .75) + ruido(64, 64, 12, 5) * .15, 0, 1), ((78, 18, 32), (164, 70, 78), (212, 124, 122), (240, 176, 166)), .9, 170, .6)
    red = np.abs(np.sin(ruido(64, 64, 16, 8) * 14)) < .16; t[64:128, 192:][red] = t[64:128, 192:][red] * .55 + np.array((120, 14, 40)) * .45  # vasos sobre el intestino
    osc = np.clip(fib[:64] * .3 + ruido(64, 128, 20, 8, 3) * .7, 0, 1); t[128:192, 128:] = zona(osc, ((22, 0, 4), (62, 3, 10), (104, 10, 18), (150, 28, 32)), 1.1, 130)
    ten = .5 + .5 * np.sin(Y[:64] * 1.5 + ruido(64, 128, 24, 10) * 6); t[192:, 128:] = zona(ten * .6 + .3, ((150, 92, 84), (206, 166, 148), (234, 212, 192), (250, 240, 226)), .6, 90, .6)
    ca_ = ruido(64, 64, 18, 7, 3); t[128:192, :64] = zona(ca_, ((14, 12, 12), (34, 30, 30), (56, 50, 48), (88, 78, 72)), .9, 30); br_ = np.abs(ruido(64, 64, 14, 6) - .5) < .025; t[128:192, :64][br_] = (214, 82, 22)
    pl = ruido(64, 64, 15, 9) * 24; sur = np.abs(np.sin(pl)); t[128:192, 64:128] = zona(np.clip(sur ** .55, 0, 1), ((96, 30, 40), (188, 112, 112), (226, 166, 158), (242, 200, 188)), .9, 120)
    al_ = np.min([np.hypot(x6 - a_, y6 - b_) for a_, b_ in rng.uniform(0, 64, (150, 2))], 0); t[192:, :64] = zona(np.clip(1 - al_ / 4.4, 0, 1) * .6 + ruido(64, 64, 20, 9) * .35, ((70, 16, 28), (142, 54, 62), (188, 94, 96), (220, 142, 138)), .7, 120)
    t[192:, 64:128] = zona(ruido(64, 64, 26, 12, 5) * .6 + .5 * np.exp(-((x6 - 24) ** 2 + (y6 - 22) ** 2) / 420), ((44, 4, 12), (96, 12, 20), (138, 26, 30), (176, 58, 54)), .8, 190); rv = np.abs(x6 - 40 - 9 * np.sin(y6 * .1)) < 1.4; t[192:, 64:128][rv] = (54, 14, 46)
    Image.fromarray(np.clip(t, 0, 255).astype(np.uint8)).save(ENT / "fijo.png")
    p = Image.new("RGBA", (32, 8)); d = ImageDraw.Draw(p); W = (255,) * 3 + (255,)
    d.rectangle([1, 1, 6, 6], fill=W); d.polygon([(9, 3), (11, 1), (14, 1), (15, 4), (13, 7), (10, 6)], fill=W); d.ellipse([16, 1, 22, 7], fill=W); d.line([(24, 6), (27, 2), (31, 4)], fill=W)
    (RP / "textures/particle").mkdir(parents=True, exist_ok=True); p.save(RP / "textures/particle/regeneracion.png")
    a = Image.new("RGBA", (16, 16)); d = ImageDraw.Draw(a)  # corazón con pulso
    d.polygon([(1, 5), (3, 2), (6, 2), (8, 4), (10, 2), (13, 2), (15, 5), (14, 8), (8, 14), (2, 8)], fill=(196, 40, 48, 255), outline=(84, 10, 22, 255))
    d.line([(2, 8), (5, 8), (7, 5), (9, 10), (11, 7), (14, 7)], fill=(255, 236, 220, 255)); (RP / "textures/items").mkdir(parents=True, exist_ok=True); a.save(RP / "textures/items/regeneracion_pulso.png")
    q_ = Image.new("RGBA", (16, 16)); d = ImageDraw.Draw(q_)  # brazo cortado con estela
    d.line([(4, 11), (10, 5)], fill=(60, 34, 26, 255), width=5); d.line([(4, 11), (10, 5)], fill=(186, 128, 94, 255), width=3); d.rectangle([2, 10, 4, 13], fill=(186, 128, 94, 255), outline=(60, 34, 26, 255))
    d.rectangle([9, 3, 12, 6], fill=(168, 24, 32, 255), outline=(74, 6, 16, 255)); d.line([(11, 4), (14, 1)], fill=(238, 226, 198, 255), width=2)
    for z_ in ((8, 13), (11, 11), (14, 8)): d.line([z_, (z_[0] + 1, z_[1] - 1)], fill=(236, 236, 236, 190))
    q_.save(RP / "textures/items/regeneracion_brazo.png")
    q_ = Image.new("RGBA", (16, 16)); d = ImageDraw.Draw(q_)  # garra que sostiene una columna
    for k in range(5): d.rectangle([6 + k % 2, 5 + k * 2, 9 + k % 2, 6 + k * 2], fill=(238, 226, 198, 255)); d.point([(5 + k % 2, 5 + k * 2), (10 + k % 2, 5 + k * 2)], fill=(168, 24, 32, 255))
    for l_ in ([(2, 9), (2, 4), (5, 1)], [(6, 4), (6, 1)], [(9, 4), (10, 1)], [(13, 9), (13, 4), (12, 2)]): d.line(l_, fill=(64, 60, 72, 255), width=2)
    d.line([(2, 6), (13, 6)], fill=(96, 92, 106, 255), width=2); d.point([(5, 1), (6, 1), (10, 1), (12, 2)], fill=(222, 222, 232, 255)); q_.save(RP / "textures/items/regeneracion_garra.png")
    icono = Image.new("RGBA", (128, 128), (36, 30, 40, 255)); q = a.resize((112, 112), 0); icono.alpha_composite(q, (8, 8)); icono.save(BP / "pack_icon.png"); icono.save(RP / "pack_icon.png")

    # Sonidos sintetizados
    SR = 44100; T = lambda q: np.arange(int(q * SR)) / SR; fil = lambda s, f, k: sosfilt(butter(2, f, k, fs=SR, output="sos"), s); rui = lambda q: rng.normal(size=int(q * SR))
    def humedo(q, n, f0):
        s = np.zeros(int(q * SR))
        for _ in range(n):
            e = T(.07); b = np.sin(2 * np.pi * (rng.uniform(.6, 1.5) * f0 * e + 900 * e ** 2)) * np.exp(-e * 55); i = int(rng.uniform(0, q - .08) * SR); s[i:i + len(b)] += b * rng.uniform(.3, 1)
        return s
    rasga = lambda q, n: fil(rui(q), [900, 6000], "band") * (np.abs(np.sin(np.pi * n * T(q) / q)) ** 6)
    filo = np.sin(2 * np.pi * (2600 * T(.8) + 900 * T(.8) ** 2)) * np.exp(-T(.8) * 9) * .35 + fil(rui(.8), [3000, 9000], "band") * np.exp(-((T(.8) - .07) / .05) ** 2)
    son = {"partir": filo + np.concatenate([np.zeros(int(.12 * SR)), humedo(.8, 40, 200)])[:int(.8 * SR)] + 1.3 * fil(rui(.8), 180, "low") * np.exp(-T(.8) * 6) * (T(.8) > .1), "reventar": 1.5 * np.sin(2 * np.pi * (46 * T(1.1) + 5 * (1 - np.exp(-T(1.1) * 24)))) * np.exp(-T(1.1) * 5) + fil(rui(1.1), 1400, "low") * np.exp(-T(1.1) * 9) * 2 + humedo(1.1, 60, 230) * .9,
           "vertebras": sum(np.where(T(.5) >= q, np.exp(-np.clip(T(.5) - q, 0, 9) * 130), 0) for q in (.01, .07, .12, .2, .27)) * fil(rui(.5), [700, 5200], "band") * 1.4 + humedo(.5, 9, 240) * .5, "arrancar": .9 * rasga(.55, 9) * np.exp(-T(.55) * 3) + humedo(.55, 16, 260) + 1.2 * fil(rui(.55), 220, "low") * np.exp(-T(.55) * 9),
           "crecer": humedo(1.35, 46, 210) * np.interp(T(1.35), [0, .3, 1.05, 1.35], [.4, 1, 1, 0]) + .8 * sum(np.where(T(1.35) >= q, np.exp(-np.clip(T(1.35) - q, 0, 9) * 60), 0) for q in (.04, .13, .22, .3)) * fil(rui(1.35), [1200, 5000], "band") + .5 * np.sin(2 * np.pi * (70 * T(1.35) + 90 * T(1.35) ** 2)) * np.interp(T(1.35), [0, .9, 1.05, 1.35], [0, 1, .2, 0]),
           "acelerar": np.concatenate([np.exp(-T(.28) * 13) * np.sin(2 * np.pi * (58 * T(.28) + 3 * (1 - np.exp(-T(.28) * 40)))) * q for q in (1, .7, 1, .7)]) + .5 * humedo(1.12, 20, 300)[:4 * len(T(.28))]}
    (RP / "sounds/regeneracion").mkdir(parents=True, exist_ok=True)
    for n, s in son.items():
        s = np.tanh(s / np.abs(s).max() * 1.6); s *= .85 / np.abs(s).max(); s[-400:] *= np.linspace(1, 0, 400)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", str(RP / f"sounds/regeneracion/{n}.ogg")], input=(s * 32767).astype("<i2").tobytes(), check=True)
    esc(RP / "sounds/sound_definitions.json", {"format_version": "1.14.0", "sound_definitions": {f"regeneracion.{n}": {"category": "player", "sounds": [f"sounds/regeneracion/{n}"]} for n in son}})


def empaquetar():
    (R / "dist").mkdir(exist_ok=True)
    with zipfile.ZipFile(R / "dist/Regeneracion.mcaddon", "w", zipfile.ZIP_DEFLATED) as z:
        for b in ("BP", "RP"):
            for f in sorted((R / b).rglob("*")):
                if f.is_file():
                    if f.suffix == ".json": json.loads(f.read_text(encoding="utf-8"))
                    z.write(f, f"Regeneracion_{b}/{f.relative_to(R / b).as_posix()}")
    print("Listo: dist/Regeneracion.mcaddon")


API, MOTOR = "2.6.0", [1, 26, 10]
if __name__ == "__main__":
    if "empaquetar" not in sys.argv: generar()
    empaquetar()
