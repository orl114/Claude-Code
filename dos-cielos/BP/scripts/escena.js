// Dos Cielos - Escena final: los aros se elevan, crecen y se abren como una flor que frena al planeta
import { world, system, EasingType } from "@minecraft/server";

const NS = "doscielos:";
// Momentos de la escena, en ticks (20 = 1 segundo)
const T = { aros: 50, subida: 90, corona: 200, dorar: 230, cierre: 345, onda: 365, destello: 455, fin: 540 };
const AROS = 7, PIEZAS = 14, ROCAS = 10;
const TAM = 2.4; // escala final de cada aro
const PASO = 3.5 * TAM * Math.sqrt(3); // distancia entre centros para que los hexágonos encajen
const ALTO_FLOR = 26, PLANETA_LEJOS = 88, PLANETA_CHOQUE = 59;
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
export function alternarEscena(p, ligera = false) {
  if (escena) { terminarEscena(); p.sendMessage("Escena detenida."); return; }
  const v = p.getViewDirection();
  const l = Math.hypot(v.x, v.z);
  const f = l < 0.01 ? { x: 0, z: 1 } : { x: v.x / l, z: v.z / l };
  const base = mas(p.location, f.x * 20, 0, f.z * 20);
  const suelo = intentar(() => p.dimension.getTopmostBlock({ x: base.x, z: base.z })?.y);
  if (suelo !== undefined && Math.abs(suelo + 1 - base.y) < 12) base.y = suelo + 1;
  escena = {
    dim: p.dimension, centro: base, origen: { ...p.location }, f, ligera, t: 0,
    entidades: [], aros: [], corona: [], rocas: [],
    publico: p.dimension.getPlayers({ location: p.location, maxDistance: 48 }),
  };
  escena.planeta = crear("escena_planeta", mas(base, 0, PLANETA_LEJOS, 0));
  if (!escena.planeta) {
    terminarEscena();
    p.sendMessage("§cNo se pudo crear la escena aquí. Prueba en otro lugar.");
    return;
  }
  paraTodos((q) => {
    q.addEffect("resistance", T.fin + 40, { amplifier: 4, showParticles: false });
    q.runCommand(`fog @s push ${NS}choque dc_escena`);
  });
  sonar("ambient.weather.thunder", 0.6);
}

/** Lugar de cada aro en la flor: uno al centro y seis pétalos. */
function petalo(i, cierre) {
  if (i === 0) return mas(escena.centro, 0, ALTO_FLOR + cierre * 5, 0);
  const a = ((i - 1) / 6) * Math.PI * 2;
  const r = PASO * (1 - cierre * 0.55);
  return mas(escena.centro, Math.sin(a) * r, ALTO_FLOR + cierre * 2, Math.cos(a) * r);
}

function camaras(t) {
  const { centro: c, origen: o, f } = escena;
  // f = hacia el centro; (f.z, -f.x) = hacia un lado
  const en = (p, adelante, lado, alto) => mas(p, f.x * adelante + f.z * lado, alto, f.z * adelante - f.x * lado);
  if (t === 0) toma(en(o, 5, 2.5, 1), en(o, 4, -2, 1.3), mas(o, 0, 1.8, 0), 4);
  if (t === 78) toma(en(c, -44, 12, 5), en(c, -36, -4, 9), mas(c, 0, 25, 0), 7);
  if (t === 225) toma(en(c, -13, 9, 2), en(c, -9, -9, 3), mas(c, 0, 30, 0), 5.5);
  if (t === 335) toma(en(c, -58, 6, 16), en(c, -64, -6, 20), mas(c, 0, 36, 0), 9);
  if (escena.travelling?.en === t) escena.travelling.fn();
}

