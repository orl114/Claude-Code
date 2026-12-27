// Dos Cielos - Escena final: los aros se elevan, crecen y se abren como una flor que frena al planeta
import { world, system, EasingType } from "@minecraft/server";
import { crearReto } from "./reto.js";
import { ESPERA, RESPLANDOR, TEXTOS } from "./ajustes.js";

const NS = "doscielos:";
// Momentos de la escena, en ticks (20 = 1 segundo)
const T = { juntar: 15, aros: 50, subida: 90, corona: 200, dorar: 230, falla: 335, caida: 430 };
const ROTURAS = [{ aro: 3, t: 362 }, { aro: 5, t: 380 }, { aro: 1, t: 396 }, { aro: 6, t: 410 }];
const GOLPES = [[0.3, 1], [0.6, 2.3], [0.88, 4]]; // [avance de la subida, tamaño]
const AROS = 7, PIEZAS = 14, ROCAS = 10;
const TAM = 4; // escala final: cada aro mide 28 bloques de ancho
const PASO = 3.5 * TAM * Math.sqrt(3); // distancia entre centros para que los hexágonos encajen
const RADIO_CORONA = 38;
// Alturas del punto más bajo del planeta. Solo se dibuja el casquete visible de una esfera de 640 bloques.
const ALTO_FLOR = 32, PLANETA_LEJOS = 125, PLANETA_CHOQUE = 40;
const ANCLA = 24; // la entidad se queda cerca y el modelo se dibuja más arriba, para que no se oculte por distancia
// Final del Heraldo del Alba, en ticks desde que el elegido llega al centro
const A = { sube: 30, empuje: RESPLANDOR + 60, final: RESPLANDOR + 240, destello: RESPLANDOR + 300, fin: RESPLANDOR + 400 };
/** @type {any} */
let escena;

const intentar = (fn) => { try { return fn(); } catch { return undefined; } };
const mas = (a, x, y, z) => ({ x: a.x + x, y: a.y + y, z: a.z + z });
const suave = (n) => { const t = Math.min(1, Math.max(0, n)); return t * t * (3 - 2 * t); };
const mezcla = (a, b, n) => ({ x: a.x + (b.x - a.x) * n, y: a.y + (b.y - a.y) * n, z: a.z + (b.z - a.z) * n });
/** En modo ligero salen la mitad de las partículas. */
const cuantas = (n) => (escena.ligera ? Math.ceil(n / 2) : n);

function crear(id, pos) {
  const ent = intentar(() => escena.dim.spawnEntity(NS + id, pos));
  if (ent) escena.entidades.push(ent);
  return ent;
}
const mover = (ent, pos) => intentar(() => ent?.teleport(pos));
const chispa = (id, pos) => intentar(() => escena.dim.spawnParticle(NS + id, pos));
const paraTodos = (fn) => { for (const p of escena.publico) if (p.isValid) intentar(() => fn(p)); };
const sonar = (id, pitch, volume = 1) => paraTodos((p) => p.playSound(id, { pitch, volume }));
const temblar = (fuerza, seg) => paraTodos((p) => p.runCommand(`camerashake add @s ${fuerza} ${seg} positional`));

function anillo(id, radio, alto, n, giro) {
  n = cuantas(n);
  for (let k = 0; k < n; k++) {
    const a = (k / n) * Math.PI * 2 + giro;
    chispa(id, mas(escena.centro, Math.cos(a) * radio, alto, Math.sin(a) * radio));
  }
}
function linea(id, a, b, n) {
  n = cuantas(n);
  for (let k = 0; k <= n; k++) {
    const q = mezcla(a, b, k / n);
    chispa(id, mas(q, Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5));
  }
}
/** Corta a una toma y la mueve despacio hasta su segundo punto. */
function toma(desde, hasta, mira, segundos) {
  paraTodos((q) => q.camera.setCamera("minecraft:free", { location: desde, facingLocation: mira }));
  escena.travelling = {
    en: escena.g + 3,
    fn: () => paraTodos((q) => q.camera.setCamera("minecraft:free", {
      location: hasta, facingLocation: mira, easeOptions: { easeTime: segundos, easeType: EasingType.InOutSine },
    })),
  };
}

function limpiarJugador(p) {
  intentar(() => p.camera.clear());
  intentar(() => p.runCommand("fog @s remove dc_escena"));
  intentar(() => p.runCommand("fog @s remove dc_alba"));
  intentar(() => p.runCommand("camerashake stop @s"));
  for (const s of ["ascenso", "expulsion", "rumor"]) intentar(() => p.runCommand(`stopsound @s doscielos.${s}`));
}

