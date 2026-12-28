// Regeneración - Tu personaje pierde partes, sangra y las vuelve a crecer. No cambia tu skin.
import {
  world, system, Player, ItemStack, ItemLockMode, InputPermissionCategory,
  CommandPermissionLevel, CustomCommandParamType, CustomCommandStatus,
} from "@minecraft/server";
import { REGEN, CRECER, PERDIDA, INMORTAL, COLAPSO, ACELERAR, BRAZAZO, MAX_PARTES, DURAN, SIN_SANGRE } from "./ajustes.js";

const NS = "regeneracion:";
const PULSO = NS + "pulso";
/** tipo: modelo de la parte; lado: metros a la derecha; alto: altura del corte. */
const PARTES = {
  brazo_d: { tipo: 0, lado: 0.35, alto: 1.35, nombre: "brazo derecho" },
  brazo_i: { tipo: 0, lado: -0.35, alto: 1.35, nombre: "brazo izquierdo" },
  pierna_d: { tipo: 1, lado: 0.13, alto: 0.75, nombre: "pierna derecha" },
  pierna_i: { tipo: 1, lado: -0.13, alto: 0.75, nombre: "pierna izquierda" },
  cabeza: { tipo: 2, lado: 0, alto: 1.5, nombre: "cabeza" },
};
const PIELES = ["muy_clara", "clara", "media", "morena", "oscura", "muy_oscura"];
const COLORES = ["blanco", "gris_claro", "gris", "negro", "cafe", "rojo", "naranja", "amarillo", "lima", "verde", "cian", "celeste", "azul", "morado", "magenta", "rosa"];
/** Colores de las partes que caen; cada jugador puede cambiar los suyos. */
const ASPECTO = { piel: 3, camisa: 1, pantalon: 2, pelo: 3 };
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
  if (!e) { e = { perdidas: new Map(), herido: -999, colapso: 0, cd: {} }; estados.set(p.id, e); }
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
  const g = (p.getRotation().y * Math.PI) / 180;
  return mas(p.location, -Math.cos(g) * lado, p.isSneaking ? alto - 0.25 : alto, -Math.sin(g) * lado);
}

