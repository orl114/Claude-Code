"""Genera los JSON y texturas de Dos Cielos y empaqueta dist/DosCielos.mcaddon.
Uso: python3 tools/generar.py   (requiere Pillow)"""
import json, math, random, zipfile
from pathlib import Path
from PIL import Image, ImageDraw

RAIZ = Path(__file__).resolve().parent.parent
BP, RP = RAIZ / "BP", RAIZ / "RP"
NS = "doscielos:"
VERSION = [0, 4, 0]
MOTOR = [1, 21, 100]
U = dict(bp="6f1b0c52-3a0e-4d0b-9c55-0f6c4b1f7a01", datos="6f1b0c52-3a0e-4d0b-9c55-0f6c4b1f7a02",
         script="6f1b0c52-3a0e-4d0b-9c55-0f6c4b1f7a03", rp="6f1b0c52-3a0e-4d0b-9c55-0f6c4b1f7a04",
         rec="6f1b0c52-3a0e-4d0b-9c55-0f6c4b1f7a05")
random.seed(7)


def escribir(ruta, datos):
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps(datos, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def guardar(img, ruta):
    ruta.parent.mkdir(parents=True, exist_ok=True)
    img.save(ruta)


# ---------- Manifiestos ----------
def cabecera(nombre, desc, uuid):
    return {"name": nombre, "description": desc, "uuid": uuid, "version": VERSION, "min_engine_version": MOTOR}

escribir(BP / "manifest.json", {
    "format_version": 2,
    "header": cabecera("Dos Cielos (comportamiento)", "Parte 1: poderes del Portador y del Forjador", U["bp"]),
    "modules": [
        {"type": "data", "uuid": U["datos"], "version": VERSION},
        {"type": "script", "language": "javascript", "uuid": U["script"], "version": VERSION, "entry": "scripts/main.js"}],
    "dependencies": [{"uuid": U["rp"], "version": VERSION}, {"module_name": "@minecraft/server", "version": "2.1.0"}]})
escribir(RP / "manifest.json", {
    "format_version": 2,
    "header": cabecera("Dos Cielos (recursos)", "Modelos, texturas y partículas", U["rp"]),
    "modules": [{"type": "resources", "uuid": U["rec"], "version": VERSION}]})

# ---------- Ítems ----------
ITEMS = {"aros_cometa": "Aros del Cometa", "estela_cometa": "Estela del Cometa",
         "nucleo_imantado": "Núcleo Imantado", "impulso_magnetico": "Impulso Magnético"}
for id_, nombre in ITEMS.items():
    escribir(BP / f"items/{id_}.json", {
        "format_version": "1.21.60",
        "minecraft:item": {
            "description": {"identifier": NS + id_, "menu_category": {"category": "equipment"}},
            "components": {
                "minecraft:display_name": {"value": nombre},
                "minecraft:icon": NS + id_,
                "minecraft:max_stack_size": 1,
                "minecraft:allow_off_hand": False,
                "minecraft:can_destroy_in_creative": False,
                "minecraft:interact_button": "Usar poder",
                "minecraft:glint": id_ in ("aros_cometa", "nucleo_imantado")}}})
escribir(RP / "textures/item_texture.json", {
    "resource_pack_name": "dos_cielos", "texture_name": "atlas.items",
    "texture_data": {NS + i: {"textures": f"textures/items/{i}"} for i in ITEMS}})

# ---------- Entidades (servidor) ----------
def entidad(id_, props=None):
    desc = {"identifier": NS + id_, "is_spawnable": False, "is_summonable": True}
    if props:
        desc["properties"] = {NS + k: v for k, v in props.items()}
    escribir(BP / f"entities/{id_}.json", {
        "format_version": "1.21.60",
        "minecraft:entity": {"description": desc, "components": {
            "minecraft:type_family": {"family": ["doscielos_visual", "inanimate"]},
            "minecraft:collision_box": {"width": 0, "height": 0},
            "minecraft:health": {"value": 1, "max": 1},
            "minecraft:damage_sensor": {"triggers": [{"cause": "all", "deals_damage": "no"}]},
            "minecraft:physics": {"has_gravity": False, "has_collision": False},
            "minecraft:pushable": {"is_pushable": False, "is_pushable_by_piston": False},
            "minecraft:fire_immune": {},
            "minecraft:breathable": {"breathes_water": True, "breathes_air": True},
            "minecraft:transient": {}}}})

booleano = {"type": "bool", "default": False, "client_sync": True}
entidad("orbita_aros", {"aros": {"type": "int", "range": [0, 7], "default": 7, "client_sync": True},
                        "activo": booleano, "cargado": booleano})
entidad("orbita_metal", {"activo": booleano})
entidad("aro", {"cargado": booleano})
entidad("chatarra")
entidad("escena_aro", {"cargado": booleano, "gira": booleano, "inestable": booleano,
                       "tam": {"type": "float", "range": [0.0, 3.0], "default": 0.12, "client_sync": True}})
entidad("escena_roca")
entidad("escena_fragmento")
entidad("escena_soporte")
entidad("escena_planeta", {"lejos": booleano, "oculto": booleano, "agrietado": booleano})

# ---------- Modelos ----------
def cubo(origen, tam, uv, pivote=None, rot=None, inflar=None):
    c = {"origin": origen, "size": tam, "uv": uv}
    if rot:
        c["pivot"], c["rotation"] = pivote, rot
    if inflar:
        c["inflate"] = inflar
    return c

def aro_hexagonal(cx, cy, cz, radio, grosor=1):
    """Seis barras de cristal y tres puntas; el aro mira hacia Z."""
    apotema = radio * math.cos(math.pi / 6)
    centro, cubos = [cx, cy, cz], []
    for k in range(6):
        cubos.append(cubo([round(cx - radio / 2, 3), round(cy + apotema - grosor / 2, 3), cz - grosor / 2],
                          [radio, grosor, grosor], [0, (k % 3) * 4], centro, [0, 0, 60 * k]))
    for k in range(3):
        cubos.append(cubo([cx - 0.5, round(cy + apotema, 3), cz - 0.5], [1, 2, 1], [24, 0], centro, [0, 0, 120 * k]))
    return cubos

def geometria(nombre, huesos, tam=32, caja=(4, 4, [0, 1, 0])):
    escribir(RP / f"models/entity/{nombre}.geo.json", {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {"identifier": f"geometry.doscielos.{nombre}", "texture_width": tam, "texture_height": tam,
                            "visible_bounds_width": caja[0], "visible_bounds_height": caja[1], "visible_bounds_offset": caja[2]},
            "bones": huesos}]})

