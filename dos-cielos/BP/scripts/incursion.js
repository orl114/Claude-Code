// Dos Cielos - Incursión: ocho días de cuenta regresiva, planeta en el cielo y Núcleo el último día.
import { world, system, Player, WeatherType } from "@minecraft/server";
import { INCURSION, DURACIONES, AVISOS } from "./ajustes.js";
import { alternarEscena, escenaActiva } from "./escena.js";

const NS = "doscielos:";
const CLAVE = NS + "incursion";
const DIAS = 8;
const ANCLA = 24;
const ROLES = ["portador", "forjador"];
const FLECHAS = ["↑", "↗", "→", "↘", "↓", "↙", "←", "↖"];

/** @type {any} Lo que se guarda en el mundo */
let inc;
/** @type {any} Funciones de main.js: rol, asignar, principal */
let poderes;
let reloj = 0;
let planetas = []; // un planeta por cada grupo de jugadores cercanos
let nucleo;
const nieblas = new Map(); // jugador -> nivel aplicado
const activados = new Map(); // rol -> momento en que se activó en el Núcleo
const ausencias = {}; // rol -> ticks sin su dueño

const intentar = (fn) => { try { return fn(); } catch { return undefined; } };
const suelo = () => world.getDimension("overworld");
const jugadores = () => world.getAllPlayers().filter((p) => p.isValid);
const enSuelo = () => jugadores().filter((p) => p.dimension.id === suelo().id);
const lejania = (a, b) => Math.hypot(a.x - b.x, a.z - b.z);
const sonar = (id, volume = 1, pitch = 1) => { for (const p of jugadores()) intentar(() => p.playSound(NS.slice(0, -1) + "." + id, { volume, pitch })); };
const guardar = () => world.setDynamicProperty(CLAVE, inc ? JSON.stringify(inc) : undefined);
const dia = () => Math.min(DIAS, Math.floor(inc.ticks / inc.dur) + 1);

export const conectarPoderes = (x) => { poderes = x; };
/** main.js avisa cada vez que alguien recibe o pierde un poder. */
export function anotarPoder(p, clave) {
  if (!inc) return;
  for (const r of ROLES) if (inc.duenos[r] === p.id && r !== clave) delete inc.duenos[r];
  if (clave) inc.duenos[clave] = p.id;
  guardar();
}

function titulo(texto, sub, quedan = 70) {
  for (const p of jugadores()) intentar(() => p.onScreenDisplay.setTitle(texto, { subtitle: sub, fadeInDuration: 10, stayDuration: quedan, fadeOutDuration: 20 }));
}
function reloj8(ticks) {
  const s = Math.max(0, Math.ceil(ticks / 20));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;
}

// ---------- Inicio y fin ----------
export function iniciarIncursion(p, duracion = "normal", dificultad = "normal", final = "reto") {
  if (inc) { p.sendMessage("Ya hay una incursión en curso. Usa /doscielos:detener para cancelarla."); return; }
  if (escenaActiva()) { p.sendMessage("Espera a que termine la escena."); return; }
  if (!enSuelo().length) { p.sendMessage("Empieza la incursión desde el mundo normal."); return; }
  inc = { ticks: 0, dur: DURACIONES[duracion] ?? DURACIONES.normal, dificultad, final, duenos: {}, avisado: 0 };
  const js = jugadores().map((q) => ({ q, n: Math.random() })).sort((a, b) => a.n - b.n).map((x) => x.q);
  const orden = Math.random() < 0.5 ? ROLES : [...ROLES].reverse();
  js.forEach((q, i) => { if (i < 2) poderes.asignar(q, orden[i]); else if (poderes.rol(q)) poderes.asignar(q, undefined); });
  guardar();
}

export function detenerIncursion(p) {
  if (!inc) { p?.sendMessage("No hay ninguna incursión en curso."); return; }
  if (escenaActiva()) alternarEscena(p);
  limpiar();
  p?.sendMessage("Se detuvo la incursión.");
}

