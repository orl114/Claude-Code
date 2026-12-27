// Dos Cielos - Reto: sostener la flor. Siempre termina cediendo; aguantar hasta el 100% da más tiempo al elegido.
import { system } from "@minecraft/server";

/** segundos: tiempo mínimo de carga; ritmo: frecuencia de problemas; mecha: ticks para salvar un aro. */
export const DIFICULTADES = {
  facil: { segundos: 45, ritmo: 0.75, mecha: 170 },
  normal: { segundos: 65, ritmo: 1, mecha: 130 },
  dificil: { segundos: 85, ritmo: 1.4, mecha: 95 },
};
const ROTOS_PARA_CEDER = 4;
const MAX_PARCHES = 2;
const RADIO_ZONA = 26;
const VUELO_METEORO = 80;
const AVISO_PULSO = 45;

const resta = (a, b) => ({ x: a.x - b.x, y: a.y - b.y, z: a.z - b.z });
const azar = (lista) => lista[Math.floor(Math.random() * lista.length)];

/** `h` son las herramientas de escena.js; `roles` permite consultar poderes sin importar main.js. */
export function crearReto(escena, h, roles, dificultad) {
  const d = DIFICULTADES[dificultad] ?? DIFICULTADES.normal;
  const r = {
    fase: "preparar", carga: 0, tiempo: 0, meteoros: [], usos: new Map(),
    proxFalla: 60, proxMeteoro: 110, proxPulso: 260, pulsoEn: undefined,
  };

  const jugadores = () => escena.publico.filter((p) => p.isValid && roles.rol(p) && p.dimension.id === escena.dim.id);
  /** Con un solo poder presente, ese jugador puede hacer todas las tareas. */
  const enSolitario = () => new Set(jugadores().map(roles.rol)).size < 2;
  const puede = (p, rol) => roles.rol(p) === rol || enSolitario();
  const parchado = (i) => escena.parches.some((x) => x.aro === i);
  const huecos = () => escena.aros.map((a, i) => i).filter((i) => escena.aros[i].roto && !parchado(i));
  const enteros = () => escena.aros.filter((a) => !a.roto);
  const firme = (a) => { a.mecha = undefined; h.prop(a.ent, "inestable", false); h.prop(a.ent, "cargado", true); };

  function desestabilizar(a) {
    if (a.mecha !== undefined) return;
    a.mecha = d.mecha;
    h.prop(a.ent, "inestable", true);
    h.sonar("block.bell.hit", 0.6, 0.9);
  }
  function lanzarMeteoro() {
    const i = azar(escena.aros.map((a, k) => k).filter((k) => !escena.aros[k].roto));
    if (i === undefined) return;
    const g = Math.random() * Math.PI * 2;
    const desde = h.mas(escena.centro, Math.cos(g) * 36, h.alto + 10, Math.sin(g) * 36);
    r.meteoros.push({ ent: h.crear("escena_meteoro", desde), desde, pos: desde, aro: i, t: 0 });
    h.sonar("mob.ghast.fireball", 0.5, 0.8);
  }

  /** Elige lo que esté más centrado en la mira. */
  function mirado(p, candidatos) {
    const ojo = p.getHeadLocation(), v = p.getViewDirection();
    let mejor, puntaje = 0.94;
    for (const c of candidatos) {
      const q = resta(c.pos, ojo);
      const n = (q.x * v.x + q.y * v.y + q.z * v.z) / (Math.hypot(q.x, q.y, q.z) || 1);
      if (n > puntaje) { puntaje = n; mejor = c; }
    }
    return mejor;
  }

  /** Devuelve true si el uso del ítem sirvió para el reto. */
  r.usar = (p, especial) => {
    if (r.fase !== "sostener" || !jugadores().includes(p)) return false;
    if (escena.g - (r.usos.get(p.id) ?? -99) < 8) return true;
    const ojo = h.mas(p.location, 0, 1.2, 0);
    if (especial) {
      if (!puede(p, "forjador") || escena.parches.length >= MAX_PARCHES) return false;
      const o = mirado(p, huecos().map((i) => ({ i, pos: h.petalo(i) })));
      if (!o) return false;
      r.usos.set(p.id, escena.g);
      escena.parches.push({ aro: o.i, desde: escena.g });
      h.linea("chispa_metal", ojo, o.pos, 12);
      h.sonar("mob.irongolem.repair", 0.7);
      return true;
    }
    const opciones = [];
    if (puede(p, "portador")) for (const a of enteros()) if (a.mecha !== undefined) opciones.push({ a, pos: a.pos });
    if (puede(p, "forjador")) for (const m of r.meteoros) if (!m.fuera) opciones.push({ m, pos: m.pos });
    const o = mirado(p, opciones);
    if (!o) return false;
    r.usos.set(p.id, escena.g);
    if (o.a) {
      firme(o.a);
      r.carga = Math.min(100, r.carga + 1.5);
      h.linea("chispa_cometa", ojo, o.pos, 12);
      h.sonar("random.orb", 1.4);
    } else {
      const q = resta(o.pos, escena.centro), l = Math.hypot(q.x, q.z) || 1;
      o.m.fuera = { x: (q.x / l) * 1.3, y: 0.7, z: (q.z / l) * 1.3 };
      o.m.t = 0;
      h.linea("chispa_metal", ojo, o.pos, 12);
      h.sonar("random.anvil_land", 1.3, 0.8);
    }
    return true;
  };

  function moverMeteoros() {
    r.meteoros = r.meteoros.filter((m) => {
      m.t++;
      if (m.fuera) {
        m.pos = h.mas(m.pos, m.fuera.x, m.fuera.y, m.fuera.z);
        if (m.t > 30) { h.quitar(m.ent); return false; }
      } else {
        const n = m.t / VUELO_METEORO;
        m.pos = h.mezcla(m.desde, h.petalo(m.aro), n * n);
        if (n >= 1) {
          const a = escena.aros[m.aro];
          h.particula("minecraft:huge_explosion_emitter", m.pos);
          h.sonar("random.explode", 0.8);
          h.temblar(0.4, 0.6);
          if (!a.roto) { if (a.mecha !== undefined) h.romper(m.aro); else desestabilizar(a); }
          h.quitar(m.ent);
          return false;
        }
      }
      h.mover(m.ent, m.pos);
      if (m.t % 2 === 0) h.chispa("chispa_metal", m.pos);
      return true;
    });
  }

  function pulsoDeGravedad() {
    if (r.pulsoEn === undefined) {
      if (r.tiempo < r.proxPulso) return;
      r.pulsoEn = r.tiempo + AVISO_PULSO;
      h.paraTodos((p) => p.onScreenDisplay.setTitle("§c¡Agáchate!", {
        subtitle: "La gravedad del planeta va a jalar", fadeInDuration: 2, stayDuration: AVISO_PULSO - 8, fadeOutDuration: 6,
      }));
      h.sonar("mob.warden.sonic_charge", 0.8);
      return;
    }
    if (r.tiempo < r.pulsoEn) return;
    r.pulsoEn = undefined;
    r.proxPulso = r.tiempo + 260 / d.ritmo;
    h.sonar("mob.warden.sonic_boom", 0.6);
    h.temblar(0.5, 0.8);
    for (const p of jugadores()) {
      if (p.isSneaking) continue;
      r.carga = Math.max(0, r.carga - 6);
      h.intentar(() => { p.applyKnockback({ x: 0, z: 0 }, 1.5); p.addEffect("slow_falling", 80, { showParticles: false }); });
    }
  }

  function hud(motivo) {
    const n = Math.round(r.carga / 10);
    const rotos = huecos().length;
    const barra = `§b${"█".repeat(n)}§8${"█".repeat(10 - n)}`;
    let txt = `${barra} §f${Math.floor(r.carga)}% §8| ${rotos >= 2 ? "§c" : "§a"}Rotos ${rotos}/${ROTOS_PARA_CEDER}`;
    if (motivo) txt += `\n§e${motivo}`;
    else for (const p of jugadores()) {
      const tareas = [];
      if (puede(p, "portador") && enteros().some((a) => a.mecha !== undefined)) tareas.push("§cApunta al aro que parpadea");
      if (puede(p, "forjador") && r.meteoros.some((m) => !m.fuera)) tareas.push("§6Desvía el meteoro");
      if (puede(p, "forjador") && rotos > 0 && escena.parches.length < MAX_PARCHES) tareas.push("§7Agáchate y usa: tapar hueco");
      h.intentar(() => p.onScreenDisplay.setActionBar(tareas.length ? `${txt}\n${tareas.join(" §8/ ")}` : txt));
    }
    if (motivo) h.paraTodos((p) => p.onScreenDisplay.setActionBar(txt));
  }

  /** Avanza un tick. Devuelve true cuando la flor cede. */
  r.tick = () => {
    const js = jugadores();
    if (js.length === 0) return true;
    r.tiempo++;
    const solo = enSolitario() ? 1.5 : 1;
    const prisa = d.ritmo * (1 + r.carga / 130); // aprieta conforme avanza

    if (r.tiempo >= r.proxFalla) {
      const estables = enteros().filter((a) => a.mecha === undefined);
      if (estables.length) desestabilizar(azar(estables));
      r.proxFalla = r.tiempo + (115 * solo) / prisa;
    }
    if (r.tiempo >= r.proxMeteoro) { lanzarMeteoro(); r.proxMeteoro = r.tiempo + (150 * solo) / prisa; }
    escena.aros.forEach((a, i) => {
      if (a.roto || a.mecha === undefined) return;
      if (--a.mecha <= 0) { h.romper(i); return; }
      const cada = a.mecha < 50 ? 3 : 7; // parpadea más rápido cuando está por romperse
      if (a.mecha % cada === 0) h.prop(a.ent, "cargado", Math.floor(a.mecha / cada) % 2 === 0);
      if (a.mecha === 50) h.sonar("block.bell.hit", 1.1, 1);
    });
    moverMeteoros();
    pulsoDeGravedad();

    const c = escena.centro;
    const lejos = js.find((p) => Math.hypot(p.location.x - c.x, p.location.z - c.z) > RADIO_ZONA);
    const suelto = js.find((p) => !roles.principal(p));
    const ritmoCarga = 100 / (d.segundos * 20);
    const fuerza = (enteros().length + escena.parches.length * 0.7) / escena.aros.length;
    const motivo = lejos ? `${lejos.name} está muy lejos de la flor` : suelto ? `${suelto.name} no tiene su ítem principal en la mano` : undefined;
    r.carga += motivo ? -ritmoCarga * 0.5 : ritmoCarga * fuerza;
    r.carga = Math.min(100, Math.max(0, r.carga));
    if (r.tiempo % 4 === 0) hud(motivo);

    return huecos().length >= ROTOS_PARA_CEDER || r.carga >= 100;
  };

  r.empezar = () => {
    r.fase = "sostener";
    h.paraTodos((p) => p.onScreenDisplay.setTitle("§b¡Sostengan la flor!", { subtitle: "Aguanten todo lo que puedan", fadeInDuration: 4, stayDuration: 40, fadeOutDuration: 8 }));
  };
  r.cerrar = () => {
    r.fase = "fin";
    for (const m of r.meteoros) h.quitar(m.ent);
    r.meteoros = [];
    for (const a of enteros()) a.mecha = undefined;
  };
  r.explicar = () => {
    for (const p of jugadores()) {
      const lineas = ["§b— Reto: Dos Cielos —§r", "Mantén tu ítem principal en la mano y quédate cerca de la flor."];
      if (puede(p, "portador")) lineas.push("§bAro parpadeando:§r apúntale y usa tu ítem para salvarlo.");
      if (puede(p, "forjador")) lineas.push("§6Meteoro:§r apúntale y usa tu ítem para desviarlo.", `§6Hueco:§r agáchate, apúntale y usa tu ítem para taparlo (máximo ${MAX_PARCHES}).`);
      lineas.push("§c¡Agáchate!§r cuando avise el pulso de gravedad.", `La flor cede con ${ROTOS_PARA_CEDER} huecos. Si llegan al 100%, ganan 10 segundos extra.`,
        "§eCuando ceda, el alba elegirá a alguien: tiene que correr al centro.");
      system.run(() => h.intentar(() => p.sendMessage(lineas.join("\n"))));
    }
  };
  return r;
}