// ---------- Partes ----------
function aspecto(p) {
  const texto = p.getDynamicProperty(NS + "aspecto");
  return typeof texto === "string" ? { ...ASPECTO, ...JSON.parse(texto) } : ASPECTO;
}
/** Piel y color de tela (o de pelo) que lleva cada tipo de parte. */
function tinte(p, tipo) {
  const a = aspecto(p);
  return { piel: a.piel, color: [a.camisa, a.pantalon, a.pelo][tipo] };
}
function soltarParte(dim, pos, tipo, impulso, colores) {
  while (tiradas.length >= MAX_PARTES) intentar(() => tiradas.shift()?.ent.remove());
  const ent = intentar(() => dim.spawnEntity(NS + "parte", pos));
  if (!ent) return undefined;
  intentar(() => {
    ent.setProperty(NS + "tipo", tipo);
    if (colores) { ent.setProperty(NS + "piel", colores.piel); ent.setProperty(NS + "color", colores.color); }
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

function arrancar(p, parte, volar = true) {
  const e = estado(p);
  if (e.perdidas.has(parte)) return false;
  e.perdidas.set(parte, { vuelve: ahora + CRECER[parte] });
  animar(p, parte, "falta");
  const pos = corte(p, parte);
  sangrar(p.dimension, pos, 5);
  manchar(p.dimension, pos);
  sonido(p.dimension, "regeneracion.arrancar", pos, 0.9 + Math.random() * 0.3);
  if (volar) soltarParte(p.dimension, pos, PARTES[parte].tipo, { x: (Math.random() - 0.5) * 0.7, y: 0.35 + Math.random() * 0.25, z: (Math.random() - 0.5) * 0.7 }, tinte(p, PARTES[parte].tipo));
  permisos(p);
  return true;
}
function arrancarAlAzar(p, n, opciones = Object.keys(PARTES)) {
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
function crecer(p, parte) {
  estado(p).perdidas.delete(parte);
  animar(p, parte, "crece");
  const pos = corte(p, parte);
  particula(p.dimension, "brote", pos);
  sangrar(p.dimension, pos, 1);
  sonido(p.dimension, "regeneracion.crecer", pos, 0.9 + Math.random() * 0.2);
  permisos(p);
}
/** Sin las dos piernas no se puede saltar; durante el colapso, tampoco caminar. */
function permisos(p) {
  const e = estado(p);
  const cojo = e.perdidas.has("pierna_d") && e.perdidas.has("pierna_i");
  intentar(() => p.inputPermissions.setPermissionCategory(InputPermissionCategory.Jump, !cojo && !e.colapso));
  intentar(() => p.inputPermissions.setPermissionCategory(InputPermissionCategory.LateralMovement, !e.colapso));
}
function efectos(p) {
  const f = estado(p).perdidas;
  const dar = (id, amplifier) => intentar(() => p.addEffect(id, 30, { amplifier, showParticles: false }));
  const brazos = Number(f.has("brazo_d")) + Number(f.has("brazo_i"));
  const piernas = Number(f.has("pierna_d")) + Number(f.has("pierna_i"));
  if (brazos) { dar("mining_fatigue", brazos - 1); if (f.has("brazo_d")) dar("weakness", brazos - 1); }
  if (piernas) dar("slowness", piernas === 2 ? 3 : 1);
  if (f.has("cabeza")) dar("blindness", 0);
}

// ---------- Daño ----------
const vida = (p) => p.getComponent("minecraft:health");

function colapsar(p) {
  const e = estado(p);
  e.colapso = ahora + COLAPSO;
  e.herido = ahora;
  intentar(() => vida(p)?.setCurrentValue(2));
  intentar(() => p.addEffect("resistance", COLAPSO + 20, { amplifier: 4, showParticles: false }));
  intentar(() => p.extinguishFire(true));
  permisos(p);
  for (let i = 0; i < 3; i++) sangrar(p.dimension, mas(p.location, 0, 0.5 + i * 0.4, 0), 5);
  manchar(p.dimension, p.location);
  intentar(() => p.onScreenDisplay.setTitle("§cEso debió matarte", { subtitle: "§7Tu cuerpo se está rearmando", fadeInDuration: 2, stayDuration: COLAPSO - 20, fadeOutDuration: 10 }));
}

world.beforeEvents.entityHurt.subscribe((ev) => {
  const p = ev.hurtEntity;
  if (!(p instanceof Player) || !activo(p)) return;
  const { damage } = ev;
  const cause = String(ev.damageSource.cause);
  if (SIN_REMEDIO.has(cause)) return;
  const mortal = INMORTAL && damage >= (vida(p)?.currentValue ?? 20);
  if (mortal) ev.cancel = true;
  system.run(() => {
    if (!p.isValid) return;
    estado(p).herido = ahora;
    if (EXPLOSION.has(cause)) arrancarAlAzar(p, damage >= PERDIDA.explosionFuerte || mortal ? 2 : 1);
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
  if (e instanceof Player) { restaurar(e); return; }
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

// ---------- Pulso vital ----------
world.afterEvents.itemUse.subscribe(({ source: p, itemStack }) => {
  if (itemStack.typeId !== PULSO || !activo(p)) return;
  const e = estado(p);
  if (e.colapso) return;
  const clave = p.isSneaking ? "brazazo" : "acelerar";
  const falta = (e.cd[clave] ?? 0) - ahora;
  if (falta > 0) { p.onScreenDisplay.setActionBar(`§7Espera ${(falta / 20).toFixed(1)} s`); return; }
  if (clave === "acelerar") {
    e.cd.acelerar = ahora + ACELERAR.cd;
    for (const x of e.perdidas.values()) x.vuelve = Math.min(x.vuelve, ahora + 20);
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
        .find((x) => !(x instanceof Player) && !x.typeId.startsWith(NS) && x.getComponent("minecraft:health") && !x.getComponent("minecraft:is_tamed"));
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
  let hay = !activo(p) || p.getComponent("minecraft:cursor_inventory")?.item?.typeId === PULSO;
  for (let i = 0; i < inv.size; i++) {
    if (inv.getItem(i)?.typeId !== PULSO) continue;
    if (hay) inv.setItem(i, undefined);
    hay = true;
  }
  if (hay || inv.emptySlotsCount === 0) return;
  const it = new ItemStack(PULSO, 1);
  it.lockMode = ItemLockMode.inventory;
  it.keepOnDeath = true;
  inv.addItem(it);
}

function restaurar(p) {
  const e = estado(p);
  for (const x of e.perdidas.keys()) animar(p, x, "crece");
  e.perdidas.clear();
  e.colapso = 0;
  permisos(p);
}

// ---------- Bucle ----------
system.runInterval(() => {
  ahora++;
  moverLanzados();
  while (tiradas.length && ahora - tiradas[0].nace > DURAN) {
    const { ent } = tiradas.shift();
    intentar(() => { sangrar(ent.dimension, ent.location, 1); ent.remove(); });
  }
  for (const p of world.getAllPlayers()) {
    if (!p.isValid) continue;
    if (ahora % 20 === 0) intentar(() => revisarItem(p));
    if (!activo(p)) continue;
    const e = estado(p);
    if (e.colapso && ahora >= e.colapso) { e.colapso = 0; permisos(p); }
    for (const [x, d] of e.perdidas) {
      if (ahora >= d.vuelve) { crecer(p, x); continue; }
      if (ahora % 12 === 0) sangrar(p.dimension, corte(p, x), 1);
      if (ahora % 40 === 0) { animar(p, x, "falta"); manchar(p.dimension, corte(p, x)); } // para quien acaba de llegar
    }
    if (ahora % 10 === 0) efectos(p);
    if (ahora - e.herido > REGEN.espera && ahora % REGEN.cada === 0) intentar(() => {
      const v = vida(p);
      if (v && v.currentValue > 0 && v.currentValue < v.effectiveMax) v.setCurrentValue(Math.min(v.effectiveMax, v.currentValue + REGEN.puntos));
    });
  }
}, 1);

world.beforeEvents.playerLeave.subscribe(({ player }) => { const { id } = player; system.run(() => estados.delete(id)); });
world.afterEvents.playerSpawn.subscribe(({ player }) => { if (activo(player)) permisos(player); });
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
    p.sendMessage("§eRegeneración activada.§r\n§7Pulso Vital: usar = regenerarte al instante; agachado + usar = lanzar un brazo.\nElige los colores de tu personaje con /regeneracion:colores");
  }));
  reg.registerCommand({ ...base, name: NS + "quitar", description: "Te devuelve a la normalidad" }, (o) => jugador(o, (p) => {
    restaurar(p);
    p.setDynamicProperty(NS + "activo", undefined);
    revisarItem(p);
    p.sendMessage("Regeneración desactivada.");
  }));
  reg.registerEnum(NS + "parte", [...Object.keys(PARTES), "azar"]);
  reg.registerCommand({
    ...base, name: NS + "arrancar", description: "Pierde una parte, para probar", mandatoryParameters: [{ name: NS + "parte", type: CustomCommandParamType.Enum }],
  }, (o, x) => jugador(o, (p) => { if (activo(p)) { if (x === "azar") arrancarAlAzar(p, 1); else arrancar(p, x); } else p.sendMessage("Primero usa /regeneracion:poder"); }));
  reg.registerEnum(NS + "piel", PIELES);
  for (const x of ["camisa", "pantalon", "pelo"]) reg.registerEnum(NS + x, COLORES);
  reg.registerCommand({
    ...base, permissionLevel: CommandPermissionLevel.Any, name: NS + "colores", description: "Colores de tus partes caídas, para que se parezcan a tu skin",
    mandatoryParameters: ["piel", "camisa", "pantalon", "pelo"].map((x) => ({ name: NS + x, type: CustomCommandParamType.Enum })),
  }, (o, piel, camisa, pantalon, pelo) => jugador(o, (p) => {
    p.setDynamicProperty(NS + "aspecto", JSON.stringify({ piel: PIELES.indexOf(piel), camisa: COLORES.indexOf(camisa), pantalon: COLORES.indexOf(pantalon), pelo: COLORES.indexOf(pelo) }));
    p.sendMessage("Colores guardados.");
  }));
  reg.registerEnum(NS + "opcion", ["si", "no"]);
  reg.registerCommand({
    ...base, name: NS + "sangre", description: "Activa o quita la sangre", mandatoryParameters: [{ name: NS + "opcion", type: CustomCommandParamType.Enum }],
  }, (o, x) => jugador(o, (p) => { gore = x === "si"; world.setDynamicProperty(NS + "gore", gore); p.sendMessage(gore ? "Sangre activada." : "Sangre desactivada: ahora sale polvo."); }));
});