export function terminarEscena() {
  if (!escena) return;
  const e = escena;
  escena = undefined;
  for (const x of e.entidades) intentar(() => x.remove());
  for (const p of e.publico) if (p.isValid) limpiarJugador(p);
  if (e.fase === "alba" && e.elegido?.isValid) bajarElegido(e);
  e.alTerminar?.(e.resultado);
}
/** Devuelve al elegido al suelo, sin daño por caída. */
function bajarElegido(e) {
  intentar(() => e.elegido.addEffect("slow_falling", 100, { showParticles: false }));
  intentar(() => e.elegido.teleport(e.regreso));
}

/** Empieza la escena frente al jugador; si ya hay una, la detiene. */
export function alternarEscena(p, { ligera = false, roles = undefined, dificultad = "normal", centro = undefined, heraldo = undefined, alTerminar = undefined } = {}) {
  if (escena) { terminarEscena(); p.sendMessage("Se detuvo la escena."); return; }
  let v = p.getViewDirection();
  if (centro && Math.hypot(centro.x - p.location.x, centro.z - p.location.z) > 1) v = { x: centro.x - p.location.x, y: 0, z: centro.z - p.location.z };
  const l = Math.hypot(v.x, v.z);
  const f = l < 0.01 ? { x: 0, z: 1 } : { x: v.x / l, z: v.z / l };
  const base = centro ? { ...centro } : mas(p.location, f.x * 20, 0, f.z * 20);
  const suelo = intentar(() => p.dimension.getTopmostBlock({ x: base.x, z: base.z })?.y);
  if (!centro && suelo !== undefined && Math.abs(suelo + 1 - base.y) < 12) base.y = suelo + 1;
  escena = {
    dim: p.dimension, centro: base, origen: { ...p.location }, f, ligera, t: 0, g: 0, presion: 0, parches: [],
    entidades: [], aros: [], corona: [], rocas: [], trozos: [],
    fase: "subida", autor: heraldo ?? p, alTerminar, resultado: undefined, roles, dificultad,
    publico: p.dimension.getPlayers({ location: centro ?? p.location, maxDistance: centro ? 64 : 48 }),
  };
  escena.planeta = crear("escena_planeta", mas(base, 0, ANCLA, 0));
  if (!escena.planeta) {
    terminarEscena();
    p.sendMessage("§cNo se pudo crear la escena aquí. Prueba en otro lugar.");
    return;
  }
  paraTodos((q) => {
    q.addEffect("resistance", 1100, { amplifier: 4, showParticles: false });
    q.runCommand(`fog @s push ${NS}choque dc_escena`);
  });
  if (roles) {
    const h = { mas, mezcla, crear, mover, chispa, linea, sonar, temblar, paraTodos, intentar, petalo, romper, prop, alto: ALTO_FLOR,
      quitar: (x) => intentar(() => x.remove()), particula: (id, pos) => intentar(() => escena.dim.spawnParticle(id, pos)) };
    escena.reto = crearReto(escena, h, roles, dificultad);
    escena.reto.explicar();
  }
  sonar("doscielos.rumor", 0.8);
}

export const escenaActiva = () => !!escena;
export const retoActivo = () => !!escena?.reto && escena.t >= 225;
export const usarEnReto = (p, especial) => escena?.reto?.usar(p, especial) ?? false;

/** Lugar de cada aro en la flor: uno al centro y seis pétalos. */
function petalo(i) {
  const alto = ALTO_FLOR - escena.presion;
  if (i === 0) return mas(escena.centro, 0, alto, 0);
  const a = ((i - 1) / 6) * Math.PI * 2;
  const r = PASO;
  return mas(escena.centro, Math.sin(a) * r, alto, Math.cos(a) * r);
}

function prop(ent, nombre, valor) { intentar(() => { if (ent.getProperty(NS + nombre) !== valor) ent.setProperty(NS + nombre, valor); }); }
function ponerPlaneta(alto, lado = 0) {
  mover(escena.planeta, mas(escena.centro, lado, ANCLA, 0));
  prop(escena.planeta, "alto", Math.round((alto - ANCLA) * 10) / 10);
}