function limpiar() {
  if (inc && inc.ticks >= inc.dur * 6) intentar(() => suelo().setWeather(WeatherType.Clear));
  inc = undefined;
  guardar();
  quitarPlanetas();
  quitarNucleo();
  activados.clear();
  for (const r of ROLES) delete ausencias[r];
  for (const p of jugadores()) ponerNiebla(p, 0);
}

/** Para pruebas: salta al inicio de un día. */
export function saltarADia(p, n) {
  if (!inc || inc.roto !== undefined) { p.sendMessage("Primero inicia una incursión."); return; }
  if (escenaActiva()) { p.sendMessage("Espera a que termine la escena."); return; }
  const d = Math.min(DIAS, Math.max(1, Math.floor(n)));
  inc.ticks = (d - 1) * inc.dur;
  inc.avisado = d - 1;
  if (d < DIAS) { delete inc.nucleo; quitarNucleo(); }
}

// ---------- Cielo ----------
function quitarPlanetas() {
  for (const x of planetas) intentar(() => x.ent.remove());
  planetas = [];
}
function moverPlanetas() {
  const js = enSuelo();
  planetas = planetas.filter((x) => {
    if (x.ent.isValid && js.some((p) => lejania(p.location, x.pos) < 160)) return true;
    intentar(() => x.ent.remove());
    return false;
  });
  const grupos = new Map(planetas.map((x) => [x, []]));
  for (const p of js) {
    let x = planetas.find((q) => lejania(q.pos, p.location) < 120);
    if (!x) {
      const pos = { x: p.location.x, y: Math.max(63, p.location.y) + ANCLA, z: p.location.z };
      const ent = intentar(() => suelo().spawnEntity(NS + "escena_planeta", pos));
      if (!ent) continue;
      x = { ent, pos };
      planetas.push(x);
      grupos.set(x, []);
    }
    grupos.get(x).push(p);
  }
  // Se ve pequeño y lejano al principio; el último día ya mide lo mismo que en la escena final
  const u = Math.min(1, inc.ticks / (inc.dur * (DIAS - 1)));
  const escala = Math.round(0.8 * (5 / 0.8) ** u * 100) / 100;
  const alto = Math.round((95 + 30 * u - ANCLA) * 10) / 10;
  for (const [x, grupo] of grupos) {
    if (!grupo.length) continue;
    const media = (k) => grupo.reduce((s, p) => s + p.location[k], 0) / grupo.length;
    const meta = { x: media("x"), y: Math.max(63, media("y")) + ANCLA, z: media("z") };
    x.pos = { x: x.pos.x + (meta.x - x.pos.x) * 0.08, y: x.pos.y + (meta.y - x.pos.y) * 0.04, z: x.pos.z + (meta.z - x.pos.z) * 0.08 };
    intentar(() => {
      x.ent.teleport(x.pos);
      if (x.escala !== escala) { x.ent.setProperty(NS + "escala", escala); x.escala = escala; }
      if (x.alto !== alto) { x.ent.setProperty(NS + "alto", alto); x.alto = alto; }
    });
  }
}

function ponerNiebla(p, nivel) {
  if ((nieblas.get(p.id) ?? 0) === nivel) return;
  nieblas.set(p.id, nivel);
  intentar(() => p.runCommand("fog @s remove dc_dia"));
  if (nivel) intentar(() => p.runCommand(`fog @s push ${NS}cielo${nivel} dc_dia`));
}

function ambiente(d) {
  const nivel = d >= 7 ? 3 : d >= 5 ? 2 : d >= 3 ? 1 : 0;
  if (reloj % 40 === 0) for (const p of jugadores()) ponerNiebla(p, p.dimension.id === suelo().id ? nivel : 0);
  if (d >= 7 && reloj % 1200 === 0) intentar(() => suelo().setWeather(WeatherType.Thunder, 2400));
  // Temblores: cada vez más seguidos y fuertes
  if (d >= 2 && reloj % Math.max(160, 1100 - d * 120) === 0) {
    sonar("rumor", 0.3 + d * 0.08);
    for (const p of enSuelo()) intentar(() => p.runCommand(`camerashake add @s ${(0.04 * d).toFixed(2)} 2 positional`));
  }
  // La gravedad falla: saltos altos y caídas lentas por unos segundos
  if (d >= 5 && reloj % 2400 === 1200) {
    sonar("gravedad_aviso", 0.8);
    for (const p of enSuelo()) intentar(() => {
      p.addEffect("jump_boost", 240, { amplifier: 2, showParticles: false });
      p.addEffect("slow_falling", 300, { showParticles: false });
      p.sendMessage("§dLa gravedad está fallando...");
    });
  }
}