ALTURA, ORBITA = 15, 20
huesos = [{"name": "raiz", "pivot": [0, 0, 0]}, {"name": "giro", "parent": "raiz", "pivot": [0, ALTURA, 0]}]
for i in range(7):
    y = ALTURA + (3 if i % 2 else -3)
    huesos.append({"name": f"brazo{i+1}", "parent": "giro", "pivot": [0, ALTURA, 0], "rotation": [0, round(i * 360 / 7, 3), 0]})
    huesos.append({"name": f"aro{i+1}", "parent": f"brazo{i+1}", "pivot": [0, y, -ORBITA], "cubes": aro_hexagonal(0, y, -ORBITA, 4)})
geometria("orbita_aros", huesos, caja=(6, 4, [0, 1, 0]))
geometria("aro", [{"name": "raiz", "pivot": [0, 0, 0]},
                  {"name": "aro", "parent": "raiz", "pivot": [0, 0, 0], "cubes": aro_hexagonal(0, 0, 0, 7, 2)}], caja=(3, 3, [0, 0, 0]))

def trozo(x, y, z, forma):
    c = [x, y, z]
    if forma == 0:    # placa doblada
        return [cubo([x-3, y-3, z-.5], [6, 6, 1], [0, 0]), cubo([x-3, y+2, z-.5], [6, 3, 1], [0, 8], [x, y+2.5, z], [40, 0, 0])]
    if forma == 1:    # viga en H
        return [cubo([x-1, y-4, z-2], [2, 1, 4], [16, 0]), cubo([x-.5, y-3, z-.5], [1, 6, 1], [16, 8]), cubo([x-1, y+3, z-2], [2, 1, 4], [16, 0])]
    return [cubo([x-2, y-2, z-2], [4, 4, 4], [0, 16], c, [25, 30, 15]),  # núcleo de cobre
            cubo([x-1, y-3, z-1], [2, 6, 2], [20, 16], c, [25, 30, 15])]

