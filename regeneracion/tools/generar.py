"""Genera los JSON, texturas y sonidos de Regeneración y empaqueta dist/. Requiere pillow, numpy, scipy y ffmpeg.
OJO: sobrescribe lo que hayas editado a mano. Para solo empaquetar: python3 tools/generar.py empaquetar"""
import json, subprocess, sys, zipfile
from pathlib import Path

R = Path(__file__).resolve().parent.parent
BP, RP, NS, V = R / "BP", R / "RP", "regeneracion:", [0, 2, 0]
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
        "properties": {NS + "tipo": {"type": "int", "range": [0, 3], "default": 0, "client_sync": True},
            NS + "piel": {"type": "int", "range": [0, 5], "default": 2, "client_sync": True}, NS + "color": {"type": "int", "range": [0, 15], "default": 11, "client_sync": True}}}, "components": {
        "minecraft:type_family": {"family": ["inanimate", "regeneracion"]}, "minecraft:collision_box": {"width": 0.3, "height": 0.3}, "minecraft:health": {"value": 1, "max": 1},
        "minecraft:damage_sensor": {"triggers": [{"cause": "all", "deals_damage": "no"}]}, "minecraft:physics": {}, "minecraft:fire_immune": {},
        "minecraft:pushable": {"is_pushable": False, "is_pushable_by_piston": True}, "minecraft:transient": {}}}})

    # Modelos con tres huesos: "piel" y "tinte" cambian de color; "fijo" es herida, hueso, zapato y ojos
    def geo(n, piel=(), tinte=(), fijo=()):
        def cubos(l): return [{"origin": o, "size": s, "uv": {c: {"uv": z[:2], "uv_size": z[2:]} for c in ("north", "south", "east", "west", "up", "down")}} for o, s, z in l]
        return {"description": {"identifier": f"geometry.regeneracion.{n}", "texture_width": 32, "texture_height": 32, "visible_bounds_width": 2, "visible_bounds_height": 2, "visible_bounds_offset": [0, 0.5, 0]},
                "bones": [{"name": "raiz", "pivot": [0, 2, 0]}, {"name": "parte", "parent": "raiz", "pivot": [0, 2, 0]}] +
                [{"name": h, "parent": "parte", "pivot": [0, 2, 0], "cubes": cubos(l)} for h, l in (("piel", piel), ("tinte", tinte), ("fijo", fijo)) if l]}
    LISO, HERIDA, HUESO, ZAPATO, OJO = [0, 0, 32, 32], [0, 0, 16, 16], [16, 0, 8, 8], [0, 16, 16, 16], [24, 0, 8, 8]
    esc(RP / "models/entity/regeneracion.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [
        geo("brazo", [([-6, 0, -2], [8, 4, 4], LISO)], [([1.9, -.15, -2.15], [4, 4.3, 4.3], LISO)], [([5.4, .1, -1.9], [.7, 3.8, 3.8], HERIDA), ([6, 1.2, -.8], [1.6, 1.6, 1.6], HUESO)]),
        geo("pierna", (), [([-6, 0, -2], [9, 4, 4], LISO)], [([3, -.15, -2.15], [3, 4.3, 4.3], ZAPATO), ([-6.2, .1, -1.9], [.4, 3.8, 3.8], HERIDA), ([-7.6, 1.2, -.8], [1.6, 1.6, 1.6], HUESO)]),
        geo("cabeza", [([-4, 0, -4], [8, 8, 8], LISO)], [([-4.2, 6.6, -4.2], [8.4, 1.8, 8.4], LISO), ([-4.2, 3.4, 2], [8.4, 3.3, 2.3], LISO)],
            [([-2.6, 2.6, -4.1], [1, 1.6, .2], OJO), ([1.6, 2.6, -4.1], [1, 1.6, .2], OJO), ([-3.6, -.3, -3.6], [7.2, .4, 7.2], HERIDA), ([-.8, -1.5, -.8], [1.6, 1.5, 1.6], HUESO)]),
        geo("trozo", (), (), [([-2, 0, -1.5], [4, 3, 3], HERIDA), ([0, 1, -1], [3, 2.4, 2], HERIDA)])]})

    # Animaciones: cada parte del jugador se encoge a cero y luego rebrota
    anim = {}
    for parte, h in {"brazo_d": "rightArm", "brazo_i": "leftArm", "pierna_d": "rightLeg", "pierna_i": "leftLeg", "cabeza": "head"}.items():
        anim[f"animation.regeneracion.{parte}.falta"] = {"loop": True, "animation_length": 1.0, "bones": {h: {"scale": 0.0}}}
        anim[f"animation.regeneracion.{parte}.crece"] = {"animation_length": 1.4, "bones": {h: {
            "scale": {"0.0": [0, 0, 0], "0.35": [.35, .3, .35], "0.6": [.3, .55, .3], "0.95": [.8, 1.12, .8], "1.15": [1.15, .94, 1.15], "1.4": [1, 1, 1]},
            "rotation": {"0.0": [0, 0, 0], "0.6": [0, 0, 9], "0.8": [0, 0, -9], "1.0": [0, 0, 5], "1.4": [0, 0, 0]}}}}
    anim["animation.regeneracion.parte"] = {"loop": True, "bones": {"parte": {"rotation": [0, "query.is_on_ground ? 0.0 : query.life_time * 500.0", "query.is_on_ground ? 0.0 : query.life_time * 760.0"]}}}
    esc(RP / "animations/regeneracion.animation.json", {"format_version": "1.8.0", "animations": anim})
    formas = {"arrays": {"geometries": {"Array.formas": [f"Geometry.{x}" for x in ("brazo", "pierna", "cabeza", "trozo")]}}, "geometry": f"Array.formas[query.property('{NS}tipo')]", "materials": [{"*": "Material.default"}]}
    def capa(hueso, n=0):
        c = json.loads(json.dumps(formas)); c["part_visibility"] = [{"*": False}, {hueso: True}]; c["textures"] = ["Texture.default"]
        if n:
            c["arrays"]["textures"] = {"Array.tonos": [f"Texture.{hueso}{i}" for i in range(n)]}
            c["textures"] = [f"Array.tonos[query.property('{NS}{'piel' if hueso == 'piel' else 'color'}')]"]
        return c
    esc(RP / "render_controllers/regeneracion.render_controllers.json", {"format_version": "1.8.0", "render_controllers": {
        "controller.render.regeneracion.fijo": capa("fijo"), "controller.render.regeneracion.piel": capa("piel", 6), "controller.render.regeneracion.tinte": capa("tinte", 16)}})
    esc(RP / "entity/parte.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {"identifier": NS + "parte", "materials": {"default": "entity"},
        "textures": {"default": "textures/entity/regeneracion/fijo", **{f"piel{i}": f"textures/entity/regeneracion/piel{i}" for i in range(6)}, **{f"tinte{i}": f"textures/entity/regeneracion/tinte{i}" for i in range(16)}},
        "geometry": {x: f"geometry.regeneracion.{x}" for x in ("brazo", "pierna", "cabeza", "trozo")}, "animations": {"girar": "animation.regeneracion.parte"}, "scripts": {"animate": ["girar"]},
        "render_controllers": [f"controller.render.regeneracion.{x}" for x in ("piel", "tinte", "fijo")]}}})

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
    t = np.zeros((32, 32, 3), np.uint8); t[:16, :16] = liso((140, 18, 26), 16, 16); t[3:6, 4:9] = (176, 44, 46); t[10:13, 8:13] = (98, 8, 18)
    t[:8, 16:24] = liso((230, 220, 194), 6, 8); t[16:, :16] = liso((58, 54, 56), 6, 16); t[:8, 24:] = (34, 30, 34)
    Image.fromarray(t).save(ENT / "fijo.png")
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
    son = {"arrancar": .9 * rasga(.55, 9) * np.exp(-T(.55) * 3) + humedo(.55, 16, 260) + 1.2 * fil(rui(.55), 220, "low") * np.exp(-T(.55) * 9),
           "crecer": humedo(1.3, 34, 190) * np.linspace(.3, 1, int(1.3 * SR)) + .4 * np.sin(2 * np.pi * (70 * T(1.3) + 45 * T(1.3) ** 2)) * np.sin(np.pi * T(1.3) / 1.3),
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