/** Rompe un aro: estalla en seis barras que salen volando y caen. */
function romper(i) {
  const a = escena.aros[i];
  if (!a || a.roto) return;
  a.roto = true;
  intentar(() => a.ent.remove());
  for (let k = 0; k < 6; k++) {
    const g = (k / 6) * Math.PI * 2;
    const pos = mas(a.pos, Math.sin(g) * 11.5, 0, Math.cos(g) * 11.5);
    escena.trozos.push({
      ent: crear("escena_fragmento", pos), pos,
      v: { x: Math.sin(g) * 0.25 + (Math.random() - 0.5) * 0.2, y: 0.15 + Math.random() * 0.3, z: Math.cos(g) * 0.25 + (Math.random() - 0.5) * 0.2 },
    });
    linea("chispa_cometa", a.pos, pos, 3);
  }
  sonar("doscielos.aro_rompe", 0.9 + Math.random() * 0.2);
  temblar(0.6, 1);
}

/** Punto relativo a la dirección de la escena: adelante, a un lado y hacia arriba. */
function en(p, adelante, lado, alto) {
  const { f } = escena;
  return mas(p, f.x * adelante + f.z * lado, alto, f.z * adelante - f.x * lado);
}
function camaras(t) {
  const { centro: c, origen: o } = escena;
  if (t === 0) toma(en(o, 5, 2.5, 1), en(o, 4, -2, 1.3), mas(o, 0, 1.8, 0), 4);
  if (t === 78) toma(en(c, -62, 14, 6), en(c, -54, -6, 10), mas(c, 0, 30, 0), 7);
  if (t === 225 && escena.reto) { paraTodos((p) => p.camera.clear()); return; }
  if (t === 225) toma(en(c, -20, 12, 2), en(c, -14, -12, 3), mas(c, 0, 34, 0), 5.5);
  if (t === T.falla + 6) toma(en(c, -34, 30, 12), en(c, -28, 36, 15), petalo(0), 4.5);
}

/** Gira la corona; cada parche se lleva seis piezas para cubrir su hueco. */
function moverCorona(cae) {
  const { centro: c, g } = escena;
  escena.corona.forEach((s, k) => {
    const n = suave((g - s.nace) / 30);
    const giro = s.a + (g - T.corona) * 0.025;
    s.pos = mas(c, Math.cos(giro) * (22 + (RADIO_CORONA - 22) * n), Math.max(0, (ALTO_FLOR - 1 - Math.min(0, escena.presion) + Math.sin(giro * 2) * 2.5) * n - cae), Math.sin(giro) * (22 + (RADIO_CORONA - 22) * n));
    const hueco = escena.parches[Math.floor(k / 6)];
    if (hueco) {
      const m = suave((g - hueco.desde - (k % 6) * 3) / 16);
      const a = ((k % 6) / 6) * Math.PI * 2;
      s.pos = mezcla(s.pos, mas(petalo(hueco.aro), Math.sin(a) * 11, -cae, Math.cos(a) * 11), m);
      s.pos.y = Math.max(c.y, s.pos.y);
      if (m > 0 && m < 1) chispa("chispa_metal", s.pos);
      if (m === 1 && !s.fija) { s.fija = true; sonar("doscielos.metal", 0.8 + (k % 6) * 0.1, 0.5); }
    }
    mover(s.ent, s.pos);
  });
}
function rayosDeCorona() {
  if (escena.g % (escena.ligera ? 10 : 5) !== 0) return;
  const s = escena.corona[Math.floor(Math.random() * escena.corona.length)];
  const a = escena.aros[Math.floor(Math.random() * AROS)];
  if (s && a && !a.roto) linea("chispa_metal", s.pos, a.pos, 9);
}
function aurora() {
  const { centro: c, g } = escena;
  if (g % (escena.ligera ? 8 : 4) !== 0) return;
  const a = g * 0.11;
  chispa(g % 16 < 8 ? "aurora_turquesa" : "aurora_violeta", mas(c, Math.cos(a) * 36, 20 + Math.sin(a * 1.7) * 8, Math.sin(a) * 36));
}
function caerTrozos() {
  escena.trozos = escena.trozos.filter((x) => {
    x.v.y -= 0.03;
    x.pos = mas(x.pos, x.v.x, x.v.y, x.v.z);
    if (x.pos.y > escena.centro.y - 1) { mover(x.ent, x.pos); return true; }
    chispa("polvo", mas(x.pos, 0, 1, 0));
    intentar(() => x.ent.remove());
    return false;
  });
}

