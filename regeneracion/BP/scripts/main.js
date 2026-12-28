// Regeneración - Tu personaje pierde partes, sangra y las vuelve a crecer. No cambia tu skin.
import {
  world, system, Player, GameMode, ItemStack, ItemLockMode, InputPermissionCategory,
  CommandPermissionLevel, CustomCommandParamType, CustomCommandStatus,
} from "@minecraft/server";
import { REGEN, CRECER, RECONSTRUIR, RECONSTRUIR_TORSO, ARMA_QUE_PARTE, CON_ESPADA, CORTES, ORGANOS, MUERTES, AGARRABLES, AGARRE, CONTRA_JUGADORES, CAMARA_AL_PARTIRTE, PERDIDA, INMORTAL, COLAPSO, ACELERAR, BRAZAZO, MAX_PARTES, DURAN, SIN_SANGRE } from "./ajustes.js";

const NS = "regeneracion:";
const PULSO = NS + "pulso", BRAZO = NS + "brazo", GARRA = NS + "garra";
const ITEMS = [PULSO, BRAZO, GARRA];
/** n: herida en el cuerpo; tipo: modelo de la parte; lado: metros a la derecha; alto: altura del corte. */
const PARTES = {
  brazo_d: { n: 0, tipo: 0, lado: 0.35, alto: 1.35, nombre: "brazo derecho" },
  brazo_i: { n: 1, tipo: 0, lado: -0.35, alto: 1.35, nombre: "brazo izquierdo" },
  pierna_d: { n: 2, tipo: 1, lado: 0.13, alto: 0.75, nombre: "pierna derecha" },
  pierna_i: { n: 3, tipo: 1, lado: -0.13, alto: 0.75, nombre: "pierna izquierda" },
  cabeza: { n: 4, tipo: 2, lado: 0, alto: 1.5, nombre: "cabeza" },
  vientre: { n: 8, tipo: 11, lado: 0, alto: 1, nombre: "parte del vientre" },
  mano_d: { n: 9, tipo: 14, lado: 0.37, alto: 0.92, nombre: "mano derecha" },
  mano_i: { n: 10, tipo: 14, lado: -0.37, alto: 0.92, nombre: "mano izquierda" },
  pie_d: { n: 11, tipo: 15, lado: 0.12, alto: 0.22, nombre: "pie derecho" },
  pie_i: { n: 12, tipo: 15, lado: -0.12, alto: 0.22, nombre: "pie izquierdo" },
  pecho: { n: 13, tipo: 16, lado: 0, alto: 1.2, nombre: "parte del pecho" },
  espalda: { n: 14, tipo: 3, lado: 0, alto: 1.15, nombre: "parte de la espalda" },
  torso: { n: 5, tipo: 4, lado: 0, alto: 0.78, nombre: "torso" },
  vertical: { n: 6, tipo: 5, lado: 0.05, alto: 1.1, nombre: "mitad derecha" },
  diagonal: { n: 7, tipo: 6, lado: 0, alto: 1.05, nombre: "torso" },
  reventar: { n: 15, lado: 0, alto: 0.9, nombre: "cuerpo" },
  calcinado: { n: 16, lado: 0, alto: 0.9, nombre: "cuerpo" },
  aplastado: { n: 17, lado: 0, alto: 0.15, nombre: "cuerpo" },
};
const PIELES = ["muy_clara", "clara", "media", "morena", "oscura", "muy_oscura"];
const COLORES = ["blanco", "gris_claro", "gris", "negro", "cafe", "rojo", "naranja", "amarillo", "lima", "verde", "cian", "celeste", "azul", "morado", "magenta", "rosa"];
/** Colores de las partes que caen; cada jugador puede cambiar los suyos. */
const ASPECTO = { piel: 3, camisa: 1, pantalon: 2, pelo: 3 };
const SUELTAS = ["brazo_d", "brazo_i", "pierna_d", "pierna_i", "cabeza", "vientre", "pecho", "espalda", "mano_d", "mano_i", "pie_d", "pie_i"];
const TIPO_ORGANO = { corazon: 7, cerebro: 8, pulmon: 9, higado: 10, intestino: 11 };
const COLUMNA = 12, COLUMNA_DE_PIE = 13;
const DE_ARRIBA = SUELTAS.filter((x) => !/^(pierna|pie)_/.test(x));
/** Muertes que deshacen el cuerpo y las partes sueltas que se van con cada una. */
const MITADES = { torso: DE_ARRIBA, diagonal: DE_ARRIBA, vertical: SUELTAS, reventar: SUELTAS, calcinado: SUELTAS, aplastado: SUELTAS };
/** Al perder un brazo o una pierna también se va su mano o su pie. */
const INCLUYE = { brazo_d: ["mano_d"], brazo_i: ["mano_i"], pierna_d: ["pie_d"], pierna_i: ["pie_i"] };
const LETRERO = {
  torso: "§cTe partieron a la mitad", vertical: "§cTe partieron a la mitad", diagonal: "§cTe partieron a la mitad",
  reventar: "§cReventaste", calcinado: "§6Te calcinaste", aplastado: "§cQuedaste aplastado",
};
const partido = (e) => Object.keys(MITADES).find((x) => e.perdidas.has(x));
const EXPLOSION = new Set(["entityExplosion", "blockExplosion"]);
const SIN_REMEDIO = new Set(["void", "none", "selfDestruct", "override"]); // el vacío y /kill siempre matan

const estados = new Map();
/** @type {{ent: import("@minecraft/server").Entity, nace: number}[]} */
const tiradas = [];
/** @type {any[]} */
const lanzados = [];
let ahora = 0;
let gore = true;

