// Dos Cielos - Escena final: los aros se elevan, crecen y se abren como una flor que frena al planeta
import { world, system, EasingType } from "@minecraft/server";
import { crearReto } from "./reto.js";

const NS = "doscielos:";
// Momentos de la escena, en ticks (20 = 1 segundo)
const T = {
  juntar: 15, aros: 50, subida: 90, corona: 200, dorar: 230,
  falla: 335, reparar: 420, cierre: 475, onda: 495, destello: 585, fin: 670,
};
const ROTURAS = [{ aro: 3, t: 368 }, { aro: 5, t: 396 }]; // pétalos que se rompen
const GOLPES = [[0.3, 0.6], [0.6, 1.4], [0.88, 2.4]]; // [avance de la subida, tamaño]
const AROS = 7, PIEZAS = 14, ROCAS = 10;
const TAM = 2.4; // escala final de cada aro
const PASO = 3.5 * TAM * Math.sqrt(3); // distancia entre centros para que los hexágonos encajen
const ALTO_FLOR = 26, PLANETA_LEJOS = 150, PLANETA_CHOQUE = 93; // el planeta mide 120 bloques de ancho
const ANCLA = 24; // la entidad se queda cerca y el modelo se dibuja más arriba, para que no se oculte por distancia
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
    en: escena.t + 3,
    fn: () => paraTodos((q) => q.camera.setCamera("minecraft:free", {
      location: hasta, facingLocation: mira, easeOptions: { easeTime: segundos, easeType: EasingType.InOutSine },
    })),
  };
}

function limpiarJugador(p) {
  intentar(() => p.camera.clear());
  intentar(() => p.runCommand("fog @s remove dc_escena"));
  intentar(() => p.runCommand("camerashake stop @s"));
}

export function terminarEscena() {
  if (!escena) return;
  const e = escena;
  escena = undefined;
  for (const x of e.entidades) intentar(() => x.remove());
  for (const p of e.publico) if (p.isValid) limpiarJugador(p);
}

/** Empieza la escena frente al jugador; si ya hay una, la detiene. */
export function alternarEscena(p, { ligera = false, roles = undefined, dificultad = "normal" } = {}) {
  if (escena) { terminarEscena(); p.sendMessage("Se detuvo la escena."); return; }
  const v = p.getViewDirection();
  const l = Math.hypot(v.x, v.z);
  const f = l < 0.01 ? { x: 0, z: 1 } : { x: v.x / l, z: v.z / l };
  const base = mas(p.location, f.x * 20, 0, f.z * 20);
  const suelo = intentar(() => p.dimension.getTopmostBlock({ x: base.x, z: base.z })?.y);
  if (suelo !== undefined && Math.abs(suelo + 1 - base.y) < 12) base.y = suelo + 1;
  escena = {
    dim: p.dimension, centro: base, origen: { ...p.location }, f, ligera, t: 0, g: 0, presion: 0, parches: [],
    entidades: [], aros: [], corona: [], rocas: [], trozos: [],
    publico: p.dimension.getPlayers({ location: p.location, maxDistance: 48 }),
  };
  escena.planeta = crear("escena_planeta", mas(base, 0, ANCLA, 0));
  if (!escena.planeta) {
    terminarEscena();
    p.sendMessage("§cNo se pudo crear la escena aquí. Prueba en otro lugar.");
    return;
  }
  paraTodos((q) => {
    q.addEffect("resistance", T.fin + 40, { amplifier: 4, showParticles: false });
    q.runCommand(`fog @s push ${NS}choque dc_escena`);
  });
  if (roles) {
    const h = { mas, mezcla, crear, mover, chispa, linea, sonar, temblar, paraTodos, intentar, petalo, romper, prop, alto: ALTO_FLOR,
      quitar: (x) => intentar(() => x.remove()), particula: (id, pos) => intentar(() => escena.dim.spawnParticle(id, pos)) };
    escena.reto = crearReto(escena, h, roles, dificultad);
    escena.reto.explicar();
  }
  sonar("ambient.weather.thunder", 0.6);
}

export const escenaActiva = () => !!escena;
export const retoActivo = () => !!escena?.reto && ["preparar", "sostener"].includes(escena.reto.fase) && escena.t >= 225;
export const usarEnReto = (p, especial) => escena?.reto?.usar(p, especial) ?? false;