/** Parte jugable: la línea de tiempo se detiene hasta que ganen o pierdan. */
function sostener() {
  const { reto, g } = escena;
  const abiertos = escena.aros.filter((a) => a.roto).length - escena.parches.length;
  const meta = 1 + abiertos * 2.2 + (1 - reto.carga / 100) * 1.5;
  escena.presion += (meta - escena.presion) * 0.03;
  ponerPlaneta(PLANETA_CHOQUE - escena.presion, Math.sin(g * 1.7) * (0.3 + abiertos * 0.2));
  if (g % 40 === 0) { temblar(0.08 + abiertos * 0.08, 1.5); sonar("doscielos.rumor", 0.9 + Math.random() * 0.2, 0.8); }
  escena.aros.forEach((a, i) => {
    if (a.roto) return;
    const f = a.mecha !== undefined ? 0.5 : 0.08;
    const pos = petalo(i);
    a.pos = mas(pos, (Math.random() - 0.5) * f, (Math.random() - 0.5) * f, (Math.random() - 0.5) * f);
    mover(a.ent, a.pos);
    if (a.mecha !== undefined && g % 3 === 0) chispa("alarma", mas(a.pos, 0, -1, 0));
  });
  moverCorona(0);
  rayosDeCorona();
  aurora();
  caerTrozos();
  if (!reto.tick()) return;
  reto.cerrar();
  caer();
}

/** La flor siempre cede: quedan tres aros y alguien tiene que llegar al centro. */
function caer() {
  const { reto } = escena;
  for (const i of [3, 5, 1, 6]) if (escena.aros.filter((a) => a.roto).length < 4) romper(i);
  escena.parches = [];
  for (const a of escena.aros) if (!a.roto) prop(a.ent, "inestable", true);
  if (!reto) { escena.elegido = escena.autor; empezarAlba(); return; }
  escena.fase = "espera";
  escena.desde = escena.g;
  escena.limite = ESPERA[escena.dificultad] * 20 + (reto.carga >= 100 ? 200 : 0);
  elegir();
}

/** El alba elige a alguien sin poder; si todos tienen, a cualquiera. */
function elegir() {
  const vivos = escena.publico.filter((p) => p.isValid && p.dimension.id === escena.dim.id);
  const libres = vivos.filter((p) => !escena.roles.rol(p));
  const grupo = libres.length ? libres : vivos;
  escena.elegido = grupo[Math.floor(Math.random() * grupo.length)];
  if (!escena.elegido) return;
  sonar("doscielos.elegido", 1);
  for (const p of vivos) {
    const soy = p === escena.elegido;
    intentar(() => p.onScreenDisplay.setTitle(soy ? "§eEl alba te eligió" : "§cLa flor está cediendo", {
      subtitle: soy ? "Corre al centro, bajo los aros" : `§e${escena.elegido.name}§r debe llegar al centro`,
      fadeInDuration: 4, stayDuration: 60, fadeOutDuration: 10,
    }));
  }
}

function aguantarAros(f) {
  escena.aros.forEach((a, i) => {
    if (a.roto) return;
    a.pos = mas(petalo(i), (Math.random() - 0.5) * f, (Math.random() - 0.5) * f, (Math.random() - 0.5) * f);
    mover(a.ent, a.pos);
    if (f > 0.2 && escena.g % 4 === i % 4) prop(a.ent, "cargado", Math.random() > 0.5);
  });
}

function esperar() {
  const { centro: c, g, limite } = escena;
  const n = g - escena.desde;
  if (!escena.elegido?.isValid) { elegir(); if (!escena.elegido) { terminarEscena(); return; } }
  escena.presion += (6 + 9 * (n / limite) - escena.presion) * 0.03;
  ponerPlaneta(PLANETA_CHOQUE - escena.presion, Math.sin(g * 1.7) * 0.6);
  aguantarAros(0.6);
  moverCorona(0);
  caerTrozos();
  if (n % 20 === 0) { temblar(0.25, 1); sonar("doscielos.alarma", 1, 0.8); }
  // Columna de luz que marca el centro
  if (g % 3 === 0) for (let y = 0; y < 26; y += escena.ligera ? 4 : 2) chispa("chispa_alba", mas(c, 0, y, 0));
  if (g % 5 === 0) anillo("chispa_alba", 2.5, 0.3, 10, g * 0.05);
  const q = escena.elegido.location;
  const dist = Math.hypot(q.x - c.x, q.z - c.z);
  if (n % 4 === 0) paraTodos((p) => p.onScreenDisplay.setActionBar(
    `§c${Math.ceil((limite - n) / 20)}s §8| §e${p === escena.elegido ? "Ve a la columna de luz" : `${p.name === escena.elegido.name ? "" : escena.elegido.name} va al centro`}: ${Math.round(dist)} bloques`));
  if (dist < 2.8 && Math.abs(q.y - c.y) < 8) { empezarAlba(); return; }
  if (n >= limite) { escena.fase = "derrota"; escena.desde = g; }
}