const intentar = (fn) => { try { return fn(); } catch { return undefined; } };
const azar = (l) => l[Math.floor(Math.random() * l.length)];
const mas = (a, x, y, z) => ({ x: a.x + x, y: a.y + y, z: a.z + z });
const activo = (p) => p.getDynamicProperty(NS + "activo") === true;
const particula = (dim, id, pos) => intentar(() => dim.spawnParticle(NS + id, pos));
const sonido = (dim, id, pos, pitch = 1, volume = 1) => intentar(() => dim.playSound(id, pos, { pitch, volume }));

function estado(p) {
  let e = estados.get(p.id);
  if (!e) { e = { perdidas: new Map(), herido: -999, colapso: 0, cd: {}, cuerpo: p.getRotation().y }; estados.set(p.id, e); }
  return e;
}

// ---------- Sangre ----------
/** Con la sangre apagada sale polvo claro. */
function sangrar(dim, pos, n) {
  for (let i = 0; i < Math.min(5, n); i++) particula(dim, gore ? "gota" : "polvo", mas(pos, (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4));
}
function manchar(dim, pos) {
  if (!gore) return;
  const b = intentar(() => dim.getBlockFromRay(mas(pos, 0, 0.2, 0), { x: 0, y: -1, z: 0 }, { maxDistance: 4 }));
  if (b) particula(dim, "mancha", { x: pos.x, y: b.block.location.y + 1.02, z: pos.z });
}
function corte(p, parte) {
  const { lado, alto } = PARTES[parte];
  const g = (estado(p).cuerpo * Math.PI) / 180;
  return mas(p.location, -Math.cos(g) * lado, p.isSneaking ? alto - 0.25 : alto, -Math.sin(g) * lado);
}

/** ¿Se puede atacar a este jugador? */
function atacable(p, v) {
  return CONTRA_JUGADORES && v.id !== p.id && v.isValid && world.gameRules.pvp
    && ![GameMode.Creative, GameMode.Spectator].includes(v.getGameMode()) && (vida(v)?.currentValue ?? 0) > 0;
}

// ---------- Partes ----------
function aspecto(p) {
  const texto = p.getDynamicProperty(NS + "aspecto");
  return typeof texto === "string" ? { ...ASPECTO, ...JSON.parse(texto) } : { ...ASPECTO, steve: true };
}
/** Piel y color de tela (o de pelo) que lleva cada tipo de parte. */
function tinte(p, tipo) {
  const a = aspecto(p);
  return { steve: a.steve === true, piel: a.piel, color: { 1: a.pantalon, 2: a.pelo, 12: a.pelo }[tipo] ?? a.camisa, color2: a.pantalon };
}
function pintar(ent, colores) { for (const [k, v] of Object.entries(colores)) ent.setProperty(NS + k, v); }
function soltarParte(dim, pos, tipo, impulso, colores) {
  while (tiradas.length >= MAX_PARTES) intentar(() => tiradas.shift()?.ent.remove());
  const ent = intentar(() => dim.spawnEntity(NS + "parte", pos));
  if (!ent) return undefined;
  intentar(() => {
    ent.setProperty(NS + "tipo", tipo);
    if (colores) pintar(ent, colores);
  });
  if (impulso) intentar(() => ent.applyImpulse(impulso));
  tiradas.push({ ent, nace: ahora });
  return ent;
}
function animar(p, parte, cual) {
  intentar(() => p.playAnimation(`animation.regeneracion.${parte}.${cual}`, {
    controller: `regeneracion.${parte}`, blendOutTime: 0, ...(cual === "falta" ? { stopExpression: "0" } : {}),
  }));
}

function arrancar(p, parte, volar = true, tipo = PARTES[parte].tipo) {
  const e = estado(p);
  if (e.perdidas.has(parte) || MITADES[partido(e)]?.includes(parte)) return false;
  if (Object.entries(INCLUYE).some(([x, l]) => l.includes(parte) && e.perdidas.has(x))) return false;
  olvidar(p, e, INCLUYE[parte] ?? []);
  e.perdidas.set(parte, { vuelve: ahora + CRECER[parte], nace: ahora });
  animar(p, parte, "falta");
  const pos = corte(p, parte);
  sangrar(p.dimension, pos, 5);
  manchar(p.dimension, pos);
  sonido(p.dimension, "regeneracion.arrancar", pos, 0.9 + Math.random() * 0.3);
  if (volar) soltarParte(p.dimension, pos, tipo, { x: (Math.random() - 0.5) * 0.7, y: 0.35 + Math.random() * 0.25, z: (Math.random() - 0.5) * 0.7 }, tinte(p, tipo));
  // Pedazos sueltos alrededor del corte
  if (gore) for (let i = 0; i < 2; i++) soltarParte(p.dimension, pos, 3, { x: (Math.random() - 0.5) * 0.6, y: 0.2 + Math.random() * 0.25, z: (Math.random() - 0.5) * 0.6 });
  permisos(p);
  return true;
}

/** Lanza órganos desde un punto; cada uno deja su rastro de sangre. */
function lanzarOrganos(dim, pos, lista, hacia = { x: 0, z: 0 }) {
  if (!gore) return;
  for (const o of lista) {
    const g = Math.random() * Math.PI * 2, f = 0.15 + Math.random() * 0.3;
    soltarParte(dim, mas(pos, Math.cos(g) * 0.2, 0.2 + Math.random() * 0.3, Math.sin(g) * 0.2), TIPO_ORGANO[o], {
      x: Math.cos(g) * f + hacia.x * 0.2, y: 0.3 + Math.random() * 0.3, z: Math.sin(g) * f + hacia.z * 0.2,
    });
  }
}

/** Parte el cuerpo: por la cintura (torso), de arriba abajo (vertical) o del hombro a la cadera (diagonal). */
function partir(p, empuje, tipo) {
  const e = estado(p);
  if (partido(e)) return false;
  olvidar(p, e, MITADES[tipo]);
  e.perdidas.set(tipo, { vuelve: ahora + CRECER[tipo], nace: ahora });
  animar(p, tipo, "falta");
  const dim = p.dimension;
  const pos = corte(p, tipo);
  const g = (e.cuerpo * Math.PI) / 180;
  // La mitad vertical cae hacia su lado; las otras, lejos del golpe
  const va = tipo === "vertical" ? { x: -Math.cos(g), z: -Math.sin(g) } : empuje;
  if (PARTES[tipo].tipo !== undefined) {
    const cae = soltarParte(dim, mas(pos, va.x * 0.3, 0.2, va.z * 0.3), PARTES[tipo].tipo, { x: va.x * 0.3, y: 0.26, z: va.z * 0.3 }, tinte(p, PARTES[tipo].tipo));
    intentar(() => cae?.setRotation({ x: 0, y: e.cuerpo }));
  }
  if (tipo === "reventar") {
    for (const t of [0, 0, 1, 1, 2, 16]) {
      const q = Math.random() * Math.PI * 2, f = 0.4 + Math.random() * 0.4;
      soltarParte(dim, mas(pos, Math.cos(q) * 0.2, 0.2, Math.sin(q) * 0.2), t, { x: Math.cos(q) * f, y: 0.45 + Math.random() * 0.35, z: Math.sin(q) * f }, tinte(p, t));
    }
    lanzarOrganos(dim, pos, Object.keys(TIPO_ORGANO));
  }
  if (tipo === "aplastado") lanzarOrganos(dim, pos, ["intestino"]);
  if (tipo === "calcinado") for (let i = 0; i < 6; i++) particula(dim, "humo", mas(p.location, 0, i * 0.3, 0));
  if (gore) for (let i = 0; i < 4; i++) soltarParte(dim, pos, 3, { x: (Math.random() - 0.5) * 0.7, y: 0.2 + Math.random() * 0.3, z: (Math.random() - 0.5) * 0.7 });
  for (let i = 0; i < 4; i++) { sangrar(dim, mas(pos, 0, i * 0.15, 0), 5); manchar(dim, mas(pos, (Math.random() - 0.5) * 1.4, 0, (Math.random() - 0.5) * 1.4)); }
  if (gore) {
    // El tajo se dibuja en la dirección del corte
    for (let i = -4; i <= 4; i++) {
      const lado = tipo === "vertical" ? 0 : i * 0.09, alto = tipo === "vertical" || tipo === "reventar" ? i * 0.22 : tipo === "diagonal" ? -i * 0.09 : 0;
      particula(dim, "tajo", mas(pos, -Math.cos(g) * lado, alto, -Math.sin(g) * lado));
    }
    const b = intentar(() => dim.getBlockFromRay(mas(p.location, 0, 0.3, 0), { x: 0, y: -1, z: 0 }, { maxDistance: 4 }));
    if (b) particula(dim, "charco", { x: p.location.x, y: b.block.location.y + 1.01, z: p.location.z });
  }
  lanzarOrganos(dim, pos, ORGANOS[tipo] ?? [], va);
  sonido(dim, `regeneracion.${{ reventar: "reventar", aplastado: "reventar", calcinado: "crecer" }[tipo] ?? "partir"}`, pos);
  if (CAMARA_AL_PARTIRTE) { intentar(() => p.camera.setCamera("minecraft:third_person")); e.camara = ahora + CRECER[tipo] + RECONSTRUIR_TORSO + 6; }
  return true;
}

// ---------- Herida en el cuerpo ----------
/** Calcula hacia dónde mira el torso: sigue a la cabeza al caminar y hasta 50 grados al estar quieto. */
function girarCuerpo(p, e) {
  const v = p.getVelocity();
  const falta = ((p.getRotation().y - e.cuerpo + 540) % 360) - 180;
  if (Math.hypot(v.x, v.z) > 0.03) e.cuerpo += falta * 0.4;
  else if (Math.abs(falta) > 50) e.cuerpo += falta - Math.sign(falta) * 50;
  return v;
}
function moverHeridas(p, e) {
  const v = girarCuerpo(p, e);
  const rapidez = Math.round(Math.min(1, Math.hypot(v.x, v.z) * 4 + Math.abs(v.y) * 0.8) * 10) / 10;
  const pos = mas(p.location, v.x * 1.5, v.y - (p.isSneaking ? 0.15 : 0), v.z * 1.5);
  for (const [parte, d] of e.perdidas) {
    if (!gore) { quitarHerida(d); continue; }
    if (d.herida && (!d.herida.isValid || d.herida.dimension.id !== p.dimension.id)) quitarHerida(d);
    if (!d.herida) {
      d.herida = intentar(() => p.dimension.spawnEntity(NS + "herida", pos));
      intentar(() => { d.herida.setProperty(NS + "parte", PARTES[parte].n); pintar(d.herida, tinte(p, PARTES[parte].tipo)); if (d.crece) d.herida.setProperty(NS + "crece", true); });
    }
    // Lo que cuelga se balancea según la velocidad
    if (d.vaiven !== rapidez && ahora % 3 === 0) { d.vaiven = rapidez; intentar(() => d.herida.setProperty(NS + "vaiven", rapidez)); }
    intentar(() => d.herida?.teleport(pos, { rotation: { x: 0, y: e.cuerpo } }));
  }
}
function quitarHerida(d) { intentar(() => d.herida?.remove()); d.herida = undefined; }

/** Quita heridas que ya no importan porque se perdió algo más grande. */
function olvidar(p, e, lista) {
  for (const x of lista) {
    const d = e.perdidas.get(x);
    if (!d) continue;
    quitarHerida(d);
    e.perdidas.delete(x);
    animar(p, x, "listo");
  }
}
function arrancarAlAzar(p, n, opciones = SUELTAS) {
  const e = estado(p);
  const nombres = [];
  for (; n > 0; n--) {
    // La cabeza sale menos que las demás
    const libres = opciones.filter((x) => !e.perdidas.has(x) && (x !== "cabeza" || Math.random() < 0.4));
    if (!libres.length) break;
    const x = azar(libres);
    if (arrancar(p, x)) nombres.push(PARTES[x].nombre);
  }
  if (nombres.length) intentar(() => p.onScreenDisplay.setActionBar(`§cPerdiste: ${nombres.join(" y ")}`));
}
/** Empieza la reconstrucción: el hueso sale disparado, el músculo lo envuelve y la piel lo cubre. */
function crecer(p, parte, d) {
  d.crece = ahora;
  animar(p, parte, "crece");
  intentar(() => d.herida?.setProperty(NS + "crece", true));
  sonido(p.dimension, "regeneracion.crecer", corte(p, parte), 0.95 + Math.random() * 0.1);
}
function seguirCreciendo(p, parte, d) {
  const n = ahora - d.crece;
  const pos = corte(p, parte);
  const largo = parte === "vertical" ? (Math.random() - 0.5) * 1.8 : parte in MITADES ? -Math.min(1, n / 30) * 1.05 : Math.min(1, n / 18) * 0.65 * (parte === "cabeza" ? -0.7 : 1);
  if (n % 2 === 0) particula(p.dimension, "vapor", mas(pos, 0, -largo, 0));
  if (n % 4 === 0) { particula(p.dimension, "brote", mas(pos, 0, -largo, 0)); sangrar(p.dimension, mas(pos, 0, -largo, 0), 1); }
  if (n < (parte in MITADES ? RECONSTRUIR_TORSO : RECONSTRUIR)) return;
  quitarHerida(d);
  estado(p).perdidas.delete(parte);
  for (let i = 0; i < 3; i++) particula(p.dimension, "vapor", mas(pos, 0, -largo * i / 2, 0));
  permisos(p);
}
/** Sin las dos piernas no se puede saltar; durante el colapso, tampoco caminar. */
function permisos(p) {
  const e = estado(p);
  const cojo = e.perdidas.has("pierna_d") && e.perdidas.has("pierna_i");
  permitir(p, !e.colapso, !cojo && !e.colapso);
}
function permitir(p, caminar, saltar) {
  intentar(() => p.inputPermissions.setPermissionCategory(InputPermissionCategory.Jump, saltar));
  intentar(() => p.inputPermissions.setPermissionCategory(InputPermissionCategory.LateralMovement, caminar));
}
function efectos(p) {
  const f = estado(p).perdidas;
  const dar = (id, amplifier) => intentar(() => p.addEffect(id, 30, { amplifier, showParticles: false }));
  const brazos = Number(f.has("brazo_d")) + Number(f.has("brazo_i"));
  if (!brazos && (f.has("mano_d") || f.has("mano_i"))) dar("mining_fatigue", 0);
  const piernas = Number(f.has("pierna_d")) + Number(f.has("pierna_i"));
  if (!piernas && (f.has("pie_d") || f.has("pie_i"))) dar("slowness", 0);
  if (brazos) { dar("mining_fatigue", brazos - 1); if (f.has("brazo_d")) dar("weakness", brazos - 1); }
  if (piernas) dar("slowness", piernas === 2 ? 3 : 1);
  if (f.has("cabeza")) dar("blindness", 0);
}

// ---------- Daño ----------
const vida = (p) => p.getComponent("minecraft:health");

function colapsar(p, tiempo = COLAPSO, texto = "§cEso debió matarte") {
  const e = estado(p);
  e.colapso = ahora + tiempo;
  e.herido = ahora;
  intentar(() => vida(p)?.setCurrentValue(2));
  intentar(() => p.addEffect("resistance", tiempo + 20, { amplifier: 4, showParticles: false }));
  intentar(() => p.extinguishFire(true));
  permisos(p);
  for (let i = 0; i < 3; i++) sangrar(p.dimension, mas(p.location, 0, 0.5 + i * 0.4, 0), 5);
  manchar(p.dimension, p.location);
  intentar(() => p.onScreenDisplay.setTitle(texto, { subtitle: "§7Tu cuerpo se está rearmando", fadeInDuration: 2, stayDuration: tiempo - 20, fadeOutDuration: 10 }));
}

/** Dice si quien ataca lleva espada. */
function traeEspada(quien) {
  if (!quien?.isValid) return false;
  const arma = intentar(() => /** @type {any} */ (quien.getComponent("minecraft:equippable"))?.getEquipment("Mainhand")?.typeId)
    ?? intentar(() => { const c = quien instanceof Player ? quien.getComponent("minecraft:inventory")?.container : undefined; return c?.getItem(/** @type {any} */ (quien).selectedSlotIndex)?.typeId; });
  return arma ? ARMA_QUE_PARTE.test(arma) : CON_ESPADA.test(quien.typeId);
}
/** Hacia dónde sale volando la mitad de arriba. */
function desde(p, quien) {
  const a = quien?.isValid ? { x: p.location.x - quien.location.x, z: p.location.z - quien.location.z } : { x: Math.random() - 0.5, z: Math.random() - 0.5 };
  const l = Math.hypot(a.x, a.z) || 1;
  return { x: a.x / l, z: a.z / l };
}
function muerteEspecial(cause) {
  if (EXPLOSION.has(cause)) return MUERTES.explosion && "reventar";
  if (["fall", "flyIntoWall", "fallingBlock", "anvil", "maceSmash", "stalagmite", "stalactite"].includes(cause)) return MUERTES.caida && "aplastado";
  if (["fire", "fireTick", "lava", "magma", "campfire", "soulCampfire", "lightning"].includes(cause)) return MUERTES.fuego && "calcinado";
  return cause === "entityAttack" && Math.random() < MUERTES.columna && "columna";
}
function partirYCaer(p, empuje, tipo = azar(CORTES.length ? CORTES : ["torso"])) {
  if (!partir(p, empuje, tipo)) return;
  colapsar(p, CRECER[tipo] + RECONSTRUIR_TORSO + 6, LETRERO[tipo]);
}

world.beforeEvents.entityHurt.subscribe((ev) => {
  const p = ev.hurtEntity;
  if (!(p instanceof Player) || !activo(p)) return;
  const { damage } = ev;
  const cause = String(ev.damageSource.cause);
  if (SIN_REMEDIO.has(cause)) return;
  const mortal = INMORTAL && damage >= (vida(p)?.currentValue ?? 20);
  if (mortal) ev.cancel = true;
  const quien = ev.damageSource.damagingEntity;
  const mitad = mortal && cause === "entityAttack" && traeEspada(quien);
  const empuje = mitad ? desde(p, quien) : undefined;
  system.run(() => {
    if (!p.isValid) return;
    estado(p).herido = ahora;
    if (empuje) { partirYCaer(p, empuje); return; }
    const especial = mortal && muerteEspecial(cause);
    if (especial === "columna") {
      if (arrancar(p, "cabeza", true, COLUMNA)) { sonido(p.dimension, "regeneracion.vertebras", p.location); colapsar(p, COLAPSO, "§cTe arrancaron la cabeza"); return; }
    } else if (especial) { partirYCaer(p, desde(p, quien), especial); return; }
    if (EXPLOSION.has(cause)) {
      arrancarAlAzar(p, damage >= PERDIDA.explosionFuerte || mortal ? 2 : 1);
      if (mortal || Math.random() < PERDIDA.organo) lanzarOrganos(p.dimension, mas(p.location, 0, 1, 0), [azar(Object.keys(TIPO_ORGANO))]);
    }
    else if (cause === "fall" && damage >= PERDIDA.caida) arrancarAlAzar(p, mortal ? 2 : 1, ["pierna_d", "pierna_i"]);
    else if (mortal || (["entityAttack", "projectile", "maceSmash", "ramAttack"].includes(cause) && damage >= PERDIDA.golpeFuerte && Math.random() < PERDIDA.probabilidadGolpe)) arrancarAlAzar(p, 1);
    if (mortal) colapsar(p);
  });
});

world.afterEvents.entityHurt.subscribe(({ hurtEntity: e, damage }) => {
  if (!e.isValid || SIN_SANGRE.test(e.typeId) || damage < 1) return;
  if (e instanceof Player && !activo(e)) return;
  sangrar(e.dimension, mas(e.location, 0, 0.9, 0), Math.ceil(damage / 4));
  if (damage >= 6) manchar(e.dimension, e.location);
});

world.afterEvents.entityDie.subscribe(({ deadEntity: e, damageSource }) => {
  if (e instanceof Player) {
    // Con INMORTAL en false, la espada también deja las dos mitades
    if (activo(e) && traeEspada(damageSource.damagingEntity)) soltarParte(e.dimension, corte(e, "torso"), 4, { x: 0, y: 0.25, z: 0 }, tinte(e, 4));
    restaurar(e);
    return;
  }
  if (!EXPLOSION.has(String(damageSource.cause)) || !gore) return;
  intentar(() => {
    if (SIN_SANGRE.test(e.typeId)) return;
    const pos = mas(e.location, 0, 0.7, 0);
    const dim = e.dimension;
    for (let i = 0; i < 3; i++) soltarParte(dim, pos, 3, { x: (Math.random() - 0.5) * 0.8, y: 0.4, z: (Math.random() - 0.5) * 0.8 });
    sangrar(dim, pos, 5);
    manchar(dim, pos);
  });
});

// ---------- Arrancar la cabeza con la columna ----------
/** @type {any[]} */
const agarres = [];
const SUBIR = 10, FUERA = 30, MOSTRAR = 46; // ticks: empieza a salir, sale completa, se suelta

function agarrar(p, e) {
  if (agarres.some((a) => a.p.id === p.id || a.mob.id === p.id)) return;
  const falta = (e.cd.agarre ?? 0) - ahora;
  if (falta > 0) { p.onScreenDisplay.setActionBar(`§7Espera ${(falta / 20).toFixed(1)} s`); return; }
  if (e.perdidas.has("brazo_d") && e.perdidas.has("brazo_i")) { p.onScreenDisplay.setActionBar("§cSin brazos no puedes agarrar"); return; }
  const mob = (intentar(() => p.getEntitiesFromViewDirection({ maxDistance: AGARRE.alcance })) ?? []).map((x) => x.entity)
    .find((x) => !agarres.some((a) => a.mob.id === x.id) && (x instanceof Player ? atacable(p, x) && agarrable(x) : x.typeId in AGARRABLES));
  if (!mob) { p.onScreenDisplay.setActionBar("§7Acércate y apunta a un zombi o a un jugador"); return; }
  const jugador = mob instanceof Player;
  e.cd.agarre = ahora + (jugador ? AGARRE.cdJugador : AGARRE.cd);
  const mini = !jugador && !!mob.getComponent("minecraft:is_baby");
  const colores = jugador ? { ...tinte(mob, COLUMNA), mini } : { steve: false, piel: AGARRABLES[mob.typeId], color: 3, color2: 3, mini };
  agarres.push({ p, mob, jugador, mini, colores, t: 0, ent: undefined, ranura: p.selectedSlotIndex });
  if (jugador) {
    permitir(mob, false, false);
    intentar(() => mob.onScreenDisplay.setTitle("§cTe agarraron", { fadeInDuration: 2, stayDuration: 25, fadeOutDuration: 8 }));
  } else {
    intentar(() => mob.addEffect("weakness", 80, { amplifier: 200, showParticles: false }));
    intentar(() => mob.addEffect("slowness", 80, { amplifier: 200, showParticles: false }));
  }
  sonido(p.dimension, jugador ? "game.player.hurt" : "mob.zombie.hurt", mob.location, mini ? 1.6 : 0.9);
}
/** No se puede agarrar a quien ya no tiene cabeza o se está rearmando. */
function agarrable(v) {
  if (!activo(v)) return true;
  const e = estado(v);
  return !e.colapso && !e.perdidas.has("cabeza") && !partido(e);
}
/** Quienes tienen regeneración pierden la cabeza pero sobreviven. */
const sobrevive = (v) => INMORTAL && activo(v);
function soltar(a) {
  if (!a.mob.isValid) return;
  if (!a.jugador) { intentar(() => a.mob.playAnimation("animation.regeneracion.mob.normal", { controller: "regeneracion.mob" })); return; }
  if (!sobrevive(a.mob)) animar(a.mob, "cabeza", "listo");
  permisos(a.mob);
}
/** Devuelve true cuando terminó. */
function seguirAgarre(a) {
  const { p, mob, mini, jugador } = a;
  a.t++;
  const cancelado = !p.isValid || estado(p).colapso > 0 || p.selectedSlotIndex !== a.ranura
    || (a.t < FUERA && (!mob.isValid || mob.dimension.id !== p.dimension.id || (vida(mob)?.currentValue ?? 1) <= 0));
  if (cancelado) {
    intentar(() => a.ent?.remove());
    soltar(a);
    return true;
  }
  const g = (p.getRotation().y * Math.PI) / 180;
  const frente = { x: -Math.sin(g), z: Math.cos(g) };
  const dim = p.dimension;
  const base = mas(p.location, frente.x * 1.15, mini ? 0.55 : 0.1, frente.z * 1.15);
  const cuello = mas(base, 0, mini ? 0.72 : 1.45, 0);
  const jala = Math.min(1, Math.max(0, (a.t - SUBIR) / (FUERA - SUBIR)));
  if (mob.isValid && (!jugador || a.t <= FUERA)) {
    const tiembla = a.t < FUERA ? (Math.random() - 0.5) * 0.07 : 0;
    intentar(() => mob.teleport(mas(base, tiembla, 0, tiembla), { rotation: { x: 0, y: p.getRotation().y + 180 } }));
  }
  if (a.t === SUBIR) {
    if (!jugador) intentar(() => mob.playAnimation("animation.regeneracion.mob.sin_cabeza", { controller: "regeneracion.mob", stopExpression: "0", blendOutTime: 0 }));
    else if (sobrevive(mob)) arrancar(mob, "cabeza", false);
    else animar(mob, "cabeza", "falta");
    a.ent = soltarParte(dim, cuello, COLUMNA_DE_PIE, undefined, a.colores);
    sonido(dim, "regeneracion.arrancar", cuello);
  }
  if (a.ent?.isValid && a.t < MOSTRAR) {
    // La columna sale a tirones: el cuerpo la va soltando vértebra por vértebra
    const sube = (Math.floor(jala * 5) / 5 * 0.6 + jala * 0.4) * (mini ? 0.8 : 1.12);
    intentar(() => a.ent.teleport(mas(cuello, 0, sube, 0), { rotation: { x: 0, y: p.getRotation().y + 180 } }));
    if (a.t % 4 === 0 && jala < 1) { sonido(dim, "regeneracion.vertebras", cuello, 0.9 + jala * 0.4, 0.7); sangrar(dim, cuello, 4); }
    if (a.t % 6 === 0) sangrar(dim, mas(cuello, 0, sube * 0.4, 0), 2);
  }
  if (a.t === FUERA && mob.isValid) {
    manchar(dim, base);
    sangrar(dim, cuello, 5);
    if (gore) for (let i = 0; i < 2; i++) soltarParte(dim, cuello, 3, { x: (Math.random() - 0.5) * 0.4, y: 0.25, z: (Math.random() - 0.5) * 0.4 });
    if (jugador && sobrevive(mob)) colapsar(mob, COLAPSO, "§cTe arrancaron la cabeza");
    else intentar(() => mob.applyDamage(1000, { cause: "entityAttack", damagingEntity: p }));
  }
  if (a.t < MOSTRAR) return false;
  intentar(() => {
    const pos = a.ent.location;
    a.ent.remove();
    soltarParte(dim, pos, COLUMNA, { x: frente.x * 0.35, y: 0.25, z: frente.z * 0.35 }, a.colores);
  });
  // Si la víctima sigue viva (por ejemplo, por un tótem), recupera la cabeza y el movimiento
  if (jugador && (vida(mob)?.currentValue ?? 0) > 0) soltar(a);
  return true;
}

// ---------- Pulso vital ----------
world.afterEvents.itemUse.subscribe(({ source: p, itemStack }) => {
  if (!ITEMS.includes(itemStack.typeId) || !activo(p)) return;
  const e = estado(p);
  if (e.colapso) return;
  if (itemStack.typeId === GARRA) { agarrar(p, e); return; }
  const clave = itemStack.typeId === BRAZO ? "brazazo" : "acelerar";
  const falta = (e.cd[clave] ?? 0) - ahora;
  if (falta > 0) { p.onScreenDisplay.setActionBar(`§7Espera ${(falta / 20).toFixed(1)} s`); return; }
  if (clave === "acelerar") {
    e.cd.acelerar = ahora + ACELERAR.cd;
    for (const x of e.perdidas.values()) x.vuelve = Math.min(x.vuelve, ahora + 1);
    const v = vida(p);
    if (v) v.setCurrentValue(Math.min(v.effectiveMax, v.currentValue + ACELERAR.cura));
    for (let i = 0; i < 4; i++) particula(p.dimension, "brote", mas(p.location, 0, 0.4 + i * 0.4, 0));
    sonido(p.dimension, "regeneracion.acelerar", p.location);
    return;
  }
  const brazo = ["brazo_i", "brazo_d"].find((x) => !e.perdidas.has(x));
  if (!brazo) { p.onScreenDisplay.setActionBar("§cNo te quedan brazos que lanzar"); return; }
  e.cd.brazazo = ahora + BRAZAZO.cd;
  arrancar(p, brazo, false);
  const dir = p.getViewDirection();
  const pos = mas(p.getHeadLocation(), dir.x, dir.y, dir.z);
  const ent = soltarParte(p.dimension, pos, 0, undefined, tinte(p, 0));
  if (ent) lanzados.push({ ent, p, pos, dir, lleva: 0 });
});

function moverLanzados() {
  for (let i = lanzados.length - 1; i >= 0; i--) {
    const l = lanzados[i];
    const fin = !l.ent.isValid || l.lleva > BRAZAZO.alcance || !intentar(() => {
      const dim = l.ent.dimension;
      const blanco = dim.getEntities({ location: mas(l.pos, 0, -0.8, 0), maxDistance: 1.7 })
        .find((x) => (x instanceof Player ? l.p.isValid && atacable(l.p, x) : true) && !x.typeId.startsWith(NS) && x.getComponent("minecraft:health") && !x.getComponent("minecraft:is_tamed"));
      if (blanco) {
        blanco.applyDamage(BRAZAZO.dano, { cause: "entityAttack", damagingEntity: l.p.isValid ? l.p : undefined });
        intentar(() => blanco.applyKnockback({ x: l.dir.x * 1.2, z: l.dir.z * 1.2 }, 0.4));
        return false;
      }
      if (dim.getBlockFromRay(l.pos, l.dir, { maxDistance: BRAZAZO.velocidad })) return false;
      const v = BRAZAZO.velocidad;
      l.pos = mas(l.pos, l.dir.x * v, l.dir.y * v, l.dir.z * v);
      l.lleva += v;
      l.ent.teleport(l.pos);
      if (ahora % 2 === 0) sangrar(dim, l.pos, 1);
      return true;
    });
    if (fin) lanzados.splice(i, 1); // cae al suelo y ahí se queda un rato
  }
}

// ---------- Ítem fijo ----------
function revisarItem(p) {
  const inv = p.getComponent("minecraft:inventory")?.container;
  if (!inv) return;
  const faltan = new Set(activo(p) ? ITEMS : []);
  faltan.delete(p.getComponent("minecraft:cursor_inventory")?.item?.typeId ?? ""); // lo está moviendo en el menú
  for (let i = 0; i < inv.size; i++) {
    const id = inv.getItem(i)?.typeId;
    if (id && ITEMS.includes(id) && !faltan.delete(id)) inv.setItem(i, undefined);
  }
  for (const id of faltan) {
    if (inv.emptySlotsCount === 0) return;
    const it = new ItemStack(id, 1);
    it.lockMode = ItemLockMode.inventory;
    it.keepOnDeath = true;
    inv.addItem(it);
  }
}

function restaurar(p) {
  const e = estado(p);
  for (const [x, d] of e.perdidas) { quitarHerida(d); animar(p, x, "crece"); }
  e.perdidas.clear();
  if (e.camara) { e.camara = 0; intentar(() => p.camera.clear()); }
  e.colapso = 0;
  permisos(p);
}

// ---------- Bucle ----------
system.runInterval(() => {
  ahora++;
  moverLanzados();
  for (let i = agarres.length - 1; i >= 0; i--) if (seguirAgarre(agarres[i])) agarres.splice(i, 1);
  if (ahora % 100 === 0) for (let i = tiradas.length - 1; i >= 0; i--) if (!tiradas[i].ent.isValid) tiradas.splice(i, 1);
  while (tiradas.length && ahora - tiradas[0].nace > DURAN) {
    const { ent } = tiradas.shift();
    intentar(() => { sangrar(ent.dimension, ent.location, 1); ent.remove(); });
  }
  // Las partes dejan un rastro mientras vuelan
  if (ahora % 3 === 0) for (const { ent, nace } of tiradas) if (ahora - nace < 18) intentar(() => sangrar(ent.dimension, ent.location, 1));
  for (const p of world.getAllPlayers()) {
    if (!p.isValid) continue;
    if (ahora % 20 === 0) intentar(() => revisarItem(p));
    if (!activo(p)) continue;
    const e = estado(p);
    if (e.camara && ahora >= e.camara) { e.camara = 0; intentar(() => p.camera.clear()); }
    if (e.colapso && ahora >= e.colapso) { e.colapso = 0; permisos(p); }
    moverHeridas(p, e);
    for (const [x, d] of e.perdidas) {
      if (d.crece) { seguirCreciendo(p, x, d); continue; }
      if (ahora >= d.vuelve) { crecer(p, x, d); continue; }
      const reciente = ahora - d.nace < 40;
      if (ahora % (reciente ? 5 : 12) === 0) sangrar(p.dimension, corte(p, x), reciente ? 2 : 1); // al principio sale a chorros
      if (ahora % 40 === 0) { animar(p, x, "falta"); manchar(p.dimension, corte(p, x)); } // para quien acaba de llegar
    }
    if (ahora % 10 === 0) efectos(p);
    if (ahora - e.herido > REGEN.espera && ahora % REGEN.cada === 0) intentar(() => {
      const v = vida(p);
      if (v && v.currentValue > 0 && v.currentValue < v.effectiveMax) v.setCurrentValue(Math.min(v.effectiveMax, v.currentValue + REGEN.puntos));
    });
  }
}, 1);

world.beforeEvents.playerLeave.subscribe(({ player }) => { const { id } = player; system.run(() => {
  for (const d of estados.get(id)?.perdidas.values() ?? []) quitarHerida(d);
  estados.delete(id);
}); });
world.afterEvents.playerSpawn.subscribe(({ player }) => { 
  // Al reaparecer, todos recuperan la cabeza y el movimiento
  animar(player, "cabeza", "listo");
  permisos(player);
  if (activo(player)) intentar(() => player.camera.clear());
 });
world.afterEvents.worldLoad.subscribe(() => { gore = world.getDynamicProperty(NS + "gore") !== false; });

// ---------- Comandos ----------
system.beforeEvents.startup.subscribe(({ customCommandRegistry: reg }) => {
  const base = { permissionLevel: CommandPermissionLevel.GameDirectors, cheatsRequired: false };
  const jugador = (origen, fn) => {
    const p = origen.sourceEntity;
    if (!(p instanceof Player)) return { status: CustomCommandStatus.Failure, message: "Úsalo como jugador." };
    system.run(() => fn(p));
    return { status: CustomCommandStatus.Success };
  };
  reg.registerCommand({ ...base, name: NS + "poder", description: "Activa la regeneración" }, (o) => jugador(o, (p) => {
    p.setDynamicProperty(NS + "activo", true);
    revisarItem(p);
    p.sendMessage("§eRegeneración activada.§r\n§7Pulso Vital: te regenera al instante.\nBrazo Arrojadizo: te arrancas un brazo y lo lanzas.\nGarra: arranca la cabeza de un zombi o jugador cercano.\nLas partes que caen se ven como Steve; cámbialas con /regeneracion:colores");
  }));
  reg.registerCommand({ ...base, name: NS + "quitar", description: "Te devuelve a la normalidad" }, (o) => jugador(o, (p) => {
    restaurar(p);
    p.setDynamicProperty(NS + "activo", undefined);
    revisarItem(p);
    p.sendMessage("Regeneración desactivada.");
  }));
  reg.registerEnum(NS + "parte", [...Object.keys(PARTES), "columna", "organos", "azar"]);
  reg.registerCommand({
    ...base, name: NS + "arrancar", description: "Pierde una parte, para probar", mandatoryParameters: [{ name: NS + "parte", type: CustomCommandParamType.Enum }],
  }, (o, x) => jugador(o, (p) => { if (activo(p)) { if (x === "azar") arrancarAlAzar(p, 1); else if (x === "columna") { if (arrancar(p, "cabeza", true, COLUMNA)) colapsar(p, COLAPSO, "§cTe arrancaron la cabeza"); } else if (x === "organos") { arrancar(p, "vientre"); lanzarOrganos(p.dimension, mas(p.location, 0, 1, 0), Object.keys(TIPO_ORGANO)); } else if (x in MITADES) partirYCaer(p, desde(p, undefined), x); else arrancar(p, x); } else p.sendMessage("Primero usa /regeneracion:poder"); }));
  reg.registerEnum(NS + "piel", PIELES);
  for (const x of ["camisa", "pantalon", "pelo"]) reg.registerEnum(NS + x, COLORES);
  reg.registerCommand({
    ...base, permissionLevel: CommandPermissionLevel.Any, name: NS + "colores", description: "Colores de tus partes caídas, para que se parezcan a tu skin",
    mandatoryParameters: ["piel", "camisa", "pantalon", "pelo"].map((x) => ({ name: NS + x, type: CustomCommandParamType.Enum })),
  }, (o, piel, camisa, pantalon, pelo) => jugador(o, (p) => {
    p.setDynamicProperty(NS + "aspecto", JSON.stringify({ piel: PIELES.indexOf(piel), camisa: COLORES.indexOf(camisa), pantalon: COLORES.indexOf(pantalon), pelo: COLORES.indexOf(pelo) }));
    p.sendMessage("Colores guardados.");
  }));
  reg.registerCommand({ ...base, permissionLevel: CommandPermissionLevel.Any, name: NS + "steve", description: "Tus partes caídas vuelven a verse como Steve" },
    (o) => jugador(o, (p) => { p.setDynamicProperty(NS + "aspecto", undefined); p.sendMessage("Listo: partes de Steve."); }));
  reg.registerEnum(NS + "opcion", ["si", "no"]);
  reg.registerCommand({
    ...base, name: NS + "sangre", description: "Activa o quita la sangre", mandatoryParameters: [{ name: NS + "opcion", type: CustomCommandParamType.Enum }],
  }, (o, x) => jugador(o, (p) => { gore = x === "si"; world.setDynamicProperty(NS + "gore", gore); p.sendMessage(gore ? "Sangre activada." : "Sangre desactivada: ahora sale polvo."); }));
});