/** Lugar de cada aro en la flor: uno al centro y seis pétalos. */
function petalo(i, cierre) {
  const alto = ALTO_FLOR - escena.presion;
  if (i === 0) return mas(escena.centro, 0, alto + cierre * 5, 0);
  const a = ((i - 1) / 6) * Math.PI * 2;
  const r = PASO * (1 - cierre * 0.55);
  return mas(escena.centro, Math.sin(a) * r, alto + cierre * 2, Math.cos(a) * r);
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
    const pos = mas(a.pos, Math.sin(g) * 7, 0, Math.cos(g) * 7);
    escena.trozos.push({
      ent: crear("escena_fragmento", pos), pos,
      v: { x: Math.sin(g) * 0.25 + (Math.random() - 0.5) * 0.2, y: 0.15 + Math.random() * 0.3, z: Math.cos(g) * 0.25 + (Math.random() - 0.5) * 0.2 },
    });
    linea("chispa_cometa", a.pos, pos, 3);
  }
  sonar("random.glass", 0.5);
  sonar("random.explode", 1.3, 0.7);
  temblar(0.6, 1);
}

function camaras(t) {
  const { centro: c, origen: o, f } = escena;
  // f = hacia el centro; (f.z, -f.x) = hacia un lado
  const en = (p, adelante, lado, alto) => mas(p, f.x * adelante + f.z * lado, alto, f.z * adelante - f.x * lado);
  if (t === 0) toma(en(o, 5, 2.5, 1), en(o, 4, -2, 1.3), mas(o, 0, 1.8, 0), 4);
  if (t === 78) toma(en(c, -44, 12, 5), en(c, -36, -4, 9), mas(c, 0, 25, 0), 7);
  if (t === 225 && escena.reto) { paraTodos((p) => p.camera.clear()); return; }
  if (t === 225) toma(en(c, -13, 9, 2), en(c, -9, -9, 3), mas(c, 0, 30, 0), 5.5);
  if (t === T.falla + 8) toma(en(c, -20, 20, 7), en(c, -15, 24, 9), petalo(3, 0), 4);
  if (t === T.reparar - 4) toma(en(c, -30, -16, 6), en(c, -34, 2, 10), mas(c, 0, 25, 0), 3);
  if (t === T.cierre - 12) toma(en(c, -70, 8, 10), en(c, -78, -8, 14), mas(c, 0, 44, 0), 9);
  if (escena.travelling?.en === t) { escena.travelling.fn(); escena.travelling = undefined; }
}