huesos = [{"name": "raiz", "pivot": [0, 0, 0]}, {"name": "giro", "parent": "raiz", "pivot": [0, ALTURA, 0]}]
for i in range(6):
    y = ALTURA + [-6, 5, 0, 8, -3, 3][i]
    huesos.append({"name": f"brazo{i+1}", "parent": "giro", "pivot": [0, ALTURA, 0], "rotation": [0, i * 60, 0]})
    huesos.append({"name": f"pieza{i+1}", "parent": f"brazo{i+1}", "pivot": [0, y, -21], "cubes": trozo(0, y, -21, i % 3)})
geometria("orbita_metal", huesos, caja=(6, 4, [0, 1, 0]))
geometria("chatarra", [{"name": "raiz", "pivot": [0, 0, 0]},
                       {"name": "bloque", "parent": "raiz", "pivot": [0, 0, 0], "cubes":
                        trozo(0, 0, 0, 2) + trozo(3, 2, 1, 0) + trozo(-3, -1, 0, 1)}], caja=(3, 3, [0, 0, 0]))

# ---------- Modelos de la escena ----------
def cubo_uv(origen, tam, u, v, lado, pivote=None, rot=None):
    """Cubo grande con UV por cara, para que la textura no se salga de la imagen."""
    c = {"origin": origen, "size": tam,
         "uv": {cara: {"uv": [u, v], "uv_size": [lado, lado]} for cara in ("north", "south", "east", "west", "up", "down")}}
    if rot:
        c["pivot"], c["rotation"] = pivote, rot
    return c

# Aro gigante acostado: 3.5 bloques de radio
R_ARO, G_ARO = 56, 7
ap = R_ARO * math.cos(math.pi / 6)
cubos = [cubo_uv([-R_ARO / 2, -G_ARO / 2, round(ap - G_ARO / 2, 3)], [R_ARO, G_ARO, G_ARO], (k % 2) * 16, 0, 12, [0, 0, 0], [0, 60 * k, 0]) for k in range(6)]
cubos += [cubo_uv([-4, -4, round(ap + 3, 3)], [8, 8, 18], 8, 16, 8, [0, 0, 0], [0, 120 * k, 0]) for k in range(3)]
geometria("escena_aro", [{"name": "raiz", "pivot": [0, 0, 0]}, {"name": "aro", "parent": "raiz", "pivot": [0, 0, 0], "cubes": cubos}],
          caja=(24, 24, [0, 0, 0]))
geometria("escena_roca", [{"name": "raiz", "pivot": [0, 0, 0]}, {"name": "bloque", "parent": "raiz", "pivot": [0, 0, 0], "cubes": [
    cubo_uv([-12, -9, -10], [24, 18, 20], 4, 4, 24), cubo_uv([-7, 4, -7], [16, 12, 14], 30, 20, 20, [0, 8, 0], [12, 30, 8]),
    cubo_uv([-6, -18, -5], [11, 14, 11], 10, 34, 20, [0, -10, 0], [-10, 20, 14])]}], tam=96, caja=(5, 5, [0, 0, 0]))

geometria("escena_fragmento", [{"name": "raiz", "pivot": [0, 0, 0]}, {"name": "bloque", "parent": "raiz", "pivot": [0, 0, 0], "cubes": [
    cubo_uv([-34, -8, -8], [40, 16, 16], 0, 0, 14), cubo_uv([4, -7, -7], [28, 14, 14], 14, 14, 14, [4, 0, 0], [0, 18, 12])]}], caja=(8, 8, [0, 0, 0]))
