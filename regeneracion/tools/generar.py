"""Genera los JSON, texturas y sonidos de Regeneración y empaqueta dist/. Requiere pillow, numpy, scipy y ffmpeg.
OJO: sobrescribe lo que hayas editado a mano. Para solo empaquetar: python3 tools/generar.py empaquetar"""
import json, subprocess, sys, zipfile
from pathlib import Path

R = Path(__file__).resolve().parent.parent
BP, RP, NS, V = R / "BP", R / "RP", "regeneracion:", [0, 4, 0]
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
    esc(BP / "items/pulso.json", {"format_version": "1.21.60", "minecraft:item": {"description": {"identifier": NS + "pulso", "menu_category": {"category": "equipment"}}, "components": {
        "minecraft:display_name": {"value": "Pulso Vital"}, "minecraft:icon": NS + "pulso", "minecraft:max_stack_size": 1, "minecraft:allow_off_hand": False,
        "minecraft:can_destroy_in_creative": False, "minecraft:interact_button": "Regenerarse", "minecraft:hand_equipped": True}}})
    esc(RP / "textures/item_texture.json", {"resource_pack_name": "regeneracion", "texture_name": "atlas.items", "texture_data": {NS + "pulso": {"textures": "textures/items/regeneracion_pulso"}}})
    esc(BP / "entities/parte.json", {"format_version": "1.21.60", "minecraft:entity": {"description": {"identifier": NS + "parte", "is_spawnable": False, "is_summonable": True,
        "properties": {NS + "tipo": {"type": "int", "range": [0, 4], "default": 0, "client_sync": True},
            NS + "steve": {"type": "bool", "default": False, "client_sync": True}, NS + "piel": {"type": "int", "range": [0, 5], "default": 2, "client_sync": True}, NS + "color": {"type": "int", "range": [0, 15], "default": 11, "client_sync": True}}}, "components": {
        "minecraft:type_family": {"family": ["inanimate", "regeneracion"]}, "minecraft:collision_box": {"width": 0.3, "height": 0.3}, "minecraft:health": {"value": 1, "max": 1},
        "minecraft:damage_sensor": {"triggers": [{"cause": "all", "deals_damage": "no"}]}, "minecraft:physics": {}, "minecraft:fire_immune": {},
        "minecraft:pushable": {"is_pushable": False, "is_pushable_by_piston": True}, "minecraft:transient": {}}}})

    esc(BP / "entities/herida.json", {"format_version": "1.21.60", "minecraft:entity": {"description": {"identifier": NS + "herida", "is_spawnable": False, "is_summonable": True,
        "properties": {NS + "parte": {"type": "int", "range": [0, 5], "default": 0, "client_sync": True}, NS + "crece": {"type": "bool", "default": False, "client_sync": True}}}, "components": {
        "minecraft:type_family": {"family": ["inanimate", "regeneracion"]}, "minecraft:collision_box": {"width": 0, "height": 0}, "minecraft:health": {"value": 1, "max": 1},
        "minecraft:damage_sensor": {"triggers": [{"cause": "all", "deals_damage": "no"}]}, "minecraft:physics": {"has_gravity": False, "has_collision": False}, "minecraft:fire_immune": {},
        "minecraft:pushable": {"is_pushable": False, "is_pushable_by_piston": False}, "minecraft:transient": {}}}})
    # Modelos con tres huesos: "piel" y "tinte" cambian de color; "fijo" es herida, hueso, zapato y ojos
    CARAS = ("north", "south", "east", "west", "up", "down")
    LISO, FIBRA, HUESO, ZAPATO, OJO, OSCURO, TENDON, GRASA, TRIPA = [0, 0, 32, 32], [0, 0, 16, 16], [16, 0, 8, 8], [0, 16, 16, 16], [24, 0, 8, 8], [16, 16, 16, 8], [16, 24, 16, 8], [16, 8, 8, 8], [24, 8, 8, 8]
    r3 = lambda q: [round(float(x), 3) for x in q]
    def cubos(l):
        out = []
        for o, s, z, *g_ in l:
            q = {"origin": r3(o), "size": r3(s), "uv": {k: {"uv": z[:2], "uv_size": z[2:]} for k in CARAS}}
            if g_: q["pivot"], q["rotation"] = r3([o[i] + s[i] / 2 for i in range(3)]) if len(g_) == 1 else r3(g_[1]), r3(g_[0])
            out.append(q)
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
            [([-2.6, 2.6, -4.1], [1, 1.6, .2], OJO), ([1.6, 2.6, -4.1], [1, 1.6, .2], OJO)] + cuello, (([-4, 0, -4], [8, 8, 8], (0, 0)), 0)),
        geo("trozo", (), (), pedazo()), MITAD]})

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
    def herida_torso():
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
        piv = [0, 12, 0]
        return {"description": {"identifier": "geometry.regeneracion.herida_torso", "texture_width": 32, "texture_height": 32, "visible_bounds_width": 3, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1, 0]},
                "bones": [{"name": "munon", "pivot": piv, "cubes": cubos(cintura(11.8, 1))}, {"name": "hueso", "pivot": piv, "cubes": cubos(hu)}, {"name": "musculo", "pivot": piv, "cubes": cubos(mu)}]}
    HER = ("brazo_d", "brazo_i", "pierna_d", "pierna_i", "cabeza", "torso")
    esc(RP / "models/entity/regeneracion_heridas.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [
        herida("brazo_d", -6, 23, 10.6, -1), herida("brazo_i", 6, 23, 10.6, -1), herida("pierna_d", -1.95, 11.8, 11, -1), herida("pierna_i", 1.95, 11.8, 11, -1), herida("cabeza", 0, 24, 6.8, 1, 5), herida_torso()]})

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
    anim["animation.regeneracion.torso.crece"] = {"animation_length": 2.2, "bones": {"body": brota(1.0, *lento), "rightArm": brota(1.4, *lento), "leftArm": brota(1.46, *lento), "head": brota(1.58, *lento)}}
    for x_ in ("brazo_d", "brazo_i", "cabeza"): anim[f"animation.regeneracion.{x_}.listo"] = {"animation_length": 0.05, "bones": {"root": {"position": [0, 0, 0]}}}
    paso = lambda t0, d: f"math.clamp((variable.t - {t0}) / {d}, 0.0, 1.0)"
    anim["animation.regeneracion.herida"] = {"loop": True, "bones": {
        "munon": {"scale": f"(1.0 + math.sin(query.life_time * 420.0) * 0.03) * (1.0 - {paso(.75, .2)})"},
        "hueso": {"scale": [f"math.min(1.0, {paso(0, .06)}) * (variable.t < 1.0)", f"{paso(0, .3)} * (1.0 + math.sin({paso(0, .42)} * 180.0) * 0.12)", f"math.min(1.0, {paso(0, .06)}) * (variable.t < 1.0)"]},
        "musculo": {"scale": [f"{paso(.22, .3)} * (variable.t < 1.12) * (0.92 + math.sin(variable.t * 1500.0) * 0.05)", paso(.22, .42), f"{paso(.22, .3)} * (variable.t < 1.12) * (0.92 + math.cos(variable.t * 1500.0) * 0.05)"],
                    "rotation": [0, f"(1.0 - {paso(.22, .45)}) * 70.0", 0]}}}
    anim["animation.regeneracion.parte"] = {"loop": True, "bones": {"parte": {"rotation": [0, "query.is_on_ground ? 0.0 : query.life_time * (query.property('regeneracion:tipo') == 4 ? 70.0 : 500.0)", "query.is_on_ground ? 0.0 : query.life_time * (query.property('regeneracion:tipo') == 4 ? 0.0 : 760.0)"]}}}
    esc(RP / "animations/regeneracion.animation.json", {"format_version": "1.8.0", "animations": anim})
    formas = {"arrays": {"geometries": {"Array.formas": [f"Geometry.{x}" for x in ("brazo", "pierna", "cabeza", "trozo", "mitad")]}}, "geometry": f"Array.formas[query.property('{NS}tipo')]", "materials": [{"*": "Material.default"}]}
    def capa(hueso, n=0):
        c = json.loads(json.dumps(formas)); c["part_visibility"] = [{"*": False}, {("rasgos" if hueso == "rasgos" else hueso): True if hueso == "fijo" else f"{'' if hueso == 'steve' else '!'}query.property('{NS}steve')"}]; c["textures"] = ["Texture.steve" if hueso == "steve" else "Texture.default"]
        if n:
            c["arrays"]["textures"] = {"Array.tonos": [f"Texture.{hueso}{i}" for i in range(n)]}
            c["textures"] = [f"Array.tonos[query.property('{NS}{'piel' if hueso == 'piel' else 'color'}')]"]
        return c
    esc(RP / "render_controllers/regeneracion.render_controllers.json", {"format_version": "1.8.0", "render_controllers": {
        "controller.render.regeneracion.fijo": capa("fijo"), "controller.render.regeneracion.steve": capa("steve"), "controller.render.regeneracion.rasgos": capa("rasgos"),
        "controller.render.regeneracion.herida": {"arrays": {"geometries": {"Array.formas": [f"Geometry.{x}" for x in HER]}}, "geometry": f"Array.formas[query.property('{NS}parte')]", "materials": [{"*": "Material.default"}], "textures": ["Texture.default"]}, "controller.render.regeneracion.piel": capa("piel", 6), "controller.render.regeneracion.tinte": capa("tinte", 16)}})
    esc(RP / "entity/parte.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {"identifier": NS + "parte", "materials": {"default": "entity"},
        "textures": {"default": "textures/entity/regeneracion/fijo", "steve": "textures/entity/steve", **{f"piel{i}": f"textures/entity/regeneracion/piel{i}" for i in range(6)}, **{f"tinte{i}": f"textures/entity/regeneracion/tinte{i}" for i in range(16)}},
        "geometry": {x: f"geometry.regeneracion.{x}" for x in ("brazo", "pierna", "cabeza", "trozo", "mitad")}, "animations": {"girar": "animation.regeneracion.parte"}, "scripts": {"animate": ["girar"]},
        "render_controllers": [f"controller.render.regeneracion.{x}" for x in ("piel", "tinte", "steve", "rasgos", "fijo")]}}})
    esc(RP / "entity/herida.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {"identifier": NS + "herida", "materials": {"default": "entity"},
        "textures": {"default": "textures/entity/regeneracion/fijo"}, "geometry": {x: f"geometry.regeneracion.herida_{x}" for x in HER}, "animations": {"mover": "animation.regeneracion.herida"},
        "scripts": {"scale": "0.9375", "animate": ["mover"], "initialize": ["variable.t = 0.0;"], "pre_animation": [f"variable.t = query.property('{NS}crece') ? variable.t + query.delta_time * (query.property('{NS}parte') == 5 ? 0.6 : 1.0) : 0.0;"]},
        "render_controllers": ["controller.render.regeneracion.herida"]}}})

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
    part("mancha", {"minecraft:emitter_rate_instant": {"num_particles": 3}, "minecraft:emitter_shape_disc": {"radius": .55, "plane_normal": "y", "direction": "outwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(7.0, 11.0)"}, "minecraft:particle_initial_speed": 0,
        "minecraft:particle_appearance_billboard": {"size": ["0.14 + variable.particle_random_1 * 0.24"] * 2, "facing_camera_mode": "emitter_transform_xz", "uv": uv(8)}},
        [.42, .02, .04, "variable.particle_age > variable.particle_lifetime - 1.5 ? (variable.particle_lifetime - variable.particle_age) / 1.5 : 1.0"], "particles_blend")

    # Texturas: piel y tela lisas con grano leve, y la fija con herida, hueso, zapato y ojo
    ENT = RP / "textures/entity/regeneracion"; ENT.mkdir(parents=True, exist_ok=True)
    def liso(rgb, grano, lado=32):
        q = np.repeat(np.repeat(rng.normal(0, grano, (lado // 2, lado // 2, 1)), 2, 0), 2, 1)
        return np.clip(np.array(rgb, float) + q, 0, 255).astype(np.uint8)
    PIEL = [(244, 208, 184), (226, 178, 146), (200, 146, 110), (160, 108, 76), (112, 74, 52), (72, 48, 36)]
    TINTE = [(232, 234, 236), (156, 158, 154), (82, 86, 90), (32, 32, 38), (112, 72, 42), (168, 42, 38), (232, 122, 34), (240, 194, 58), (122, 186, 44), (78, 108, 32), (28, 138, 144), (70, 168, 212), (52, 62, 156), (118, 46, 166), (186, 70, 176), (238, 142, 172)]
    for i, q in enumerate(PIEL): Image.fromarray(liso(q, 4)).save(ENT / f"piel{i}.png")
    for i, q in enumerate(TINTE): Image.fromarray(liso(q, 7)).save(ENT / f"tinte{i}.png")
    # Textura de heridas a 4 píxeles por unidad: fibras con brillo húmedo, hueso con grietas y tendón
    t = np.zeros((128, 128, 3)); yy, xx = np.mgrid[0:64, 0:64]
    onda = np.sin(xx * .95 + np.sin(yy * .16) * 2.2) * .5 + np.sin(xx * .41 + yy * .05) * .5
    def fibra(w, h, a_, b_): f_ = (onda[:h, :w, None] + 1) / 2 + rng.normal(0, .09, (h, w, 1)); return np.array(a_) * (1 - f_) + np.array(b_) * f_
    t[:64, :64] = fibra(64, 64, (92, 6, 16), (196, 44, 48)); t[:64, :64][(onda > .82) & (rng.random((64, 64)) < .5)] = (246, 150, 140)
    t[64:96, 64:] = fibra(64, 32, (48, 2, 10), (124, 16, 26)); t[96:, 64:] = fibra(64, 32, (206, 160, 140), (244, 222, 200))
    t[:32, 64:96] = np.array((228, 216, 186)) + rng.normal(0, 7, (32, 32, 1)); t[:32, 64:96][np.abs(np.sin(xx[:32, :32] * .5 + np.sin(yy[:32, :32] * .4) * 1.4)) < .1] = (172, 150, 116); t[24:32, 64:96] = (170, 60, 56)
    t[32:64, 64:96] = np.array((196, 104, 88)) + rng.normal(0, 12, (32, 32, 1)) + (np.sin(xx[:32, :32] * .9) * np.sin(yy[:32, :32] * .8) * 16)[..., None]
    brillo = np.exp(-((yy[:32, :32] - 10) / 5.) ** 2)[..., None]; t[32:64, 96:] = np.array((176, 84, 92)) * (1 - brillo * .6) + np.array((250, 178, 176)) * brillo * .6 + rng.normal(0, 5, (32, 32, 1)); t[32:64, 96:][np.abs(xx[:32, :32] % 11 - 5) < 1] *= .72
    t[64:, :64] = np.array((58, 54, 56)) + rng.normal(0, 6, (64, 64, 1)); t[:32, 96:] = (34, 30, 34)
    Image.fromarray(np.clip(t, 0, 255).astype(np.uint8)).save(ENT / "fijo.png")
    p = Image.new("RGBA", (32, 8)); d = ImageDraw.Draw(p); W = (255,) * 3 + (255,)
    d.rectangle([1, 1, 6, 6], fill=W); d.polygon([(9, 3), (11, 1), (14, 1), (15, 4), (13, 7), (10, 6)], fill=W); d.ellipse([16, 1, 22, 7], fill=W); d.line([(24, 6), (27, 2), (31, 4)], fill=W)
    (RP / "textures/particle").mkdir(parents=True, exist_ok=True); p.save(RP / "textures/particle/regeneracion.png")
    a = Image.new("RGBA", (16, 16)); d = ImageDraw.Draw(a)  # corazón con pulso
    d.polygon([(1, 5), (3, 2), (6, 2), (8, 4), (10, 2), (13, 2), (15, 5), (14, 8), (8, 14), (2, 8)], fill=(196, 40, 48, 255), outline=(84, 10, 22, 255))
    d.line([(2, 8), (5, 8), (7, 5), (9, 10), (11, 7), (14, 7)], fill=(255, 236, 220, 255)); (RP / "textures/items").mkdir(parents=True, exist_ok=True); a.save(RP / "textures/items/regeneracion_pulso.png")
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
    son = {"partir": filo + np.concatenate([np.zeros(int(.12 * SR)), humedo(.8, 40, 200)])[:int(.8 * SR)] + 1.3 * fil(rui(.8), 180, "low") * np.exp(-T(.8) * 6) * (T(.8) > .1), "arrancar": .9 * rasga(.55, 9) * np.exp(-T(.55) * 3) + humedo(.55, 16, 260) + 1.2 * fil(rui(.55), 220, "low") * np.exp(-T(.55) * 9),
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