// ---------- Heraldo del Alba ----------
function empezarAlba() {
  escena.fase = "alba";
  escena.desde = escena.g;
  escena.base = escena.presion;
  escena.regreso = mas(escena.centro, 0, 0.1, 0);
  sonar("doscielos.ascenso", 1);
  paraTodos((p) => {
    p.addEffect("resistance", A.fin + 60, { amplifier: 4, showParticles: false });
    p.onScreenDisplay.setActionBar(" ");
  });
}

/** Cuánto han levantado al planeta: avanzan, ceden un poco y al final lo expulsan. */
function empuje(n) {
  const pasos = [[A.empuje, 0], [A.empuje + 30, 6], [A.empuje + 55, 2.5], [A.empuje + 95, 12], [A.empuje + 120, 12.5], [A.final - 12, 7.5], [A.final, 8], [A.destello, 46]];
  for (let i = 1; i < pasos.length; i++) {
    const [t0, y0] = pasos[i - 1], [t1, y1] = pasos[i];
    if (n < t1) return y0 + (y1 - y0) * (i === pasos.length - 1 ? ((Math.max(n, t0) - t0) / (t1 - t0)) ** 2 : suave((n - t0) / (t1 - t0)));
  }
  return 46;
}

function camarasAlba(n) {
  const { centro: c } = escena;
  const flor = ALTO_FLOR - escena.base;
  if (n === 0) toma(en(c, -7, 3, 0.8), en(c, -6, -3, 1.6), mas(c, 0, 2, 0), 4.5);
  if (n === 92) toma(en(c, -15, 12, 3), en(c, -17, 5, 6), mas(c, 0, flor - 6, 0), 4);
  if (n === RESPLANDOR - 12) toma(en(c, -13, 0, flor - 8), en(c, -20, 3, flor - 11), mas(c, 0, flor - 3, 0), 3.2);
  if (n === A.empuje) toma(en(c, -72, 16, 9), en(c, -66, -4, 12), mas(c, 0, 32, 0), 5);
  if (n === A.final - 8) toma(en(c, -12, -9, 2), en(c, -9, -4, 2), mas(c, 0, 40, 0), 3);
  if (n === A.final + 58) toma(en(c, -78, -10, 12), en(c, -84, 8, 16), mas(c, 0, 46, 0), 8);
}