geometria("escena_soporte", [{"name": "raiz", "pivot": [0, 0, 0]}, {"name": "bloque", "parent": "raiz", "pivot": [0, 0, 0], "cubes": [
    cubo_uv([-5, -26, -5], [10, 52, 10], 0, 0, 14), cubo_uv([-14, 22, -8], [28, 6, 16], 0, 16, 14),
    cubo_uv([-14, -28, -8], [28, 6, 16], 0, 16, 14), cubo_uv([-10, -8, -10], [20, 16, 20], 14, 16, 14, [0, 0, 0], [0, 45, 0])]}],
    caja=(6, 6, [0, 0, 0]))

# Planeta por capas (radio 12 bloques) con una media luna de cristales rotos alrededor
CELDA, N = 24, 8
cubos = []
for j in range(-N, N):
    filas = {}
    for k in range(-N, N):
        q = N * N - (j + .5) ** 2 - (k + .5) ** 2
        if q > 0:
            filas.setdefault(max(1, round(math.sqrt(q))), []).append(k)
    for ancho, ks in filas.items():
        tramos = []
        for k in ks:
            if tramos and tramos[-1][1] == k:
                tramos[-1][1] = k + 1
            else:
                tramos.append([k, k + 1])
        for a, b in tramos:
            cubos.append(cubo_uv([-ancho * CELDA, j * CELDA, a * CELDA], [2 * ancho * CELDA, CELDA, (b - a) * CELDA],
                                 random.randrange(0, 40), random.randrange(0, 40), 24))
luna = []
for k in range(17):
    alto = random.choice([14, 22, 34])
    luna.append(cubo_uv([-22, -alto / 2, 17 * 16], [44, alto, 26], random.randrange(0, 12), 64 + random.randrange(0, 12), 16,
                        [0, 0, 0], [0, k * 15, 0]))
geometria("escena_planeta", [{"name": "raiz", "pivot": [0, 0, 0]}, {"name": "esfera", "parent": "raiz", "pivot": [0, 0, 0], "cubes": cubos},
    {"name": "inclinacion", "parent": "raiz", "pivot": [0, 0, 0], "rotation": [18, 0, 14]},
    {"name": "luna", "parent": "inclinacion", "pivot": [0, 0, 0], "cubes": luna}], tam=96, caja=(90, 90, [0, 0, 0]))

# ---------- Animaciones ----------
def animacion(nombre, huesos):
    return {f"animation.doscielos.{nombre}": {"loop": True, "bones": huesos}}

suave = "1.0 + variable.abre * 0.7"
h_aros = {"giro": {"rotation": [0, "query.life_time * 90.0 + variable.vuelta", 0], "scale": [suave, 1, suave]}}
h_metal = {"giro": {"rotation": [0, "query.life_time * -60.0 - variable.vuelta", 0], "scale": [suave, 1, suave]}}
for i in range(7):
    h_aros[f"aro{i+1}"] = {"rotation": [0, f"math.sin(query.life_time * 120.0 + {i*51}) * 25.0", f"query.life_time * {70 + i*9}.0"],
                           "position": [0, f"math.sin(query.life_time * 100.0 + {i*51}) * 1.5", 0]}
for i in range(6):
    h_metal[f"pieza{i+1}"] = {"rotation": [f"query.life_time * {35 + i*8}.0", f"query.life_time * {50 - i*6}.0", 0],
                              "position": [0, f"math.sin(query.life_time * 80.0 + {i*60}) * 2.0", 0]}
