"""OJO: sobrescribe los JSON y texturas de BP y RP. Si los editaste a mano, usa empaquetar.py.
Genera los JSON y texturas de Dos Cielos y empaqueta dist/DosCielos.mcaddon.
Uso: python3 tools/generar.py   (requiere Pillow y numpy)"""
import json, math, random
from pathlib import Path
from PIL import Image, ImageDraw
import numpy as np
import arte

RAIZ = Path(__file__).resolve().parent.parent
BP, RP = RAIZ / "BP", RAIZ / "RP"
NS = "doscielos:"
VERSION = [0, 9, 0]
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
                       "tam": {"type": "float", "range": [0.0, 6.0], "default": 0.12, "client_sync": True}})
entidad("escena_roca")
entidad("escena_fragmento")
entidad("escena_meteoro")
entidad("nucleo")
entidad("escena_alba", {"tam": {"type": "float", "range": [0.0, 6.0], "default": 0.0, "client_sync": True}})
entidad("escena_soporte")
entidad("escena_planeta", {"lejos": booleano, "oculto": booleano, "agrietado": booleano, "escala": {"type": "float", "range": [0.0, 6.0], "default": 5.0, "client_sync": True},
                           "alto": {"type": "float", "range": [0.0, 400.0], "default": 126.0, "client_sync": True}})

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
            "description": {"identifier": f"geometry.doscielos.{nombre}", "texture_width": tam if isinstance(tam, int) else tam[0], "texture_height": tam if isinstance(tam, int) else tam[1],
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

def cubo_caras(origen, tam, caras, pivote=None, rot=None):
    """Cada cara recibe [u, v, ancho, alto]; la clave "*" sirve para las que falten."""
    c = {"origin": [round(q, 3) for q in origen], "size": [round(q, 3) for q in tam], "uv": {}}
    for cara in ("north", "south", "east", "west", "up", "down"):
        q = caras.get(cara, caras.get("*"))
        if q:
            c["uv"][cara] = {"uv": q[:2], "uv_size": q[2:]}
    if rot:
        c["pivot"], c["rotation"] = pivote, rot
    return c

# Aro gigante: barra tallada, riel interior, nudos en las esquinas y tres espolones. Atlas de 64x64 unidades.
R_ARO, G_ARO = 56, 7
ap = R_ARO * math.cos(math.pi / 6)
O = [0, 0, 0]
cubos = []
for k in range(6):
    v0 = (k % 3) * 8
    giro = [0, 60 * k, 0]
    cubos.append(cubo_caras([-R_ARO / 2, -G_ARO / 2, ap - G_ARO / 2], [R_ARO, G_ARO, G_ARO], {"*": [0, v0, 64, 8], "east": [0, 40, 8, 8], "west": [0, 40, 8, 8]}, O, giro))
    cubos.append(cubo_caras([-20, -1.5, ap - 9], [40, 3, 3], {"*": [0, 24, 64, 4]}, O, giro))
    cubos.append(cubo_caras([-9, -5, ap - 5], [18, 10, 10], {"*": [16, 32, 24, 14]}, O, giro))
    cubos.append(cubo_caras([-5.5, -5.5, R_ARO - 6.5], [11, 11, 11], {"*": [0, 48, 16, 16]}, O, [0, 60 * k + 30, 0]))
for k in range(3):
    cubos.append(cubo_caras([-4, -4, ap + 5], [8, 8, 9], {"*": [16, 48, 16, 16]}, O, [0, 120 * k, 0]))
    cubos.append(cubo_caras([-2.5, -2.5, ap + 14], [5, 5, 9], {"*": [32, 48, 16, 16]}, O, [0, 120 * k, 0]))
geometria("escena_aro", [{"name": "raiz", "pivot": O}, {"name": "aro", "parent": "raiz", "pivot": O, "cubes": cubos}],
          tam=64, caja=(44, 44, O))

geometria("escena_fragmento", [{"name": "raiz", "pivot": O}, {"name": "bloque", "parent": "raiz", "pivot": O, "cubes": [
    cubo_caras([-34, -8, -8], [40, 16, 16], {"*": [0, 0, 40, 8], "east": [0, 40, 8, 8], "west": [0, 40, 8, 8]}),
    cubo_caras([-6, -10, -10], [12, 20, 20], {"*": [0, 48, 16, 16]}, O, [20, 0, 10]),
    cubo_caras([4, -7, -7], [28, 14, 14], {"*": [16, 32, 24, 14]}, [4, 0, 0], [0, 18, 12])]}], tam=64, caja=(8, 8, O))

# Refuerzo de metal: viga con almas laterales, tapas de cobre y bobina
HIERRO, OSCURO, COBRE, BOBINA = [0, 0, 32, 64], [32, 0, 16, 64], [64, 0, 40, 24], [64, 32, 48, 12]
geometria("escena_soporte", [{"name": "raiz", "pivot": O}, {"name": "bloque", "parent": "raiz", "pivot": O, "cubes": [
    cubo_caras([-3, -24, -8], [6, 48, 16], {"*": HIERRO, "north": OSCURO, "south": OSCURO}),
    cubo_caras([-8, -24, -10], [16, 48, 3], {"*": OSCURO, "north": HIERRO, "south": HIERRO}),
    cubo_caras([-8, -24, 7], [16, 48, 3], {"*": OSCURO, "north": HIERRO, "south": HIERRO}),
    cubo_caras([-14, 23, -13], [28, 6, 26], {"*": [64, 24, 40, 8], "up": COBRE, "down": COBRE}),
    cubo_caras([-14, -29, -13], [28, 6, 26], {"*": [64, 24, 40, 8], "up": COBRE, "down": COBRE}),
    *[cubo_caras([-12, y, -12], [24, 4, 24], {"*": BOBINA, "up": COBRE, "down": COBRE}, [0, y, 0], [0, 45, 0]) for y in (-11, -4.5, 2, 8.5)]]}],
    tam=128, caja=(7, 7, O))

ROCA = {"*": [0, 0, 32, 32]}
rocas = [cubo_caras([-12, -9, -10], [24, 18, 20], ROCA), cubo_caras([-7, 4, -7], [16, 12, 14], {"*": [32, 0, 32, 32]}, [0, 8, 0], [12, 30, 8]),
         cubo_caras([-6, -18, -5], [11, 14, 11], {"*": [0, 32, 32, 32]}, [0, -10, 0], [-10, 20, 14])]
geometria("escena_roca", [{"name": "raiz", "pivot": O}, {"name": "bloque", "parent": "raiz", "pivot": O, "cubes": rocas}], tam=64, caja=(5, 5, O))
geometria("escena_meteoro", [{"name": "raiz", "pivot": O}, {"name": "bloque", "parent": "raiz", "pivot": O, "cubes": rocas + [
    cubo_caras([-20, -6, -6], [13, 13, 12], {"*": [32, 32, 32, 32]}, [-14, 0, 0], [30, 15, 20])]}], tam=64, caja=(9, 9, O))

# Planeta: solo el casquete que mira al suelo, 32x32 losetas de una esfera de 64 bloques de radio que la animación agranda 5 veces.
RADIO, LOS, ANG = 1024, 32, 0.68
paso = 2 * ANG / LOS
losetas = []
for j in range(LOS):
    alfa = ANG - (j + .5) * paso
    an = 2 * RADIO * math.tan(paso / 2) * math.cos(max(0, abs(alfa) - paso / 2)) * 1.012
    al = 2 * RADIO * math.tan(paso / 2) * 1.012
    for i in range(LOS):
        beta = -ANG + (i + .5) * paso
        if math.acos(math.cos(alfa) * math.cos(beta)) > .63:
            continue  # sin esquinas: el borde redondo lo cierra el anillo de abajo
        losetas.append(cubo_caras([-an / 2, RADIO - al / 2, -RADIO], [an, al, 0.5], {"north": [i * 32, j * 32, 32, 32]}, [0, RADIO, 0],
                                  [round(90 - math.degrees(alfa), 3), 0, round(-math.degrees(beta), 3)]))
for k in range(72):
    alto, ancho = 2 * RADIO * math.tan(.046), 2 * RADIO * math.sin(.68) * math.tan(math.pi / 72) * 1.02
    losetas.append(cubo_caras([-ancho / 2, RADIO - alto / 2, -RADIO - 3], [ancho, alto, 0.5], {"north": [2, 2, 24, 24]}, [0, RADIO, 0],
                              [round(90 - math.degrees(.6375), 3), k * 5, 0]))
luna = []
for k in range(18):  # astillas de cristal gigantes que cuelgan entre los dos mundos
    alto, r, v = random.choice([26, 40, 60]), random.uniform(190, 400), (k % 8) * 128
    y = r * r / 2 / RADIO - alto / 2 - 14
    luna.append(cubo_caras([-9, y - alto / 2, r], [18, alto, 14], {"*": [v, 1024, 128, 128]}, [0, y, 0], [0, k * 20 + random.uniform(-6, 6), 0]))
    luna.append(cubo_caras([-14, y - alto / 6, r + 3], [11, alto / 2, 9], {"*": [v, 1024, 128, 128]}, [0, y, 0], [0, k * 20, 0]))
geometria("escena_planeta", [{"name": "raiz", "pivot": O}, {"name": "cuerpo", "parent": "raiz", "pivot": O},
    {"name": "esfera", "parent": "cuerpo", "pivot": O, "cubes": losetas}, {"name": "luna", "parent": "cuerpo", "pivot": O, "cubes": luna}],
    tam=(1024, 1152), caja=(420, 420, [0, 100, 0]))

# Núcleo: corazón de cristal coral, seis astillas que orbitan y dos medios hexágonos rotos
VIOL = {"*": [16, 0, 16, 16]}
CORAL = {"*": [0, 0, 16, 16]}
corazon = [cubo_caras([-9, 19, -9], [18, 18, 18], CORAL, [0, 28, 0], r) for r in ([45, 0, 35], [0, 45, 45], [30, 20, 0])] + [
    cubo_caras([-4, 8, -4], [8, 40, 8], VIOL, [0, 28, 0], [0, 45, 0])]
astillas = [cubo_caras([-2.5, 22 + (k % 3) * 5, -27], [5, 14, 5], VIOL if k % 2 else CORAL, [0, 28, 0], [0, 60 * k, 0]) for k in range(6)]
rotos = lambda r, n, z: [cubo_caras([-r / 2, 28 + r * math.cos(math.pi / 6) - 2, -2], [r, 4, 4], z, [0, 28, 0], [0, 0, 60 * k]) for k in range(n)]
geometria("nucleo", [{"name": "raiz", "pivot": O}, {"name": "corazon", "parent": "raiz", "pivot": [0, 28, 0], "cubes": corazon},
    {"name": "astillas", "parent": "raiz", "pivot": [0, 28, 0], "cubes": astillas},
    {"name": "medio1", "parent": "raiz", "pivot": [0, 28, 0], "cubes": rotos(34, 4, CORAL)}, {"name": "medio2", "parent": "raiz", "pivot": [0, 28, 0], "cubes": rotos(44, 3, VIOL)}],
    tam=32, caja=(8, 8, [0, 2, 0]))

# Halo del Heraldo: sol naciente de rayos escalonados y un aro de doce lados
sol = []
for k in range(24):
    largo, ancho = ((46, 3) if k % 2 == 0 else (26, 2)) if k % 6 else (68, 4)
    sol.append(cubo_caras([-ancho / 2, 20, -0.5], [ancho, largo, 1], {"*": [0, 0, 8, 32]}, O, [0, 0, 15 * k]))
aro12 = [cubo_caras([-5.2, 17, -1], [10.4, 2, 2], {"*": [8, 0, 24, 8]}, O, [0, 0, 30 * k]) for k in range(12)]
geometria("escena_alba", [{"name": "raiz", "pivot": O}, {"name": "sol", "parent": "raiz", "pivot": O, "cubes": sol},
    {"name": "aro", "parent": "raiz", "pivot": O, "cubes": aro12},
    {"name": "giro", "parent": "raiz", "pivot": O, "rotation": [90, 0, 0], "cubes": [cubo_caras([-8.5, 30, -1], [17, 2, 2], {"*": [8, 0, 24, 8]}, O, [0, 0, 30 * k]) for k in range(12)]}],
    tam=32, caja=(40, 40, O))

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
    **animacion("escena_soporte", {"bloque": {"rotation": ["math.max(0.0, 1.4 - query.life_time) * 160.0", "query.life_time * 20.0", 0], "scale": 1.6}}),
    **animacion("escena_roca", {"bloque": {"rotation": ["query.life_time * 14.0", "query.life_time * 22.0", 0]}}),
    **animacion("escena_fragmento", {"bloque": {"rotation": ["query.life_time * 190.0", "query.life_time * 130.0", "query.life_time * 80.0"], "scale": 1.6}}),
    **animacion("escena_alba", {"raiz": {"scale": "variable.tam * (1.0 + math.sin(query.life_time * 260.0) * 0.05)"}, "sol": {"rotation": [0, 0, "query.life_time * 14.0"]},
                               "aro": {"rotation": [0, 0, "query.life_time * -30.0"]}, "giro": {"rotation": [0, 0, "query.life_time * 45.0"]}}),
    **animacion("nucleo", {"raiz": {"position": [0, "math.sin(query.life_time * 70.0) * 3.0", 0]},
                           "corazon": {"rotation": [0, "query.life_time * 40.0", 0], "scale": "1.0 + math.sin(query.life_time * 220.0) * 0.07"},
                           "astillas": {"rotation": [0, "query.life_time * -75.0", 0]},
                           "medio1": {"rotation": ["query.life_time * 50.0", "query.life_time * 35.0", 0]},
                           "medio2": {"rotation": ["query.life_time * -30.0", 0, "query.life_time * 45.0"]}}),
    **animacion("escena_meteoro", {"bloque": {"rotation": ["query.life_time * 170.0", "query.life_time * 110.0", 0], "scale": 1.7}}),
    **animacion("escena_planeta", {"raiz": {"position": [0, "variable.alto * 16.0", 0]}, "cuerpo": {"scale": "variable.tam"}, "esfera": {"rotation": [0, "query.life_time * 0.35", 0]},
                                   "luna": {"rotation": [0, "query.life_time * -1.2", 0]}}),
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
gigante = {"default": "cristal_gigante", "cargado": "cristal_gigante_dorado"}
cliente("escena_aro", "aro", gigante, "entity_emissive", guion={
    "initialize": ["variable.tam = 0.12;", "variable.vuelo = 1.0;", "variable.giro = 0.0;", "variable.fallo = 0.0;"],
    "pre_animation": [
        # Mientras más grande el aro, más lento y pesado gira
        "variable.giro = variable.giro + query.delta_time * 620.0 / (0.7 + variable.tam);",
        f"variable.fallo = variable.fallo + ((query.property('{NS}inestable') ? 1.0 : 0.0) - variable.fallo) * math.min(1.0, query.delta_time * 1.5);",
        f"variable.tam = variable.tam + (query.property('{NS}tam') - variable.tam) * math.min(1.0, query.delta_time * 9.0);",
        f"variable.vuelo = variable.vuelo + ((query.property('{NS}gira') ? 1.0 : 0.0) - variable.vuelo) * math.min(1.0, query.delta_time * 2.5);"]})
cliente("escena_meteoro", "metal", {"default": "meteoro"}, "entity_emissive")
cliente("escena_fragmento", "metal", {"default": "cristal_gigante"}, "entity_emissive")
cliente("escena_alba", "metal", {"default": "alba"}, "entity_emissive", guion={
    "initialize": ["variable.tam = 0.0;"],
    "pre_animation": [f"variable.tam = variable.tam + (query.property('{NS}tam') - variable.tam) * math.min(1.0, query.delta_time * 5.0);"]})
cliente("nucleo", "metal", {"default": "nucleo"}, "entity_emissive")
cliente("escena_roca", "metal", {"default": "roca"}, "entity")
cliente("escena_soporte", "metal", {"default": "metal_gigante"}, "entity")
cliente("escena_planeta", "planeta", {"default": "planeta", "roto": "planeta_roto"}, "entity_emissive", guion={
    "initialize": [f"variable.tam = query.property('{NS}escala');", "variable.alto = 126.0;"],
    "pre_animation": [f"variable.tam = variable.tam + ((query.property('{NS}oculto') ? 0.0 : (query.property('{NS}lejos') ? 3.0 : query.property('{NS}escala'))) - variable.tam)"
                      f" * math.min(1.0, query.delta_time * (query.property('{NS}oculto') ? 12.0 : 0.7));",
                      f"variable.alto = variable.alto + (query.property('{NS}alto') - variable.alto) * math.min(1.0, query.delta_time * 8.0);"]})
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
chispa("chispa_alba", "#FFFFFBE0", "#FFFFC23A")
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
nube("luz_alba", ["#00FFE9A0", "#60FFE27A", "#00FFC040"], [3.2, 3.2], (0.7, 1.3), 2, 1.2, 0, 0.8)
nube("haz", ["#90FFE0D0", "#90FF6A5C", "#00A03CFF"], [0.9, 1.8], (0.5, 0.8), 1, 0.1, 0, 0.1)
nube("alarma", ["#FFFFE0D0", "#FFFF5A48", "#00FF3030"], [0.28, 0.28], (0.4, 0.8), 6, 4, 0, 1.5)
nube("lluvia_cristal", ["#FFC8FFF5", "#FF6EF0E2", "#007A6EF0"], [0.12, 0.2], (3.0, 4.5), 3, 2, -4)

# ---------- Texturas ----------
def pintar_cajas(k, tipo):
    """Pinta cada cara de los modelos chicos por separado, para que los biseles caigan en las aristas."""
    metal = tipo == "metal"
    lz = arte.Lienzo(32, k)
    for y in range(0, 32, 8):
        w, h = lz.medida(32, 8)
        lz.poner(0, y, 32, 8, *((arte.placa(w, h, "cobre" if y >= 16 else "hierro", False, y),) if metal else arte.faceta(w, h, tipo, y)))
    vistos = set()
    for g in (("orbita_metal", "chatarra") if metal else ("orbita_aros", "aro")):
        for hueso in json.loads((RP / f"models/entity/{g}.geo.json").read_text())["minecraft:geometry"][0]["bones"]:
            for c in hueso.get("cubes", []):
                for cara in arte.caras_caja(c):
                    if cara in vistos:
                        continue
                    vistos.add(cara)
                    u, v, w, h = cara
                    n = len(vistos)
                    if metal:
                        lz.poner(u, v, w, h, arte.placa(*lz.medida(w, h), "cobre" if v >= 16 else "hierro", True, n))
                    else:
                        espolon = c["uv"][0] == 24 and tipo == "turquesa"
                        lz.poner(u, v, w, h, *arte.faceta(*lz.medida(w, h), "violeta" if espolon else tipo, n))
    return lz.imagen()

ENT = RP / "textures/entity"
guardar(pintar_cajas(8, "turquesa"), ENT / "cristal.png")
guardar(pintar_cajas(8, "dorado"), ENT / "cristal_cargado.png")
guardar(pintar_cajas(8, "metal"), ENT / "metal.png")

def cristal_gigante(tono, adorno):
    lz = arte.Lienzo(64, 8)
    zonas = [(0, 0, 64, 8, tono), (0, 8, 64, 8, tono), (0, 16, 64, 8, tono), (0, 24, 64, 4, adorno), (0, 40, 8, 8, tono),
             (16, 32, 24, 14, tono), (0, 48, 16, 16, adorno), (16, 48, 16, 16, tono), (32, 48, 16, 16, adorno)]
    for n, (u, v, w, h, t) in enumerate(zonas):
        lz.poner(u, v, w, h, *arte.faceta(*lz.medida(w, h), t, 40 + n))
    return lz.imagen()

guardar(cristal_gigante("turquesa", "violeta"), ENT / "cristal_gigante.png")
guardar(cristal_gigante("dorado", "dorado"), ENT / "cristal_gigante_dorado.png")
lz = arte.Lienzo(128, 4)
for n, (u, v, w, h, t) in enumerate([(0, 0, 32, 64, "hierro"), (32, 0, 16, 64, "oscuro"), (64, 0, 40, 24, "cobre"), (64, 24, 40, 8, "cobre"), (64, 32, 48, 12, "cobre")]):
    lz.poner(u, v, w, h, arte.placa(*lz.medida(w, h), t, True, 70 + n))
guardar(lz.imagen(), ENT / "metal_gigante.png")

def planeta_completo(roto):
    img = Image.new("RGBA", (1024, 1152), (0, 0, 0, 255))
    img.paste(arte.planeta(roto=roto), (0, 0))
    for k in range(8):
        col, _ = arte.faceta(128, 128, "violeta", 300 + k)
        col = col * (1.0, .72, .86) + (40, 14, 10)  # cristal rosado
        img.paste(Image.fromarray(np.dstack([np.clip(col, 0, 255), np.full((128, 128), 70)]).astype(np.uint8), "RGBA"), (k * 128, 1024))
    return img

guardar(planeta_completo(False), ENT / "planeta.png")
guardar(planeta_completo(True), ENT / "planeta_roto.png")
lz = arte.Lienzo(32, 4)
for n, (u, v, w, h) in enumerate([(0, 0, 8, 32), (8, 0, 24, 8)]):
    col, alfa = arte.faceta(*lz.medida(w, h), "alba", 60 + n)
    lz.poner(u, v, w, h, col, alfa * .3)
guardar(lz.imagen(), ENT / "alba.png")
lz = arte.Lienzo(32, 4)
for u, tono in ((0, "coral"), (16, "violeta")):
    col, alfa = arte.faceta(64, 64, tono, 80 + u)
    lz.poner(u, 0, 16, 16, col, alfa * .5)
guardar(lz.imagen(), ENT / "nucleo.png")
# Rocas y meteoros usan recortes del propio planeta
sano, partido = Image.open(ENT / "planeta.png"), Image.open(ENT / "planeta_roto.png")
guardar(sano.crop((300, 150, 556, 406)), ENT / "roca.png")
met = np.array(partido.crop((300, 150, 556, 406))).astype(float)
met[..., :3] = met[..., :3] * (np.where(met[..., 3:] < 60, 1, .5))
guardar(Image.fromarray(np.clip(met, 0, 255).astype(np.uint8), "RGBA"), ENT / "meteoro.png")

# Nieblas: rojiza durante el choque (también funde las orillas del planeta) y dorada al amanecer
for nombre, color, inicio in (("choque", "#B0506A", 0.5), ("amanecer", "#FFD27A", 0.55),
                              ("cielo1", "#C9A6B4", 0.8), ("cielo2", "#C07A8C", 0.65), ("cielo3", "#B0506A", 0.5)):
    escribir(RP / f"fogs/{nombre}.fog.json", {"format_version": "1.16.100", "minecraft:fog_settings": {
        "description": {"identifier": NS + nombre},
        "distance": {"air": {"fog_start": inicio, "fog_end": 1.0, "fog_color": color, "render_distance_type": "render"}}}})

# Efectos de sonido originales; solo se crean si faltan, para no borrar los que cambies
if not (RP / "sounds/sound_definitions.json").exists():
    import efectos
    efectos.guardar_todo()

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
import empaquetar
empaquetar.empaquetar()