function alba() {
  const { centro: c, g, elegido } = escena;
  const n = g - escena.desde;
  if (!elegido?.isValid) { terminarEscena(); return; }
  camarasAlba(n);
  const luz = n >= RESPLANDOR;

  escena.presion = escena.base + (luz ? -suave((n - RESPLANDOR) / 40) * escena.base * 0.6 - empuje(n) : 2 * suave(n / RESPLANDOR));
  const fuga = n > A.destello - 50 ? ((n - A.destello + 50) / 50) ** 2 * 90 : 0;
  if (n < A.destello) ponerPlaneta(PLANETA_CHOQUE - escena.presion + fuga, Math.sin(g * 1.7) * (luz ? 0.35 : 0.6));

  // El elegido se eleva despacio hasta el aro central y luego empuja con él
  const tope = ALTO_FLOR - escena.presion - 4;
  const bajada = suave((n - A.destello - 10) / (A.fin - A.destello - 20));
  const y = n < A.destello ? 0.1 + (tope - 0.1) * suave((n - A.sube) / (RESPLANDOR - A.sube - 8)) : 0.1 + (tope - 0.1) * (1 - bajada);
  const lugar = mas(c, 0, y, 0);
  const yaw = Math.atan2(-escena.f.x, escena.f.z) * (180 / Math.PI) + 180; // de frente a la cámara
  intentar(() => elegido.teleport(lugar, { rotation: { x: luz && n < A.destello ? -50 : -15, y: yaw } }));

  // Resplandor
  if (!luz) {
    if (n > A.sube && g % 3 === 0) {
      const a = g * 0.25, r = 1.6 * (1 - n / RESPLANDOR) + 0.5;
      chispa("chispa_alba", mas(lugar, Math.cos(a) * r, 0.6, Math.sin(a) * r));
      chispa("chispa_alba", mas(lugar, -Math.cos(a) * r, 1.2, -Math.sin(a) * r));
    }
    if (n % 24 === 0) temblar(0.2 + n / 900, 1);
    aguantarAros(0.6);
  }
  if (n === RESPLANDOR - 4) paraTodos((p) => p.camera.fade({
    fadeColor: { red: 1, green: 0.93, blue: 0.62 }, fadeTime: { fadeInTime: 0.2, holdTime: 0.1, fadeOutTime: 1.1 },
  }));
  if (n === RESPLANDOR) {
    sonar("doscielos.resplandor", 1);
    escena.halo = crear("escena_alba", mas(lugar, 0, 1.1, 0));
    prop(escena.halo, "tam", 1);
    paraTodos((p) => {
      p.runCommand("fog @s remove dc_escena");
      p.runCommand(`fog @s push ${NS}amanecer dc_alba`);
      p.onScreenDisplay.setTitle(TEXTOS.heraldo, { fadeInDuration: 6, stayDuration: 34, fadeOutDuration: 14 });
    });
    temblar(0.6, 1);
    escena.parches = [];
    for (const a of escena.aros) if (!a.roto) { prop(a.ent, "inestable", false); prop(a.ent, "cargado", true); }
  }
  if (luz) {
    // Los aros rotos renacen hechos de luz
    escena.aros.forEach((a, i) => {
      if (a.roto && n >= RESPLANDOR + 12 + i * 5) {
        a.roto = false;
        a.ent = crear("escena_aro", petalo(i));
        prop(a.ent, "cargado", true);
        prop(a.ent, "tam", TAM);
        for (let k = cuantas(10); k > 0; k--) chispa("chispa_alba", mas(petalo(i), Math.cos(k) * 12, 0, Math.sin(k) * 12));
      }
    });
    if (n < A.destello) aguantarAros(n < A.final ? 0.18 : 0.05);
    mover(escena.halo, mas(lugar, 0, 1.1, 0));
    if ([A.empuje, A.empuje + 55].includes(n)) sonar("doscielos.empuje", n === A.empuje ? 1 : 0.9);
    if (n === A.empuje) prop(escena.halo, "tam", 1.7);
    if (n === A.final) { sonar("doscielos.expulsion", 1); prop(escena.halo, "tam", 3); temblar(0.7, 2); }
    if (n === A.destello + 15) prop(escena.halo, "tam", 0.6);
    if (n === A.fin - 25) prop(escena.halo, "tam", 0);
    if (g % (escena.ligera ? 6 : 3) === 0) chispa("luz_alba", mas(lugar, 0, 1, 0));
    if (n < A.destello) {
      if (n % 4 === 0) linea("chispa_alba", mas(lugar, 0, 2, 0), petalo(1 + (n / 4) % 6), 7);
      if ([A.empuje, A.empuje + 48, A.final].includes(n)) escena.ondaEn = n;
      const o = n - (escena.ondaEn ?? -99);
      if (o >= 0 && o < 16 && o % 2 === 0) anillo("chispa_alba", 4 + o * 2.4, ALTO_FLOR - escena.presion + 2, 24, o);
      if (n % 30 === 0) temblar(0.3, 1);
    }
  }
  moverCorona(n > A.destello ? (n - A.destello) ** 2 * 0.012 : 0);
  caerTrozos();
  rocas(n > A.destello ? n - A.destello : 0);

  if (n === A.destello - 5) paraTodos((p) => p.camera.fade({
    fadeColor: { red: 1, green: 0.97, blue: 0.82 }, fadeTime: { fadeInTime: 0.25, holdTime: 0.2, fadeOutTime: 1.4 },
  }));
  if (n === A.destello) {
    escena.resultado = "victoria";
    sonar("doscielos.calma", 1);
    prop(escena.planeta, "oculto", true);
    for (const a of escena.aros) if (!a.roto) prop(a.ent, "tam", 0);
    paraTodos((p) => p.onScreenDisplay.setTitle(TEXTOS.victoria, { subtitle: TEXTOS.victoriaSub, fadeInDuration: 10, stayDuration: 40, fadeOutDuration: 15 }));
  }
  if (n >= A.destello && n < A.fin - 20 && n % 3 === 0) for (let k = cuantas(4); k > 0; k--) {
    const a = Math.random() * 6.28, r = Math.sqrt(Math.random()) * 30;
    chispa("lluvia_cristal", mas(c, Math.cos(a) * r, ALTO_FLOR, Math.sin(a) * r));
  }
  if (n >= A.fin) terminarEscena();
}