// ---------- Dueños de los poderes ----------
function cuidarPoderes() {
  const js = jugadores();
  for (const p of js) {
    const r = poderes.rol(p);
    if (r && inc.duenos[r] !== p.id) {
      if (inc.duenos[r]) { poderes.asignar(p, undefined); p.sendMessage("Tu poder pasó a otra persona mientras no estabas."); } else inc.duenos[r] = p.id;
    }
  }
  for (const r of ROLES) {
    if (js.some((p) => p.id === inc.duenos[r])) { ausencias[r] = 0; continue; }
    const libres = js.filter((p) => !poderes.rol(p));
    if (!libres.length) continue;
    const espera = inc.duenos[r] ? INCURSION.gracia * 20 : 0;
    if (!ausencias[r] && espera) for (const p of js) p.sendMessage(`§eFalta quien tiene el poder de ${r}. Pasará a otra persona en ${Math.ceil(INCURSION.gracia / 60)} min.`);
    ausencias[r] = (ausencias[r] ?? 0) + 20;
    if (ausencias[r] < espera) continue;
    ausencias[r] = 0;
    delete inc.duenos[r];
    poderes.asignar(libres[Math.floor(Math.random() * libres.length)], r);
  }
}
const dueno = (r) => jugadores().find((p) => p.id === inc.duenos[r]);
const duenosPresentes = () => ROLES.map(dueno).filter(Boolean);

// ---------- Núcleo ----------
function quitarNucleo() { intentar(() => nucleo?.remove()); nucleo = undefined; }

function colocarNucleo() {
  const js = enSuelo();
  if (!js.length) return;
  const [a, b] = ROLES.map((r) => js.find((p) => p.id === inc.duenos[r]));
  const base = (a ?? b ?? js[0]).location;
  let d = { x: 0, z: 0 };
  if (a && b) {
    d = { x: (b.location.x - base.x) / 2, z: (b.location.z - base.z) / 2 };
    const l = Math.hypot(d.x, d.z);
    if (l > INCURSION.maxDistancia) d = { x: (d.x / l) * INCURSION.maxDistancia, z: (d.z / l) * INCURSION.maxDistancia };
  }
  // Si están juntos, lo aleja un poco; si el terreno no está cargado, lo acerca
  if (Math.hypot(d.x, d.z) < 12) { const g = Math.random() * Math.PI * 2; d = { x: Math.cos(g) * 22, z: Math.sin(g) * 22 }; }
  for (const f of [1, 0.75, 0.5, 0.25, 0]) {
    const x = Math.floor(base.x + d.x * f) + 0.5, z = Math.floor(base.z + d.z * f) + 0.5;
    const y = intentar(() => suelo().getTopmostBlock({ x, z })?.y);
    if (y === undefined) continue;
    inc.nucleo = { x, y: y + 1, z };
    guardar();
    sonar("choque");
    titulo("§cApareció el Núcleo", `X ${Math.floor(x)}  Y ${y + 1}  Z ${Math.floor(z)}`, 90);
    for (const p of jugadores()) p.sendMessage(`§cEl Núcleo apareció en §fX ${Math.floor(x)}, Y ${y + 1}, Z ${Math.floor(z)}§c.\n§7Los dos poderes deben activarlo juntos: ítem principal en mano, agacharse y usar, a menos de ${INCURSION.radioNucleo} bloques.`);
    return;
  }
}