escribir(RP / "animations/doscielos.animation.json", {"format_version": "1.8.0", "animations": {
    **animacion("orbita_aros", h_aros), **animacion("orbita_metal", h_metal),
    **animacion("escena_aro", {"aro": {"rotation": ["variable.vuelo * math.sin(variable.giro * 0.6) * 75.0 + variable.fallo * math.sin(query.life_time * 1900.0) * 5.0",
                                                    "variable.vuelo * variable.giro",
                                                    "variable.vuelo * math.cos(variable.giro * 0.45) * 40.0 + variable.fallo * math.sin(query.life_time * 2300.0) * 5.0"],
                                       "scale": "variable.tam"}}),
    **animacion("escena_soporte", {"bloque": {"rotation": ["math.max(0.0, 1.4 - query.life_time) * 160.0", "query.life_time * 20.0", 0]}}),
    **animacion("escena_roca", {"bloque": {"rotation": ["query.life_time * 14.0", "query.life_time * 22.0", 0]}}),
    **animacion("escena_fragmento", {"bloque": {"rotation": ["query.life_time * 190.0", "query.life_time * 130.0", "query.life_time * 80.0"]}}),
    **animacion("escena_planeta", {"raiz": {"scale": "variable.tam"}, "esfera": {"rotation": [0, "query.life_time * 4.0", 0]},
                                   "luna": {"rotation": [0, "query.life_time * -9.0", 0]}}),
    **animacion("aro", {"aro": {"rotation": ["query.life_time * 260.0", "query.life_time * 140.0", "query.life_time * 720.0"]}}),
    **animacion("chatarra", {"bloque": {"rotation": ["query.life_time * 300.0", "query.life_time * 210.0", 0]}})}})

# ---------- Render ----------
def control(nombre, texturas, elegir, partes=None):
    c = {"geometry": "Geometry.default", "materials": [{"*": "Material.default"}], "textures": [elegir]}
    if len(texturas) > 1:
        c["arrays"] = {"textures": {"Array.piel": [f"Texture.{t}" for t in texturas]}}
    if partes:
        c["part_visibility"] = [{"*": True}] + partes
    return {f"controller.render.doscielos.{nombre}": c}

elige = f"Array.piel[query.property('{NS}cargado')]"
escribir(RP / "render_controllers/doscielos.render_controllers.json", {"format_version": "1.8.0", "render_controllers": {
    **control("orbita_aros", ["default", "cargado"], elige,
              [{f"aro{i+1}": f"query.property('{NS}aros') > {i}"} for i in range(7)]),
    **control("aro", ["default", "cargado"], elige),
    **control("planeta", ["default", "roto"], f"Array.piel[query.property('{NS}agrietado')]"),
    **control("metal", ["default"], "Texture.default")}})

def cliente(id_, render, texturas, material, orbita=False, guion=None):
    desc = {"identifier": NS + id_, "materials": {"default": material},
            "textures": {k: f"textures/entity/{v}" for k, v in texturas.items()},
            "geometry": {"default": f"geometry.doscielos.{id_}"},
            "animations": {"mover": f"animation.doscielos.{id_}"},
            "scripts": {"animate": ["mover"]},
            "render_controllers": [f"controller.render.doscielos.{render}"]}
    if orbita:
        activo = f"query.property('{NS}activo')"
        desc["scripts"]["initialize"] = ["variable.abre = 0.0;", "variable.vuelta = 0.0;"]
        desc["scripts"]["pre_animation"] = [
            f"variable.abre = variable.abre + (({activo} ? 1.0 : 0.0) - variable.abre) * math.min(1.0, query.delta_time * 6.0);",
            "variable.vuelta = variable.vuelta + variable.abre * query.delta_time * 360.0;"]
    if guion:
        desc["scripts"].update(guion)
    escribir(RP / f"entity/{id_}.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": desc}})