function avanzar() {
  if (!escena) return;
  if (!escena.publico.some((p) => p.isValid) || !escena.planeta.isValid) { terminarEscena(); return; }
  const { centro: c, t } = escena;
  camaras(t);

  // Planeta: baja, choca contra la flor, se agrieta y sale empujado
  let alto = PLANETA_LEJOS + (PLANETA_CHOQUE - PLANETA_LEJOS) * suave(t / T.dorar);
  if (t >= T.onda) alto += 60 * suave((t - T.onda) / (T.destello - T.onda));
  const tiembla = t >= T.dorar && t < T.onda ? Math.sin(t * 1.7) * 0.3 : 0;
  mover(escena.planeta, mas(c, tiembla, alto, 0));
  if (t === T.dorar) {
    intentar(() => escena.planeta.setProperty(NS + "agrietado", true));
    sonar("random.explode", 0.5);
    temblar(0.5, 1);
  }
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

  // Aros: salen del jugador, se elevan en espiral girando y crecen hasta encajar
  if (t >= T.aros && (t - T.aros) % 14 === 0 && escena.aros.length < AROS) {
    const ent = crear("escena_aro", mas(escena.origen, 0, 1.4, 0));
    intentar(() => ent.setProperty(NS + "gira", true));
    escena.aros.push({ ent, nace: t });
    sonar("item.trident.throw", 0.8 + escena.aros.length * 0.1);
  }
  const cierre = suave((t - T.cierre) / (T.onda - T.cierre)) * (1 - suave((t - T.onda) / 12));
  escena.aros.forEach((a, i) => {
    const n = Math.min(1, (t - a.nace) / T.subida);
    const meta = petalo(i, cierre);
    let pos = meta;
    if (n < 1) {
      const radio = Math.sin(n * Math.PI) * 9;
      const giro = n * Math.PI * 3 + i * 0.9;
      const recto = mezcla(mas(escena.origen, 0, 1.4, 0), meta, suave(n));
      pos = mas(recto, Math.cos(giro) * radio, 0, Math.sin(giro) * radio);
      if (t % 3 === 0) intentar(() => a.ent.setProperty(NS + "tam", 0.12 + (TAM - 0.12) * suave(n)));
      if (t % (escena.ligera ? 4 : 2) === 0) chispa("chispa_cometa", pos);
    } else if (!a.lista) {
      a.lista = true;
      intentar(() => { a.ent.setProperty(NS + "tam", TAM); a.ent.setProperty(NS + "gira", false); });
      sonar("random.glass", 0.6 + i * 0.1, 0.5);
    }
    a.pos = pos;
    mover(a.ent, pos);
  });

  // Corona de metal: se arma alrededor y suelta rayos cobrizos hacia los pétalos
  if (t >= T.corona && (t - T.corona) % 5 === 0 && escena.corona.length < PIEZAS) {
    const a = (escena.corona.length / PIEZAS) * Math.PI * 2;
    escena.corona.push({ ent: crear("escena_soporte", mas(c, Math.cos(a) * 18, 0, Math.sin(a) * 18)), nace: t, a });
  }
  for (const s of escena.corona) {
    const n = suave((t - s.nace) / 30);
    const giro = s.a + (t - T.corona) * 0.025;
    const cae = t > T.destello ? (t - T.destello) ** 2 * 0.012 : 0;
    s.pos = mas(c, Math.cos(giro) * (18 + 9 * n), Math.max(0, (ALTO_FLOR - 1 + Math.sin(giro * 2) * 2.5) * n - cae), Math.sin(giro) * (18 + 9 * n));
    mover(s.ent, s.pos);
  }
  if (t > T.dorar && t < T.onda && t % (escena.ligera ? 10 : 5) === 0) {
    const s = escena.corona[Math.floor(Math.random() * escena.corona.length)];
    const a = escena.aros[1 + Math.floor(Math.random() * (AROS - 1))];
    if (s && a) linea("chispa_metal", s.pos, a.pos, 9);
  }
  const turno = (t - T.dorar) / 14;
  if (Number.isInteger(turno) && turno >= 1 && turno <= AROS) {
    intentar(() => escena.aros[turno - 1].ent.setProperty(NS + "cargado", true));
    sonar("random.anvil_land", 0.7 + turno * 0.1, 0.5);
    sonar("random.orb", 0.5 + turno * 0.12);
  }

  // Auroras alrededor de la flor
  if (t > T.aros && t < T.destello && t % (escena.ligera ? 8 : 4) === 0) {
    const a = t * 0.11;
    const id = t % 16 < 8 ? "aurora_turquesa" : "aurora_violeta";
    chispa(id, mas(c, Math.cos(a) * 25, 17 + Math.sin(a * 1.7) * 6, Math.sin(a) * 25));
  }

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
    for (const a of escena.aros) intentar(() => a.ent.setProperty(NS + "tam", 0));
    paraTodos((p) => {
      p.runCommand("fog @s remove dc_escena");
      p.onScreenDisplay.setTitle("§bEl cielo vuelve a estar en calma", { fadeInDuration: 10, stayDuration: 40, fadeOutDuration: 15 });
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
