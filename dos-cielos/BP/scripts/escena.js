// Dos Cielos - Escena de prueba: la torre de aros frena al planeta
import { world, system, EasingType } from "@minecraft/server";

const NS = "doscielos:";
// Momentos de la escena, en ticks (20 = 1 segundo)
const T = { aros: 60, encender: 140, sosten: 290, pulso: 330, retirada: 345, destello: 425, fin: 465 };
const AROS = 7;
const SOPORTES = 14;
const ALTO_INICIAL = 62, ALTO_CHOQUE = 46;
/** @type {any} */
let escena;

const intentar = (fn) => { try { return fn(); } catch { return undefined; } };
const mas = (a, x, y, z) => ({ x: a.x + x, y: a.y + y, z: a.z + z });
const suave = (n) => { const t = Math.min(1, Math.max(0, n)); return t * t * (3 - 2 * t); };
const alturaAro = (i) => 3 + i * 4;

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
  for (let k = 0; k < n; k++) {
    const a = (k / n) * Math.PI * 2 + giro;
    chispa(id, mas(escena.centro, Math.cos(a) * radio, alto, Math.sin(a) * radio));
  }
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
export function alternarEscena(p) {
  if (escena) { terminarEscena(); p.sendMessage("Escena detenida."); return; }
  const v = p.getViewDirection();
  const l = Math.hypot(v.x, v.z);
  const f = l < 0.01 ? { x: 0, z: 1 } : { x: v.x / l, z: v.z / l };
  const base = mas(p.location, f.x * 20, 0, f.z * 20);
  const suelo = intentar(() => p.dimension.getTopmostBlock({ x: base.x, z: base.z })?.y);
  if (suelo !== undefined && Math.abs(suelo + 1 - base.y) < 12) base.y = suelo + 1;
  escena = {
    dim: p.dimension, centro: base, t: 0, entidades: [], aros: [], soportes: [],
    publico: p.dimension.getPlayers({ location: p.location, maxDistance: 48 }),
  };
  escena.planeta = crear("escena_planeta", mas(base, 0, ALTO_INICIAL, 0));
  if (!escena.planeta) {
    terminarEscena();
    p.sendMessage("§cNo se pudo crear la escena aquí. Prueba en otro lugar.");
    return;
  }
  const mira = mas(base, 0, 25, 0);
  const lejos = mas(base, -f.x * 46 + f.z * 8, 9, -f.z * 46 - f.x * 8);
  const cerca = mas(base, -f.x * 42 - f.z * 8, 7, -f.z * 42 + f.x * 8);
  paraTodos((q) => {
    q.addEffect("resistance", T.fin + 40, { amplifier: 4, showParticles: false });
    q.runCommand(`fog @s push ${NS}choque dc_escena`);
    q.camera.setCamera("minecraft:free", { location: lejos, facingLocation: mira });
  });
  // El segundo movimiento espera un momento para que la cámara parta del primer punto.
  escena.camara = () => paraTodos((q) => q.camera.setCamera("minecraft:free", {
    location: cerca, facingLocation: mira, easeOptions: { easeTime: 18, easeType: EasingType.InOutSine },
  }));
  sonar("ambient.weather.thunder", 0.6);
}