cristal = {"default": "cristal", "cargado": "cristal_cargado"}
cliente("orbita_aros", "orbita_aros", cristal, "entity_emissive", True)
cliente("aro", "aro", cristal, "entity_emissive")
# Al llegar a su lugar el giro se apaga poco a poco hasta quedar plano y encajar en la flor.
cliente("escena_aro", "aro", cristal, "entity_emissive", guion={
    "initialize": ["variable.tam = 0.12;", "variable.vuelo = 1.0;", "variable.giro = 0.0;", "variable.fallo = 0.0;"],
    "pre_animation": [
        # Mientras más grande el aro, más lento y pesado gira
        "variable.giro = variable.giro + query.delta_time * 620.0 / (0.7 + variable.tam);",
        f"variable.fallo = variable.fallo + ((query.property('{NS}inestable') ? 1.0 : 0.0) - variable.fallo) * math.min(1.0, query.delta_time * 1.5);",
        f"variable.tam = variable.tam + (query.property('{NS}tam') - variable.tam) * math.min(1.0, query.delta_time * 9.0);",
        f"variable.vuelo = variable.vuelo + ((query.property('{NS}gira') ? 1.0 : 0.0) - variable.vuelo) * math.min(1.0, query.delta_time * 2.5);"]})
cliente("escena_fragmento", "metal", {"default": "cristal"}, "entity_emissive")
cliente("escena_roca", "metal", {"default": "planeta"}, "entity")
cliente("escena_soporte", "metal", {"default": "metal"}, "entity")
cliente("escena_planeta", "planeta", {"default": "planeta", "roto": "planeta_roto"}, "entity_emissive", guion={
    "initialize": ["variable.tam = 1.5;"],
    "pre_animation": [f"variable.tam = variable.tam + ((query.property('{NS}oculto') ? 0.0 : (query.property('{NS}lejos') ? 0.25 : 2.0)) - variable.tam)"
                      f" * math.min(1.0, query.delta_time * (query.property('{NS}oculto') ? 12.0 : 0.7));"]})
cliente("orbita_metal", "metal", {"default": "metal"}, "entity", True)
cliente("chatarra", "metal", {"default": "metal"}, "entity")

# ---------- Partículas ----------
def chispa(id_, inicio, fin):
    escribir(RP / f"particles/{id_}.particle.json", {"format_version": "1.10.0", "particle_effect": {
        "description": {"identifier": NS + id_, "basic_render_parameters": {
            "material": "particles_blend", "texture": "textures/particle/doscielos_chispa"}},
        "components": {
            "minecraft:emitter_rate_instant": {"num_particles": 3},
            "minecraft:emitter_lifetime_once": {"active_time": 0.1},
            "minecraft:emitter_shape_sphere": {"radius": 0.15, "direction": "outwards"},
            "minecraft:particle_lifetime_expression": {"max_lifetime": "math.random(0.35, 0.7)"},
            "minecraft:particle_initial_speed": 0.4,
            "minecraft:particle_motion_dynamic": {"linear_drag_coefficient": 2},
            "minecraft:particle_appearance_billboard": {
                "size": ["0.13 * (1.0 - variable.particle_age / variable.particle_lifetime)"] * 2,
                "facing_camera_mode": "lookat_xyz",
                "uv": {"texture_width": 8, "texture_height": 8, "uv": [0, 0], "uv_size": [8, 8]}},
            "minecraft:particle_appearance_tinting": {"color": {
                "gradient": {"0.0": inicio, "1.0": fin},
                "interpolant": "variable.particle_age / variable.particle_lifetime"}}}}})

chispa("chispa_cometa", "#FF9FFFF0", "#FF7A5CFF")
chispa("chispa_metal", "#FFFFD9A0", "#FFD0622A")

def nube(id_, colores, tam, vida, cantidad, radio, gravedad=0, velocidad=0.3):
    escribir(RP / f"particles/{id_}.particle.json", {"format_version": "1.10.0", "particle_effect": {
        "description": {"identifier": NS + id_, "basic_render_parameters": {
            "material": "particles_blend", "texture": "textures/particle/doscielos_chispa"}},
        "components": {
            "minecraft:emitter_rate_instant": {"num_particles": cantidad},
            "minecraft:emitter_lifetime_once": {"active_time": 0.1},
            "minecraft:emitter_shape_sphere": {"radius": radio, "direction": "outwards"},
            "minecraft:particle_lifetime_expression": {"max_lifetime": f"math.random({vida[0]}, {vida[1]})"},
            "minecraft:particle_initial_speed": velocidad,
            "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, gravedad, 0], "linear_drag_coefficient": 0.6},
            "minecraft:particle_appearance_billboard": {
                "size": tam, "facing_camera_mode": "lookat_xyz",
                "uv": {"texture_width": 8, "texture_height": 8, "uv": [0, 0], "uv_size": [8, 8]}},
            "minecraft:particle_appearance_tinting": {"color": {
                "gradient": {"0.0": colores[0], "0.4": colores[1], "1.0": colores[2]},
                "interpolant": "variable.particle_age / variable.particle_lifetime"}}}}})