/** Rocas que flotan; `caen` son los ticks desde que se liberó la gravedad. */
function rocas(caen) {
  for (const r of escena.rocas) mover(r.ent, mas(r.pos, 0, Math.max(0, Math.min(14, (escena.g - r.nace) * 0.045) - caen ** 2 * 0.02), 0));
}

/** La flor se deshace y el planeta cae. No rompe bloques ni mata a nadie. */
function derrota() {
  const n = escena.g - escena.desde;
  if (n % 5 === 0) romper(n / 5);
  if (n === 1) { sonar("doscielos.choque", 1); temblar(0.8, 3); }
  ponerPlaneta(PLANETA_CHOQUE - escena.presion - 30 * suave(n / 75));
  moverCorona(n * n * 0.012);
  caerTrozos();
  if (n === 60) paraTodos((p) => p.camera.fade({
    fadeColor: { red: 0.75, green: 0.25, blue: 0.2 }, fadeTime: { fadeInTime: 0.6, holdTime: 0.8, fadeOutTime: 1.5 },
  }));
  if (n === 85) {
    escena.resultado = "derrota";
    paraTodos((p) => p.onScreenDisplay.setTitle(TEXTOS.derrota, { subtitle: TEXTOS.derrotaSub, fadeInDuration: 5, stayDuration: 60, fadeOutDuration: 15 }));
    terminarEscena();
  }
}