function cuidarNucleo() {
  const c = inc.nucleo;
  if (!c) { if (reloj % 20 === 0) colocarNucleo(); return; }
  if (!nucleo?.isValid && reloj % 20 === 0 && enSuelo().some((p) => lejania(p.location, c) < 70)) {
    nucleo = intentar(() => suelo().spawnEntity(NS + "nucleo", c));
  }
  // Haz de luz hasta el planeta
  if (reloj % 4 === 0) for (const p of enSuelo()) {
    if (lejania(p.location, c) > 130) continue;
    for (let y = (reloj / 4) % 3; y < 110; y += 3) intentar(() => p.spawnParticle(NS + "haz", { x: c.x, y: c.y + 2 + y, z: c.z }));
  }
  if (reloj % 60 === 0) for (const p of enSuelo()) if (lejania(p.location, c) < 24) intentar(() => p.playSound("doscielos.rumor", { volume: 0.5, pitch: 1.5 }));
  for (const [r, t] of activados) if (reloj - t > INCURSION.ventana * 20) {
    activados.delete(r);
    for (const p of duenosPresentes()) p.sendMessage("§7La activación se apagó: háganlo casi al mismo tiempo.");
  }
}

/** Agacharse y usar el ítem principal cerca del Núcleo. Devuelve true si sirvió. */
export function usarNucleo(p) {
  const c = inc?.nucleo;
  if (!c || inc.roto !== undefined || escenaActiva() || p.dimension.id !== suelo().id) return false;
  if (Math.hypot(p.location.x - c.x, p.location.y - c.y, p.location.z - c.z) > INCURSION.radioNucleo) return false;
  const r = poderes.rol(p);
  if (!r || !poderes.principal(p)) return false;
  activados.set(r, reloj);
  sonar("elegido", 0.7, r === "portador" ? 1.2 : 0.9);
  for (let k = 0; k <= 8; k++) intentar(() => suelo().spawnParticle(NS + (r === "portador" ? "chispa_cometa" : "chispa_metal"), {
    x: p.location.x + ((c.x - p.location.x) * k) / 8, y: p.location.y + 1.2 + ((c.y + 1.5 - p.location.y - 1.2) * k) / 8, z: p.location.z + ((c.z - p.location.z) * k) / 8,
  }));
  const hacenFalta = Math.min(2, new Set(jugadores().map(poderes.rol).filter(Boolean)).size);
  if (activados.size < hacenFalta) {
    const otro = dueno(ROLES.find((x) => x !== r));
    for (const q of jugadores()) q.sendMessage(`§e${p.name} activó su poder.§r Falta ${otro?.name ?? "el otro poder"}: tiene ${INCURSION.ventana} segundos.`);
    return true;
  }
  activados.clear();
  empezarFinal(dueno("portador") ?? p);
  return true;
}

function empezarFinal(p) {
  const libres = enSuelo().filter((q) => !poderes.rol(q) && lejania(q.location, inc.nucleo) < 60);
  const grupo = libres.length ? libres : duenosPresentes();
  quitarNucleo();
  quitarPlanetas();
  for (const q of jugadores()) ponerNiebla(q, 0);
  alternarEscena(p, {
    centro: { ...inc.nucleo }, dificultad: inc.dificultad, heraldo: grupo[Math.floor(Math.random() * grupo.length)] ?? p,
    roles: inc.final === "reto" ? { rol: poderes.rol, principal: poderes.principal } : undefined,
    alTerminar: (resultado) => {
      if (!inc) return;
      if (resultado === "victoria") {
        limpiar();
        for (const q of jugadores()) q.sendMessage("§b¡Ganaron! Los dos cielos se separaron.§r Conservan sus poderes; /doscielos:quitar los retira.");
      } else if (resultado === "derrota") {
        // Perder cuesta la mitad del tiempo que quedaba, pero se puede volver a intentar
        inc.ticks += Math.floor((inc.dur * DIAS - inc.ticks) / 2);
        guardar();
        for (const q of jugadores()) q.sendMessage(`§cPerdieron la mitad del tiempo.§r Quedan ${reloj8(inc.dur * DIAS - inc.ticks)} para volver al Núcleo.`);
      }
    },
  });
}