nube("aurora_turquesa", ["#0040E0D0", "#5040E0D0", "#0040E0D0"], [1.6, 4.5], (2.0, 3.5), 3, 2.5, 0.4)
nube("aurora_violeta", ["#007A6EF0", "#507A6EF0", "#007A6EF0"], [1.6, 4.5], (2.0, 3.5), 3, 2.5, 0.4)
nube("polvo", ["#00B49A7A", "#80B49A7A", "#00B49A7A"], [0.5, 0.5], (1.5, 2.5), 4, 1.5, 1.2)
nube("lluvia_cristal", ["#FFC8FFF5", "#FF6EF0E2", "#007A6EF0"], [0.12, 0.2], (3.0, 4.5), 3, 2, -4)

# ---------- Texturas ----------
def ruido(paleta, alfa=255, tam=32):
    img = Image.new("RGBA", (tam, tam))
    for y in range(tam):
        for x in range(tam):
            img.putpixel((x, y), (*random.choice(paleta), alfa))
    return img

# En entity_emissive un alfa bajo significa más brillo propio.
guardar(ruido([(64, 224, 208), (110, 240, 226), (38, 184, 190), (122, 110, 240)], 50), RP / "textures/entity/cristal.png")
guardar(ruido([(255, 196, 92), (255, 226, 150), (255, 160, 60), (255, 206, 110)], 20), RP / "textures/entity/cristal_cargado.png")
metal = ruido([(140, 146, 152), (160, 166, 172), (118, 124, 132), (150, 128, 112)])
metal.paste(ruido([(196, 112, 74), (216, 134, 92), (170, 90, 60), (96, 160, 136)]).crop((0, 0, 32, 16)), (0, 16))
guardar(metal, RP / "textures/entity/metal.png")

# Planeta: corteza de musgo y ocre con vetas coral; abajo, los cristales de la media luna
plan = Image.new("RGBA", (96, 96), (0, 0, 0, 255))
manchas = [(random.randrange(64), random.randrange(64), random.choice([(74, 104, 78), (98, 126, 84), (172, 138, 82), (56, 82, 74), (140, 108, 70)])) for _ in range(70)]
for y in range(64):
    for x in range(64):
        c = min(manchas, key=lambda m: (m[0]-x)**2 + (m[1]-y)**2)[2]
        r = random.randint(-7, 7)
        plan.putpixel((x, y), (c[0]+r, c[1]+r, c[2]+r, 130))
for _ in range(9):
    x, y = random.randrange(64), random.randrange(64)
    for _ in range(26):
        plan.putpixel((x % 64, y % 64), (255, 128, 104, 10))
        x += random.choice([0, 1, 1]); y += random.choice([-1, 0, 1])
plan.paste(ruido([(236, 150, 170), (250, 196, 190), (206, 116, 150)], 40), (0, 64))
guardar(plan, RP / "textures/entity/planeta.png")
roto = plan.copy()
for _ in range(26):
    x, y = random.randrange(64), random.randrange(64)
    for _ in range(22):
        roto.putpixel((x % 64, y % 64), (255, 150, 118, 0))
        x += random.choice([-1, 0, 1]); y += random.choice([0, 1, 1])
guardar(roto, RP / "textures/entity/planeta_roto.png")