function avanzar() {
  if (!escena) return;
  if (!escena.publico.some((p) => p.isValid) || !escena.planeta.isValid) { terminarEscena(); return; }
  escena.g++;
  if (escena.travelling?.en === escena.g) { escena.travelling.fn(); escena.travelling = undefined; }
  if (escena.fase === "alba") { alba(); return; }
  if (escena.fase === "espera") { esperar(); return; }
  if (escena.fase === "derrota") { derrota(); return; }
  if (escena.reto?.fase === "sostener") { sostener(); return; }
  if (escena.reto && escena.t === T.falla) { escena.reto.empezar(); return; }
  const { centro: c, t } = escena;
  // El planeta gana terreno y la flor no aguanta
  escena.presion = 10 * suave((t - T.falla) / 90);
  const peligro = t >= T.falla;
  camaras(t);

  // Planeta: baja, choca contra la flor y se agrieta
  const alto = PLANETA_LEJOS + (PLANETA_CHOQUE - PLANETA_LEJOS) * suave(t / T.dorar);
  const tiembla = t >= T.dorar ? Math.sin(t * 1.7) * 0.3 : 0;
  ponerPlaneta(alto - escena.presion, tiembla * (peligro ? 2.5 : 1));
  if (t === T.dorar) {
    intentar(() => escena.planeta.setProperty(NS + "agrietado", true));
    sonar("doscielos.choque", 1);
    temblar(0.5, 1);
  }
  if (peligro && t % 10 === 0) temblar(0.25 + escena.presion * 0.05, 0.6);
  if (peligro && t % 14 === 0) sonar("doscielos.alarma", 1, 0.7);
  if (t % 40 === 0) { temblar(0.12 + t / 1800, 2); sonar("doscielos.rumor", 0.9 + Math.random() * 0.2, 0.8); }

  // Rocas y polvo que se levantan del suelo
  if (t >= 30 && t % 12 === 0 && escena.rocas.length < ROCAS) {
    const a = escena.rocas.length * 2.4, r = 7 + (escena.rocas.length % 4) * 4;
    const pos = mas(c, Math.cos(a) * r, -1, Math.sin(a) * r);
    escena.rocas.push({ ent: crear("escena_roca", pos), pos, nace: t });
  }
  rocas(0);
  if (t % 4 === 0) {
    const a = Math.random() * 6.28, r = Math.random() * 18;
    chispa("polvo", mas(c, Math.cos(a) * r, 0.3, Math.sin(a) * r));
  }

  // Aros: se juntan alrededor del jugador girando cada vez más rápido
  if (t === T.juntar) {
    for (let i = 0; i < AROS; i++) {
      const ent = crear("escena_aro", mas(escena.origen, 0, 1.4, 0));
      intentar(() => ent.setProperty(NS + "gira", true));
      escena.aros.push({ ent, nace: T.aros + i * 14, golpe: 0 });
    }
    sonar("doscielos.aros_giran", 1);
  }
  escena.aros.forEach((a, i) => {
    if (a.roto) return;
    const n = Math.min(1, (t - a.nace) / T.subida);
    const meta = petalo(i);
    const e = t - T.juntar;
    const vuelta = (i / AROS) * Math.PI * 2 + e * e * 0.004;
    const salida = mas(escena.origen, Math.cos(vuelta) * 1.6, 1.4, Math.sin(vuelta) * 1.6);
    let pos = meta;
    if (n < 0) pos = salida;
    else if (n < 1) {
      if (t === a.nace) {
        a.salida = salida;
        sonar("doscielos.aro_lanza", 0.8 + i * 0.08);
        linea("chispa_cometa", salida, mas(salida, 0, 5, 0), 6);
      }
      // Arranca de golpe y frena al ganar tamaño
      const avance = 1 - (1 - n) ** 2.6;
      const radio = Math.sin(n * Math.PI) * 13;
      const giro = avance * Math.PI * 3 + i * 0.9;
      pos = mas(mezcla(a.salida, meta, avance), Math.cos(giro) * radio, 0, Math.sin(giro) * radio);
      if (t % (escena.ligera ? 4 : 2) === 0) chispa("chispa_cometa", pos);
    } else if (!a.lista) {
      a.lista = true;
      intentar(() => a.ent.setProperty(NS + "gira", false));
      sonar("doscielos.aro_encaja", 0.8 + i * 0.1, 0.5);
    }
    // Crece en tres golpes
    if (a.golpe < GOLPES.length && n >= GOLPES[a.golpe][0]) {
      const tam = GOLPES[a.golpe++][1];
      intentar(() => a.ent.setProperty(NS + "tam", tam));
      sonar("doscielos.aro_crece", 1.5 - a.golpe * 0.3, 0.6);
      if (a.golpe === GOLPES.length) temblar(0.15, 0.4);
      for (let k = cuantas(8); k > 0; k--) chispa("chispa_cometa", mas(pos, Math.cos(k) * tam * 3, 0, Math.sin(k) * tam * 3));
    }
    // A punto de fallar: vibran y la luz parpadea
    if (peligro) {
      const f = 0.1 + escena.presion * 0.07;
      pos = mas(pos, (Math.random() - 0.5) * f, (Math.random() - 0.5) * f, (Math.random() - 0.5) * f);
      if (t % 4 === i % 4) intentar(() => a.ent.setProperty(NS + "cargado", Math.random() > 0.45));
      if (t % 9 === i) chispa("chispa_cometa", pos);
    }
    if (t === T.falla) intentar(() => a.ent.setProperty(NS + "inestable", true));
    a.pos = pos;
    mover(a.ent, pos);
  });
  for (const x of ROTURAS) {
    if (t === x.t - 14) sonar("doscielos.metal", 0.5);
    if (t === x.t) romper(x.aro);
  }
  caerTrozos();

  // Corona de metal: se arma alrededor y suelta rayos cobrizos hacia los pétalos
  if (t >= T.corona && (t - T.corona) % 5 === 0 && escena.corona.length < PIEZAS) {
    const a = (escena.corona.length / PIEZAS) * Math.PI * 2;
    escena.corona.push({ ent: crear("escena_soporte", mas(c, Math.cos(a) * 22, 0, Math.sin(a) * 22)), nace: escena.g, a });
  }
  moverCorona(0);
  if (t > T.dorar) rayosDeCorona();
  const turno = (t - T.dorar) / 14;
  if (Number.isInteger(turno) && turno >= 1 && turno <= AROS) {
    intentar(() => escena.aros[turno - 1].ent.setProperty(NS + "cargado", true));
    sonar("doscielos.metal", 0.7 + turno * 0.1, 0.5);
    sonar("doscielos.aro_encaja", 0.7 + turno * 0.12);
  }

  // Auroras alrededor de la flor
  if (t > T.aros) aurora();

  escena.t++;
  if (escena.t > T.caida) caer();
}

system.runInterval(avanzar, 1);
// Por si alguien salió a mitad de la escena, al volver recupera su cámara y su cielo.
world.afterEvents.playerSpawn.subscribe(({ player, initialSpawn }) => { if (initialSpawn) limpiarJugador(player); });