// ---------- Si se acaba el tiempo ----------
function romperCielo() {
  inc.roto = inc.dur;
  delete inc.nucleo;
  quitarNucleo();
  guardar();
  sonar("choque");
  for (const p of jugadores()) {
    intentar(() => p.camera.fade({ fadeColor: { red: 0.75, green: 0.25, blue: 0.2 }, fadeTime: { fadeInTime: 0.4, holdTime: 0.8, fadeOutTime: 2 } }));
    intentar(() => p.runCommand("camerashake add @s 0.8 3 positional"));
    p.sendMessage("§cNadie detuvo el choque.§r El cielo quedó roto: durante un día, la gravedad fallará en todo el mundo.");
  }
  titulo("§cLos cielos chocaron", "Se acabó el tiempo", 80);
}
function cieloRoto() {
  inc.roto--;
  if (reloj % 40 === 0) for (const p of enSuelo()) {
    ponerNiebla(p, 3);
    intentar(() => { p.addEffect("jump_boost", 80, { amplifier: 2, showParticles: false }); p.addEffect("slow_falling", 80, { showParticles: false }); });
  }
  if (reloj % 300 === 0) sonar("rumor", 0.8);
  if (inc.roto <= 0) { limpiar(); titulo("§7El cielo cicatrizó", "La incursión terminó"); }
}

// ---------- Pantalla ----------
/** Línea del día para la barra de acción; main.js la junta con la de los poderes. */
export function lineaIncursion(p) {
  if (!inc || escenaActiva()) return "";
  if (inc.roto !== undefined) return `§cCielo roto §7${reloj8(inc.roto)}`;
  const d = dia();
  const color = d >= 7 ? "§c" : d >= 4 ? "§6" : "§e";
  let txt = `${color}Día ${d}/${DIAS} §7${reloj8(inc.dur * (d === DIAS ? DIAS : d) - inc.ticks)}`;
  const c = inc.nucleo;
  if (c && p.dimension.id === suelo().id) {
    const v = p.getViewDirection();
    const giro = Math.atan2(c.z - p.location.z, c.x - p.location.x) - Math.atan2(v.z, v.x);
    const i = ((Math.round(giro / (Math.PI / 4)) % 8) + 8) % 8;
    txt += ` §8| §fNúcleo ${FLECHAS[i]} ${Math.round(lejania(p.location, c))} m`;
  }
  return txt;
}

// ---------- Bucle ----------
system.runInterval(() => {
  if (!inc || !poderes) return;
  reloj++;
  if (!jugadores().length || escenaActiva()) return; // el tiempo se detiene durante la escena
  if (inc.roto !== undefined) { cieloRoto(); if (inc && reloj % 100 === 0) guardar(); quitarPlanetas(); return; }
  inc.ticks++;
  if (inc.ticks >= inc.dur * DIAS) { romperCielo(); return; }
  const d = dia();
  if (inc.avisado < d) {
    inc.avisado = d;
    const [t, s] = AVISOS[d - 1];
    titulo(t, s);
    sonar(d === DIAS ? "choque" : "rumor", 1);
    if (d >= 7) intentar(() => suelo().setWeather(WeatherType.Thunder, 2400));
    guardar();
  }
  moverPlanetas();
  ambiente(d);
  if (reloj % 20 === 0) cuidarPoderes();
  if (d === DIAS) cuidarNucleo();
  if (reloj % 100 === 0) guardar();
}, 1);

world.afterEvents.worldLoad.subscribe(() => {
  const texto = world.getDynamicProperty(CLAVE);
  if (typeof texto === "string") inc = intentar(() => JSON.parse(texto));
});
world.afterEvents.playerSpawn.subscribe(({ player, initialSpawn }) => {
  if (!initialSpawn || !(player instanceof Player)) return;
  nieblas.set(player.id, -1); // obliga a volver a aplicar la niebla correcta
  if (!inc) ponerNiebla(player, 0);
});