/** Gira la corona; cada parche se lleva seis piezas para cubrir su hueco. */
function moverCorona(cierre, cae) {
  const { centro: c, g } = escena;
  escena.corona.forEach((s, k) => {
    const n = suave((g - s.nace) / 30);
    const giro = s.a + (g - T.corona) * 0.025;
    s.pos = mas(c, Math.cos(giro) * (18 + 9 * n), Math.max(0, (ALTO_FLOR - 1 + Math.sin(giro * 2) * 2.5) * n - cae), Math.sin(giro) * (18 + 9 * n));
    const hueco = escena.parches[Math.floor(k / 6)];
    if (hueco) {
      const m = suave((g - hueco.desde - (k % 6) * 3) / 16);
      const a = ((k % 6) / 6) * Math.PI * 2;
      s.pos = mezcla(s.pos, mas(petalo(hueco.aro, cierre), Math.sin(a) * 6.6, -cae, Math.cos(a) * 6.6), m);
      s.pos.y = Math.max(c.y, s.pos.y);
      if (m > 0 && m < 1) chispa("chispa_metal", s.pos);
      if (m === 1 && !s.fija) { s.fija = true; sonar("random.anvil_land", 0.8 + (k % 6) * 0.1, 0.5); }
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
  chispa(g % 16 < 8 ? "aurora_turquesa" : "aurora_violeta", mas(c, Math.cos(a) * 25, 17 + Math.sin(a * 1.7) * 6, Math.sin(a) * 25));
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
  if (g % 40 === 0) { temblar(0.08 + abiertos * 0.08, 1.5); sonar("mob.ravager.roar", 0.4, 0.4); }
  escena.aros.forEach((a, i) => {
    if (a.roto) return;
    const f = a.mecha !== undefined ? 0.5 : 0.08;
    const pos = petalo(i, 0);
    a.pos = mas(pos, (Math.random() - 0.5) * f, (Math.random() - 0.5) * f, (Math.random() - 0.5) * f);
    mover(a.ent, a.pos);
    if (a.mecha !== undefined && g % 3 === 0) chispa("alarma", mas(a.pos, 0, -1, 0));
  });
  moverCorona(0, 0);
  rayosDeCorona();
  aurora();
  caerTrozos();
  const fin = reto.tick();
  if (!fin) return;
  reto.cerrar();
  if (fin === "ganar") {
    paraTodos((p) => p.addEffect("resistance", 260, { amplifier: 4, showParticles: false }));
    escena.t = T.cierre - 12;
  } else {
    reto.fase = "derrota";
    reto.desde = g;
  }
}

/** La flor se deshace y el planeta cae. No rompe bloques ni mata a nadie. */
function derrota() {
  const n = escena.g - escena.reto.desde;
  if (n % 5 === 0) romper(n / 5);
  if (n === 1) { sonar("random.explode", 0.4); temblar(0.8, 3); }
  ponerPlaneta(PLANETA_CHOQUE - escena.presion - 24 * suave(n / 75));
  moverCorona(0, n * n * 0.012);
  caerTrozos();
  if (n === 60) paraTodos((p) => p.camera.fade({
    fadeColor: { red: 0.75, green: 0.25, blue: 0.2 }, fadeTime: { fadeInTime: 0.6, holdTime: 0.8, fadeOutTime: 1.5 },
  }));
  if (n === 85) {
    paraTodos((p) => p.onScreenDisplay.setTitle("§cLos cielos chocaron", { subtitle: `Llegaron al ${Math.floor(escena.reto.carga)}%`, fadeInDuration: 5, stayDuration: 60, fadeOutDuration: 15 }));
    terminarEscena();
  }
}

function avanzar() {
  if (!escena) return;
  if (!escena.publico.some((p) => p.isValid) || !escena.planeta.isValid) { terminarEscena(); return; }
  escena.g++;
  if (escena.reto?.fase === "sostener") { sostener(); return; }
  if (escena.reto?.fase === "derrota") { derrota(); return; }
  if (escena.reto?.fase === "preparar" && escena.t === T.falla) { escena.reto.empezar(); return; }
  const { centro: c, t } = escena;
  // El planeta gana terreno hasta que el metal refuerza la flor
  escena.presion = 5 * suave((t - T.falla) / 70) * (1 - suave((t - T.reparar - 20) / 30));
  const peligro = t >= T.falla && t < T.reparar + 30;
  camaras(t);

  // Planeta: baja, choca contra la flor, se agrieta y sale empujado
  let alto = PLANETA_LEJOS + (PLANETA_CHOQUE - PLANETA_LEJOS) * suave(t / T.dorar);
  if (t >= T.onda) alto += 130 * suave((t - T.onda) / (T.destello - T.onda));
  const tiembla = t >= T.dorar && t < T.onda ? Math.sin(t * 1.7) * 0.3 : 0;
  ponerPlaneta(alto - escena.presion, tiembla * (peligro ? 2.5 : 1));
  if (t === T.dorar) {
    intentar(() => escena.planeta.setProperty(NS + "agrietado", true));
    sonar("random.explode", 0.5);
    temblar(0.5, 1);
  }
  if (peligro && t % 10 === 0) temblar(0.25 + escena.presion * 0.05, 0.6);
  if (peligro && t % 14 === 0) sonar("block.bell.hit", 0.5, 0.7);
  if (t % 40 === 0 && t < T.onda) { temblar(0.12 + t / 1800, 2); sonar("mob.ravager.roar", 0.4, 0.4); }

  // Rocas y polvo que se levantan del suelo
  if (t >= 30 && t % 12 === 0 && escena.rocas.length < ROCAS) {
    const a = escena.rocas.length * 2.4, r = 7 + (escena.rocas.length % 4) * 4;
    const pos = mas(c, Math.cos(a) * r, -1, Math.sin(a) * r);
    escena.rocas.push({ ent: crear("escena_roca", pos), pos, nace: t });
  }
  for (const r of escena.rocas) {
    const sube = t < T.onda ? (t - r.nace) * 0.045 : Math.max(0, (T.onda - r.nace) * 0.045 - (t - T.onda) ** 2 * 0.02);
    mover(r.ent, mas(r.pos, 0, sube, 0));
  }
  if (t % 4 === 0 && t < T.onda) {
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
    sonar("beacon.activate", 1.4);
  }
  const cierre = suave((t - T.cierre) / (T.onda - T.cierre)) * (1 - suave((t - T.onda) / 12));
  escena.aros.forEach((a, i) => {
    if (a.roto) return;
    const n = Math.min(1, (t - a.nace) / T.subida);
    const meta = petalo(i, cierre);
    const e = t - T.juntar;
    const vuelta = (i / AROS) * Math.PI * 2 + e * e * 0.004;
    const salida = mas(escena.origen, Math.cos(vuelta) * 1.6, 1.4, Math.sin(vuelta) * 1.6);
    let pos = meta;
    if (n < 0) pos = salida;
    else if (n < 1) {
      if (t === a.nace) {
        a.salida = salida;
        sonar("item.trident.riptide_1", 0.8 + i * 0.08);
        linea("chispa_cometa", salida, mas(salida, 0, 5, 0), 6);
      }
      // Arranca de golpe y frena al ganar tamaño
      const avance = 1 - (1 - n) ** 2.6;
      const radio = Math.sin(n * Math.PI) * 9;
      const giro = avance * Math.PI * 3 + i * 0.9;
      pos = mas(mezcla(a.salida, meta, avance), Math.cos(giro) * radio, 0, Math.sin(giro) * radio);
      if (t % (escena.ligera ? 4 : 2) === 0) chispa("chispa_cometa", pos);
    } else if (!a.lista) {
      a.lista = true;
      intentar(() => a.ent.setProperty(NS + "gira", false));
      sonar("random.glass", 0.6 + i * 0.1, 0.5);
    }
    // Crece en tres golpes
    if (a.golpe < GOLPES.length && n >= GOLPES[a.golpe][0]) {
      const tam = GOLPES[a.golpe++][1];
      intentar(() => a.ent.setProperty(NS + "tam", tam));
      sonar("conduit.activate", 1.5 - a.golpe * 0.3, 0.6);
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
    if (t === T.reparar + 30) intentar(() => { a.ent.setProperty(NS + "inestable", false); a.ent.setProperty(NS + "cargado", true); });
    a.pos = pos;
    mover(a.ent, pos);
  });
  for (const x of ROTURAS) {
    if (escena.reto) break;
    if (t === x.t - 14) sonar("random.anvil_land", 0.5);
    if (t === x.t) romper(x.aro);
    if (t === T.reparar) escena.parches.push({ aro: x.aro, desde: escena.g });
  }
  caerTrozos();

  // Corona de metal: se arma alrededor y suelta rayos cobrizos hacia los pétalos
  if (t >= T.corona && (t - T.corona) % 5 === 0 && escena.corona.length < PIEZAS) {
    const a = (escena.corona.length / PIEZAS) * Math.PI * 2;
    escena.corona.push({ ent: crear("escena_soporte", mas(c, Math.cos(a) * 18, 0, Math.sin(a) * 18)), nace: escena.g, a });
  }
  moverCorona(cierre, t > T.destello ? (t - T.destello) ** 2 * 0.012 : 0);
  if (t > T.dorar && t < T.onda) rayosDeCorona();
  const turno = (t - T.dorar) / 14;
  if (Number.isInteger(turno) && turno >= 1 && turno <= AROS) {
    intentar(() => escena.aros[turno - 1].ent.setProperty(NS + "cargado", true));
    sonar("random.anvil_land", 0.7 + turno * 0.1, 0.5);
    sonar("random.orb", 0.5 + turno * 0.12);
  }

  // Auroras alrededor de la flor
  if (t > T.aros && t < T.destello) aurora();

  // La flor se cierra, empuja con una onda y quedan cristales cayendo
  if (t === T.cierre) sonar("beacon.power", 0.5);
  if (t === T.onda) { sonar("random.explode", 0.4); temblar(0.7, 1); }
  if (t >= T.onda && t < T.onda + 20 && t % 2 === 0) {
    const n = (t - T.onda) / 20;
    anillo("chispa_cometa", 6 + n * 30, ALTO_FLOR + 3, 26, n);
    anillo("chispa_metal", 4 + n * 24, ALTO_FLOR + 5 + n * 14, 18, -n);
  }
  if (t === T.onda + 5) intentar(() => escena.planeta.setProperty(NS + "lejos", true));
  if (t === T.destello - 5) {
    paraTodos((p) => p.camera.fade({
      fadeColor: { red: 0.85, green: 1, blue: 0.95 }, fadeTime: { fadeInTime: 0.25, holdTime: 0.15, fadeOutTime: 1.2 },
    }));
    sonar("conduit.activate", 0.8);
  }
  if (t === T.destello) {
    intentar(() => escena.planeta.setProperty(NS + "oculto", true));
    for (const a of escena.aros) if (!a.roto) intentar(() => a.ent.setProperty(NS + "tam", 0));
    paraTodos((p) => {
      p.runCommand("fog @s remove dc_escena");
      p.onScreenDisplay.setTitle(escena.reto ? "§b¡Detuvieron el choque!" : "§bEl cielo vuelve a estar en calma", { fadeInDuration: 10, stayDuration: 40, fadeOutDuration: 15 });
    });
  }
  if (t >= T.destello && t < T.fin - 20 && t % 3 === 0) {
    for (let k = cuantas(4); k > 0; k--) {
      const a = Math.random() * 6.28, r = Math.sqrt(Math.random()) * 24;
      chispa("lluvia_cristal", mas(c, Math.cos(a) * r, ALTO_FLOR, Math.sin(a) * r));
    }
  }
  escena.t++;
  if (escena.t > T.fin) terminarEscena();
}

system.runInterval(avanzar, 1);
// Por si alguien salió a mitad de la escena, al volver recupera su cámara y su cielo.
world.afterEvents.playerSpawn.subscribe(({ player, initialSpawn }) => { if (initialSpawn) limpiarJugador(player); });