function avanzar() {
  if (!escena) return;
  if (!escena.publico.some((p) => p.isValid) || !escena.planeta.isValid) { terminarEscena(); return; }
  const { centro: c, t } = escena;
  if (t === 4) escena.camara();

  // 1. El planeta baja, tiembla mientras lo sostienen y al final se aleja
  let alto = ALTO_INICIAL + (ALTO_CHOQUE - ALTO_INICIAL) * suave(t / T.encender);
  let lado = 0;
  if (t >= T.encender && t < T.retirada) lado = Math.sin(t * 1.7) * 0.25;
  if (t >= T.retirada) alto += 45 * suave((t - T.retirada) / (T.destello - T.retirada));
  mover(escena.planeta, mas(c, lado, alto, 0));
  if (t % 40 === 0 && t < T.pulso) { temblar(0.15 + t / 1500, 2); sonar("mob.ravager.roar", 0.4, 0.4); }

  // 2. Suben los siete aros
  if (t >= T.aros && (t - T.aros) % 10 === 0 && escena.aros.length < AROS) {
    escena.aros.push({ ent: crear("escena_aro", c), nace: t });
    sonar("item.trident.throw", 0.8 + escena.aros.length * 0.1);
  }
  escena.aros.forEach((a, i) => {
    let y = alturaAro(i) * suave((t - a.nace) / 24);
    if (t >= T.pulso) y += 1.6 * Math.max(0, Math.sin((t - T.pulso - i * 3) * 0.25)) * (t < T.pulso + 40 ? 1 : 0);
    a.y = y;
    mover(a.ent, mas(c, 0, y, 0));
    if (t % 6 === i % 6 && t < T.destello) anillo(a.dorado ? "chispa_metal" : "chispa_cometa", 3.6, y, 2, t * 0.12 + i);
  });

  // 3. La chatarra se arma en espiral y los aros se encienden uno por uno
  if (t >= T.encender && (t - T.encender) % 10 === 0 && escena.soportes.length < SOPORTES) {
    const k = escena.soportes.length;
    const a = k * 2.4;
    escena.soportes.push({ ent: crear("escena_soporte", mas(c, Math.cos(a) * 14, 0, Math.sin(a) * 14)), nace: t, a });
  }
  escena.soportes.forEach((s, k) => {
    const n = suave((t - s.nace) / 28);
    const r = 14 + (5.2 - 14) * n;
    const giro = s.a + (1 - n) * 2 + t * 0.01;
    mover(s.ent, mas(c, Math.cos(giro) * r, (4 + k * 1.85) * n, Math.sin(giro) * r));
  });
  const turno = (t - T.encender) / 20;
  if (Number.isInteger(turno) && turno >= 1 && turno <= AROS) {
    const a = escena.aros[turno - 1];
    a.dorado = true;
    intentar(() => a.ent.setProperty(NS + "cargado", true));
    anillo("chispa_metal", 4, a.y, 14, 0);
    sonar("random.anvil_land", 0.7 + turno * 0.1, 0.5);
    sonar("random.orb", 0.5 + turno * 0.12);
  }

  // 4. Sostén, pulso y retirada
  if (t === T.sosten) sonar("beacon.power", 0.5);
  if (t >= T.sosten && t < T.pulso && t % 3 === 0) anillo("chispa_metal", 9 - (t - T.sosten) * 0.18, 1, 8, t * 0.2);
  if (t === T.pulso) { sonar("random.explode", 0.6); temblar(0.6, 1); }
  if (t >= T.pulso && t < T.retirada) {
    const n = (t - T.pulso) / (T.retirada - T.pulso);
    anillo("chispa_metal", 3 + n * 7, n * 34, 18, 0);
    anillo("chispa_cometa", 2 + n * 5, n * 34 - 1.5, 12, 0.2);
  }
  if (t === T.retirada) { intentar(() => escena.planeta.setProperty(NS + "lejos", true)); sonar("random.explode", 0.4); }
  if (t === T.destello - 5) {
    paraTodos((p) => p.camera.fade({
      fadeColor: { red: 0.85, green: 1, blue: 0.95 }, fadeTime: { fadeInTime: 0.25, holdTime: 0.15, fadeOutTime: 1.2 },
    }));
    sonar("conduit.activate", 0.8);
  }
  if (t === T.destello) {
    intentar(() => escena.planeta.setProperty(NS + "oculto", true));
    paraTodos((p) => {
      p.runCommand("fog @s remove dc_escena");
      p.onScreenDisplay.setTitle("§bEl cielo vuelve a estar en calma", { fadeInDuration: 10, stayDuration: 40, fadeOutDuration: 15 });
    });
  }
  escena.t++;
  if (escena.t > T.fin) terminarEscena();
}

system.runInterval(avanzar, 1);
// Por si alguien salió a mitad de la escena, al volver recupera su cámara y su cielo.
world.afterEvents.playerSpawn.subscribe(({ player, initialSpawn }) => { if (initialSpawn) limpiarJugador(player); });
