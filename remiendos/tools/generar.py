"""Genera los JSON, texturas y sonidos de Remiendos y empaqueta dist/. Requiere pillow, numpy, scipy y ffmpeg.
OJO: sobrescribe lo que hayas editado a mano. Para solo empaquetar: python3 tools/generar.py empaquetar"""
import json, subprocess, sys, zipfile
from pathlib import Path

R = Path(__file__).resolve().parent.parent
BP, RP, NS, V = R / "BP", R / "RP", "remiendos:", [0, 1, 0]
U = "b2d64c10-7e3f-4a58-9d21-5c0e8f7a1b0"


def esc(ruta, d):
    ruta.parent.mkdir(parents=True, exist_ok=True); ruta.write_text(json.dumps(d, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def generar():
    import numpy as np
    from PIL import Image, ImageDraw
    from scipy.signal import butter, sosfilt
    rng = np.random.default_rng(4)
    cab = lambda n, d, u: {"name": n, "description": d, "uuid": U + u, "version": V, "min_engine_version": MOTOR}
    esc(BP / "manifest.json", {"format_version": 2, "header": cab("Remiendos (comportamiento)", "Un inmortal cosido con parches. Contiene sangre.", "1"),
        "modules": [{"type": "data", "uuid": U + "2", "version": V}, {"type": "script", "language": "javascript", "uuid": U + "3", "version": V, "entry": "scripts/main.js"}],
        "dependencies": [{"uuid": U + "4", "version": V}, {"module_name": "@minecraft/server", "version": API}]})
    esc(RP / "manifest.json", {"format_version": 2, "header": cab("Remiendos (recursos)", "Modelos, animaciones, partículas y sonidos", "4"), "modules": [{"type": "resources", "uuid": U + "5", "version": V}]})
    esc(BP / "items/aguja.json", {"format_version": "1.21.60", "minecraft:item": {"description": {"identifier": NS + "aguja", "menu_category": {"category": "equipment"}}, "components": {
        "minecraft:display_name": {"value": "Aguja de Remiendos"}, "minecraft:icon": NS + "aguja", "minecraft:max_stack_size": 1, "minecraft:allow_off_hand": False,
        "minecraft:can_destroy_in_creative": False, "minecraft:interact_button": "Coser", "minecraft:hand_equipped": True}}})
    esc(RP / "textures/item_texture.json", {"resource_pack_name": "remiendos", "texture_name": "atlas.items", "texture_data": {NS + "aguja": {"textures": "textures/items/remiendos_aguja"}}})
    esc(BP / "entities/parte.json", {"format_version": "1.21.60", "minecraft:entity": {"description": {"identifier": NS + "parte", "is_spawnable": False, "is_summonable": True,
        "properties": {NS + "tipo": {"type": "int", "range": [0, 3], "default": 0, "client_sync": True}}}, "components": {
        "minecraft:type_family": {"family": ["inanimate", "remiendos"]}, "minecraft:collision_box": {"width": 0.3, "height": 0.3}, "minecraft:health": {"value": 1, "max": 1},
        "minecraft:damage_sensor": {"triggers": [{"cause": "all", "deals_damage": "no"}]}, "minecraft:physics": {}, "minecraft:fire_immune": {},
        "minecraft:pushable": {"is_pushable": False, "is_pushable_by_piston": True}, "minecraft:transient": {}}}})

    # Modelos: brazo, pierna, cabeza y trozo, acostados en el suelo
    def geo(n, cubos):
        return {"description": {"identifier": f"geometry.remiendos.{n}", "texture_width": 64, "texture_height": 64, "visible_bounds_width": 2, "visible_bounds_height": 2, "visible_bounds_offset": [0, 0.5, 0]},
                "bones": [{"name": "raiz", "pivot": [0, 2, 0]}, {"name": "parte", "parent": "raiz", "pivot": [0, 2, 0], "cubes": cubos}]}
    c = lambda o, s, u: {"origin": o, "size": s, "uv": u}
    hueso = lambda x: c([x, 1.2, -.8], [2, 1.6, 1.6], [48, 0])
    esc(RP / "models/entity/remiendos.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [
        geo("brazo", [c([-6, 0, -2], [12, 4, 4], [0, 0]), hueso(6)]), geo("pierna", [c([-6, 0, -2], [8, 4, 4], [0, 8]), c([2, -.2, -2.2], [4, 4.4, 4.4], [24, 8]), hueso(-8)]),
        geo("cabeza", [c([-4, 0, -4], [8, 8, 8], [0, 32]), c([-.8, -1.6, -.8], [1.6, 2, 1.6], [48, 0])]), geo("trozo", [c([-2, 0, -1.5], [4, 3, 3], [40, 20]), c([0, 1, -1], [3, 2, 2], [40, 28])])]})

    # Animaciones: cada parte del jugador se encoge a cero y luego rebrota
    anim = {}
    for parte, h in {"brazo_d": "rightArm", "brazo_i": "leftArm", "pierna_d": "rightLeg", "pierna_i": "leftLeg", "cabeza": "head"}.items():
        anim[f"animation.remiendos.{parte}.falta"] = {"loop": True, "animation_length": 1.0, "bones": {h: {"scale": 0.0}}}
        anim[f"animation.remiendos.{parte}.crece"] = {"animation_length": 1.4, "bones": {h: {
            "scale": {"0.0": [0, 0, 0], "0.35": [.35, .3, .35], "0.6": [.3, .55, .3], "0.95": [.8, 1.12, .8], "1.15": [1.15, .94, 1.15], "1.4": [1, 1, 1]},
            "rotation": {"0.0": [0, 0, 0], "0.6": [0, 0, 9], "0.8": [0, 0, -9], "1.0": [0, 0, 5], "1.4": [0, 0, 0]}}}}
    anim["animation.remiendos.parte"] = {"loop": True, "bones": {"parte": {"rotation": [0, "query.is_on_ground ? 0.0 : query.life_time * 500.0", "query.is_on_ground ? 0.0 : query.life_time * 760.0"]}}}
    esc(RP / "animations/remiendos.animation.json", {"format_version": "1.8.0", "animations": anim})
    esc(RP / "render_controllers/remiendos.render_controllers.json", {"format_version": "1.8.0", "render_controllers": {"controller.render.remiendos.parte": {
        "arrays": {"geometries": {"Array.formas": [f"Geometry.{g}" for g in ("brazo", "pierna", "cabeza", "trozo")]}},
        "geometry": f"Array.formas[query.property('{NS}tipo')]", "materials": [{"*": "Material.default"}], "textures": ["Texture.default"]}}})
    esc(RP / "entity/parte.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {"identifier": NS + "parte", "materials": {"default": "entity_alphatest"},
        "textures": {"default": "textures/entity/remiendos_parte"}, "geometry": {g: f"geometry.remiendos.{g}" for g in ("brazo", "pierna", "cabeza", "trozo")},
        "animations": {"girar": "animation.remiendos.parte"}, "scripts": {"animate": ["girar"]}, "render_controllers": ["controller.render.remiendos.parte"]}}})

    # Partículas
    def part(n, comp, color, mat="particles_alpha"):
        esc(RP / f"particles/{n}.particle.json", {"format_version": "1.10.0", "particle_effect": {"description": {"identifier": NS + n, "basic_render_parameters": {"material": mat, "texture": "textures/particle/remiendos"}},
            "components": {"minecraft:emitter_lifetime_once": {"active_time": .1}, "minecraft:particle_appearance_tinting": {"color": color}, "minecraft:particle_appearance_lighting": {}, **comp}}})
    uv = lambda x: {"texture_width": 32, "texture_height": 8, "uv": [x, 0], "uv_size": [8, 8]}
    def salpica(n, cant, tam, grav, vel, u, color, vida="math.random(0.7, 1.3)"):
        part(n, {"minecraft:emitter_rate_instant": {"num_particles": cant}, "minecraft:emitter_shape_sphere": {"radius": .08, "direction": "outwards"},
            "minecraft:particle_lifetime_expression": {"max_lifetime": vida}, "minecraft:particle_initial_speed": vel,
            "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, grav, 0], "linear_drag_coefficient": .8},
            "minecraft:particle_motion_collision": {"collision_drag": 12, "coefficient_of_restitution": .05, "collision_radius": .03},
            "minecraft:particle_appearance_billboard": {"size": [tam, tam], "facing_camera_mode": "lookat_xyz", "uv": uv(u)}}, color)
    salpica("gota", 7, "math.random(0.035, 0.085)", -11, "math.random(1.5, 4.0)", 0, ["math.random(0.5, 0.72)", .03, .05, 1])
    salpica("algodon", 5, "math.random(0.06, 0.13)", -1.6, "math.random(0.8, 2.0)", 16, [.96, .93, .85, 1], "math.random(1.2, 2.2)")
    salpica("hilo", 9, "math.random(0.05, 0.09)", .8, "math.random(0.5, 1.4)", 24, [.93, .76, .3, 1])
    part("mancha", {"minecraft:emitter_rate_instant": {"num_particles": 3}, "minecraft:emitter_shape_disc": {"radius": .55, "plane_normal": "y", "direction": "outwards"},
        "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(7.0, 11.0)"}, "minecraft:particle_initial_speed": 0,
        "minecraft:particle_appearance_billboard": {"size": ["0.14 + variable.particle_random_1 * 0.24"] * 2, "facing_camera_mode": "emitter_transform_xz", "uv": uv(8)}},
        [.42, .02, .04, "variable.particle_age > variable.particle_lifetime - 1.5 ? (variable.particle_lifetime - variable.particle_age) / 1.5 : 1.0"], "particles_blend")

    # Texturas: arpillera mostaza y musgo, puntadas color hueso y cortes rojos
    def tela(w, h, base):
        a = np.ones((h, w, 3)) * base; y, x = np.mgrid[0:h, 0:w]
        return a + ((x + y) % 2 * 9 - 4)[..., None] + rng.normal(0, 5, (h, w, 1))
    MOS, MUS, HUE, ROJ, OSC = (188, 142, 58), (92, 108, 66), (232, 222, 190), (150, 22, 30), (58, 46, 40)
    K = 4; t = np.zeros((64 * K, 64 * K, 4))
    def zona(u, v, w, h, base, puntadas=True):
        x0, y0, x1, y1 = [int(q * K) for q in (u, v, u + w, v + h)]
        t[y0:y1, x0:x1, :3] = tela(x1 - x0, y1 - y0, base); t[y0:y1, x0:x1, 3] = 255
        if puntadas and w >= 4:
            p = x0 + (x1 - x0) // 3
            t[y0:y1, p:, :3][:, :x1 - p] = tela(x1 - p, y1 - y0, MUS if base == MOS else MOS)
            for q in range(y0 + 1, y1 - 1, 5): t[q:q + 2, p - 3:p + 4, :3] = HUE
    corte = lambda u, v, w, h: (zona(u, v, w, h, ROJ, False), zona(u + w * .3, v + h * .3, w * .4, h * .4, HUE, False))
    def caja(u, v, w, h, d, base):
        for q in ((u + d, v, w, d), (u + d + w, v, w, d), (u + d, v + d, w, h), (u + 2 * d + w, v + d, w, h)): zona(*q, base)
        zona(u, v + d, d, h, base, False); zona(u + d + w, v + d, d, h, base, False)
    caja(0, 0, 12, 4, 4, MOS); corte(0, 4, 4, 4); corte(16, 4, 4, 4)
    caja(0, 8, 8, 4, 4, MUS); caja(24, 8, 4, 4, 4, OSC); corte(12, 12, 4, 4); corte(0, 12, 4, 4)
    caja(0, 32, 8, 8, 8, MOS); corte(16, 32, 8, 8); zona(48, 0, 12, 6, HUE, False); zona(40, 20, 16, 8, ROJ, False); zona(40, 28, 12, 6, (186, 70, 66), False)
    im = Image.fromarray(np.clip(t, 0, 255).astype(np.uint8), "RGBA"); d = ImageDraw.Draw(im)
    X, Y = 8 * K, 40 * K  # cara: botón, cruz de hilo y boca cosida
    d.ellipse([X + 5, Y + 9, X + 13, Y + 17], fill=(48, 92, 104), outline=OSC); [d.point((X + 8 + a, Y + 12 + b), fill=HUE) for a in (0, 2) for b in (0, 2)]
    d.line([X + 19, Y + 9, X + 26, Y + 16], fill=OSC, width=2); d.line([X + 26, Y + 9, X + 19, Y + 16], fill=OSC, width=2)
    d.line([X + 6, Y + 24, X + 26, Y + 22], fill=OSC); [d.line([q, Y + 20, q, Y + 26], fill=HUE) for q in range(X + 8, X + 26, 4)]
    f = RP / "textures/entity/remiendos_parte.png"; f.parent.mkdir(parents=True, exist_ok=True); im.save(f)
    p = Image.new("RGBA", (32, 8)); d = ImageDraw.Draw(p); W = (255,) * 3 + (255,)
    d.rectangle([1, 1, 6, 6], fill=W); d.polygon([(9, 3), (11, 1), (14, 1), (15, 4), (13, 7), (10, 6)], fill=W); d.ellipse([16, 1, 22, 7], fill=W); d.line([(24, 6), (27, 2), (31, 4)], fill=W)
    (RP / "textures/particle").mkdir(parents=True, exist_ok=True); p.save(RP / "textures/particle/remiendos.png")
    a = Image.new("RGBA", (16, 16)); d = ImageDraw.Draw(a)
    d.line([(2, 13), (12, 3)], fill=(196, 200, 206, 255), width=2); d.point([(1, 14), (2, 14)], fill=(110, 112, 120, 255)); d.rectangle([11, 2, 13, 4], outline=(120, 124, 132, 255))
    d.line([(13, 3), (15, 6), (12, 9), (14, 12), (10, 14), (7, 12)], fill=MOS + (255,)); (RP / "textures/items").mkdir(parents=True, exist_ok=True); a.save(RP / "textures/items/remiendos_aguja.png")
    icono = Image.new("RGBA", (128, 128), MUS + (255,)); icono.paste(im.crop((X, Y, X + 32, Y + 32)).resize((96, 96), 0), (16, 16)); icono.save(BP / "pack_icon.png"); icono.save(RP / "pack_icon.png")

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
           "coser": sum((np.roll(np.pad(rasga(.2, 3) * np.exp(-T(.2) * 9), (0, int(.9 * SR) - int(.2 * SR))), int(k * .22 * SR)) for k in range(4)))}
    (RP / "sounds/remiendos").mkdir(parents=True, exist_ok=True)
    for n, s in son.items():
        s = np.tanh(s / np.abs(s).max() * 1.6); s *= .85 / np.abs(s).max(); s[-400:] *= np.linspace(1, 0, 400)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", str(RP / f"sounds/remiendos/{n}.ogg")], input=(s * 32767).astype("<i2").tobytes(), check=True)
    esc(RP / "sounds/sound_definitions.json", {"format_version": "1.14.0", "sound_definitions": {f"remiendos.{n}": {"category": "player", "sounds": [f"sounds/remiendos/{n}"]} for n in son}})


def empaquetar():
    (R / "dist").mkdir(exist_ok=True)
    with zipfile.ZipFile(R / "dist/Remiendos.mcaddon", "w", zipfile.ZIP_DEFLATED) as z:
        for b in ("BP", "RP"):
            for f in sorted((R / b).rglob("*")):
                if f.is_file():
                    if f.suffix == ".json": json.loads(f.read_text(encoding="utf-8"))
                    z.write(f, f"Remiendos_{b}/{f.relative_to(R / b).as_posix()}")
    print("Listo: dist/Remiendos.mcaddon")


API, MOTOR = "2.6.0", [1, 26, 10]
if __name__ == "__main__":
    if "empaquetar" not in sys.argv: generar()
    empaquetar()