# Niebla durante el acercamiento
escribir(RP / "fogs/choque.fog.json", {"format_version": "1.16.100", "minecraft:fog_settings": {
    "description": {"identifier": NS + "choque"},
    "distance": {"air": {"fog_start": 0.65, "fog_end": 1.0, "fog_color": "#B0506A", "render_distance_type": "render"}}}})

p = Image.new("RGBA", (8, 8))
for y in range(8):
    for x in range(8):
        d = abs(x - 3.5) + abs(y - 3.5)
        p.putpixel((x, y), (255, 255, 255, max(0, min(255, int(290 - d * 62)))))
guardar(p, RP / "textures/particle/doscielos_chispa.png")

def icono():
    img = Image.new("RGBA", (16, 16))
    return img, ImageDraw.Draw(img)

T, TC, V, O = (64, 224, 208, 255), (170, 250, 240, 255), (122, 110, 240, 255), (24, 74, 92, 255)
G, GC, C, CC, N = (134, 140, 148, 255), (190, 196, 202, 255), (200, 116, 76, 255), (240, 168, 110, 255), (58, 50, 52, 255)
img, d = icono()  # dos hexágonos enlazados
for (x, y), color in (((5, 6), T), ((10, 9), V)):
    hexa = [(x-4, y), (x-2, y-4), (x+2, y-4), (x+4, y), (x+2, y+4), (x-2, y+4)]
    d.polygon(hexa, outline=color)
    d.point([hexa[1], hexa[4]], fill=TC)
guardar(img, RP / "textures/items/aros_cometa.png")
img, d = icono()  # cristal con cola
d.line([(1, 14), (8, 7)], fill=V, width=2); d.line([(1, 9), (6, 6)], fill=T); d.line([(6, 14), (9, 9)], fill=T)
d.polygon([(8, 7), (10, 2), (14, 1), (13, 5), (9, 8)], fill=T, outline=O); d.line([(10, 5), (13, 2)], fill=TC)
guardar(img, RP / "textures/items/estela_cometa.png")
img, d = icono()  # esfera de cobre sujeta por placas
d.ellipse([4, 4, 11, 11], fill=C, outline=N); d.rectangle([6, 5, 7, 6], fill=CC)
for c in ([1, 6, 3, 9], [12, 6, 14, 9], [6, 1, 9, 3], [6, 12, 9, 14]):
    d.rectangle(c, fill=G, outline=N)
guardar(img, RP / "textures/items/nucleo_imantado.png")
img, d = icono()  # placa con flechas ascendentes
d.rectangle([2, 11, 13, 14], fill=G, outline=N); d.line([(3, 12), (12, 12)], fill=GC)
for y, color in ((9, C), (5, CC)):
    d.line([(3, y), (7, y-4)], fill=color, width=2); d.line([(8, y-4), (12, y)], fill=color, width=2)
guardar(img, RP / "textures/items/impulso_magnetico.png")

portada = Image.new("RGBA", (128, 128), (22, 20, 44, 255))
d = ImageDraw.Draw(portada)
d.ellipse([-30, 50, 70, 150], fill=(46, 150, 150, 255)); d.ellipse([62, -26, 150, 62], fill=(196, 108, 72, 255))
for f, xy in (("aros_cometa", (14, 26)), ("nucleo_imantado", (66, 60))):
    ic = Image.open(RP / f"textures/items/{f}.png").resize((48, 48), Image.NEAREST)
    portada.alpha_composite(ic, xy)
for destino in (BP, RP):
    guardar(portada, destino / "pack_icon.png")

# ---------- Paquete ----------
dist = RAIZ / "dist"
dist.mkdir(exist_ok=True)
with zipfile.ZipFile(dist / "DosCielos.mcaddon", "w", zipfile.ZIP_DEFLATED) as z:
    for base, nombre in ((BP, "DosCielos_BP"), (RP, "DosCielos_RP")):
        for f in sorted(base.rglob("*")):
            if f.is_file():
                z.write(f, f"{nombre}/{f.relative_to(base)}")
print("Listo:", dist / "DosCielos.mcaddon")
