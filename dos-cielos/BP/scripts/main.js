// Dos Cielos - Parte 1: poderes del Portador del Cometa y del Forjador de Tormentas
import {
  world, system, Player, ItemStack, ItemLockMode,
  CommandPermissionLevel, CustomCommandParamType, CustomCommandStatus,
} from "@minecraft/server";
import { alternarEscena, escenaActiva, retoActivo, usarEnReto } from "./escena.js";
import { CFG, DIFICULTADES, DURACIONES } from "./ajustes.js";
import { anotarPoder, conectarPoderes, detenerIncursion, iniciarIncursion, lineaIncursion, saltarADia, usarNucleo } from "./incursion.js";

const NS = "doscielos:";

const ROLES = {
  portador: {
    nombre: "§bPortador del Cometa§r",
    items: [NS + "aros_cometa", NS + "estela_cometa"],
    orbita: NS + "orbita_aros",
  },
  forjador: {
    nombre: "§6Forjador de Tormentas§r",
    items: [NS + "nucleo_imantado", NS + "impulso_magnetico"],
    orbita: NS + "orbita_metal",
  },
};
const ITEMS_PODER = Object.values(ROLES).flatMap((r) => r.items);
const NO_ATACAR = new Set(["minecraft:villager_v2", "minecraft:wandering_trader", "minecraft:armor_stand"]);
const METAL = /iron|gold|copper|netherite|chain|anvil|bucket|rail|minecart|shears|hopper|cauldron/;

// ---------- Estado ----------
const estados = new Map(); // id del jugador -> estado
const proyectiles = [];
const danos = new Map(); // id de entidad -> daño acumulado
const orbitasActivas = new Set();
let ahora = 0;

function estado(p) {
  let e = estados.get(p.id);
  if (!e) {
    e = { cd: {}, aros: CFG.aros.total, cargadoHasta: 0, accion: undefined, orbita: undefined };
    estados.set(p.id, e);
  }
  return e;
}

// ---------- Utilidades ----------
const suma = (a, b) => ({ x: a.x + b.x, y: a.y + b.y, z: a.z + b.z });
const resta = (a, b) => ({ x: a.x - b.x, y: a.y - b.y, z: a.z - b.z });
const por = (a, n) => ({ x: a.x * n, y: a.y * n, z: a.z * n });
const largo = (a) => Math.hypot(a.x, a.y, a.z);
const unidad = (a) => { const l = largo(a) || 1; return por(a, 1 / l); };
const punto = (a, b) => a.x * b.x + a.y * b.y + a.z * b.z;
const pecho = (e) => suma(e.location, { x: 0, y: 1, z: 0 });

/** Ejecuta algo que puede fallar por chunks descargados o entidades que ya no existen. */
function intentar(fn) {
  try { return fn(); } catch { return undefined; }
}
const particula = (dim, id, pos) => intentar(() => dim.spawnParticle(id, pos));
const sonido = (dim, id, pos, pitch = 1, volume = 1) => intentar(() => dim.playSound(id, pos, { pitch, volume }));

const rolDe = (p) => ROLES[p.getDynamicProperty(NS + "rol")];
const inventario = (p) => p.getComponent("minecraft:inventory")?.container;
const enMano = (p) => intentar(() => inventario(p)?.getItem(p.selectedSlotIndex)?.typeId);

function esObjetivo(e) {
  return e.isValid && !(e instanceof Player) && !e.typeId.startsWith(NS) && !NO_ATACAR.has(e.typeId)
    && !!e.getComponent("minecraft:health") && !e.getComponent("minecraft:is_tamed");
}
const objetivosCerca = (dim, location, maxDistance) =>
  (intentar(() => dim.getEntities({ location, maxDistance })) ?? []).filter(esObjetivo);

/** Los golpes seguidos se suman para que la invulnerabilidad breve del juego no los anule. */
function danar(e, cantidad, autor) {
  const d = danos.get(e.id) ?? { e, total: 0, autor, listo: ahora };
  d.total += cantidad;
  d.autor = autor;
  danos.set(e.id, d);
}
function aplicarDanos() {
  for (const [id, d] of danos) {
    if (!d.e.isValid) { danos.delete(id); continue; }
    if (ahora < d.listo) continue;
    if (d.total === 0) { danos.delete(id); continue; }
    const total = d.total;
    d.total = 0;
    d.listo = ahora + 11;
    intentar(() => d.e.applyDamage(total, { cause: "entityAttack", damagingEntity: d.autor.isValid ? d.autor : undefined }));
  }
}

/** Ayuda de puntería, pensada para mando: busca el objetivo más centrado en la mira. */
function apuntar(p, alcance) {
  const ojo = p.getHeadLocation();
  const vista = p.getViewDirection();
  let mejor, mejorPuntaje = 0.94;
  for (const e of objetivosCerca(p.dimension, ojo, alcance)) {
    const puntaje = punto(unidad(resta(pecho(e), ojo)), vista);
    if (puntaje > mejorPuntaje) { mejorPuntaje = puntaje; mejor = e; }
  }
  return mejor;
}

const restante = (p, clave) => Math.max(0, (estado(p).cd[clave] ?? 0) - ahora);
const enfriar = (p, clave, ticks) => { estado(p).cd[clave] = ahora + ticks; };

function empujar(e, desde, fuerza, alto) {
  const d = resta(e.location, desde);
  const l = Math.hypot(d.x, d.z) || 1;
  intentar(() => e.applyKnockback({ x: (d.x / l) * fuerza, z: (d.z / l) * fuerza }, alto));
}

// ---------- Portador del Cometa ----------
function lanzarAros(p) {
  const e = estado(p);
  const cargado = ahora < e.cargadoHasta;
  const n = Math.min(e.aros, cargado ? CFG.aros.total : CFG.aros.porRafaga);
  if (n === 0) return;
  enfriar(p, "ataque", CFG.aros.cd);
  const vista = p.getViewDirection();
  const objetivo = apuntar(p, CFG.aros.alcance);
  const lado = unidad({ x: -vista.z, y: 0, z: vista.x });
  for (let i = 0; i < n; i++) {
    const abre = i - (n - 1) / 2;
    const pos = suma(suma(p.getHeadLocation(), por(vista, 0.8)), por(lado, abre * 0.7));
    const ent = intentar(() => p.dimension.spawnEntity(NS + "aro", pos));
    if (!ent) continue;
    e.aros--;
    if (cargado) intentar(() => ent.setProperty(NS + "cargado", true));
    proyectiles.push({
      tipo: "aro", ent, p, dim: p.dimension, pos, objetivo, recorrido: 0, golpeados: new Set(),
      dir: unidad(suma(vista, por(lado, abre * 0.12))), dano: CFG.aros.dano * (cargado ? 2 : 1),
    });
  }
  sonido(p.dimension, "item.trident.throw", p.location, 1.5);
}

function estallar(pr, radio) {
  particula(pr.dim, "minecraft:large_explosion", pr.pos);
  sonido(pr.dim, "random.explode", pr.pos, 1.7, 0.5);
  for (const e of objetivosCerca(pr.dim, pr.pos, radio)) {
    if (pr.golpeados.has(e.id)) continue;
    pr.golpeados.add(e.id);
    danar(e, pr.dano, pr.p);
    empujar(e, pr.pos, 0.6, 0.25);
  }
}

function terminarAro(pr) {
  intentar(() => pr.ent.remove());
  if (!pr.p.isValid) return;
  const e = estado(pr.p);
  e.aros = Math.min(CFG.aros.total, e.aros + 1);
}

/** Devuelve true cuando el proyectil terminó. */
function moverAro(pr) {
  if (!pr.p.isValid || !pr.ent.isValid || pr.p.dimension.id !== pr.dim.id) { terminarAro(pr); return true; }
  if (pr.regresa) {
    const falta = resta(pecho(pr.p), pr.pos);
    if (largo(falta) < 1.8 || ++pr.vuelta > 80) {
      sonido(pr.dim, "random.orb", pr.p.location, 1.6, 0.4);
      terminarAro(pr);
      return true;
    }
    pr.dir = unidad(falta);
  } else {
    if (pr.objetivo?.isValid) {
      pr.dir = unidad(suma(por(pr.dir, 0.65), por(unidad(resta(pecho(pr.objetivo), pr.pos)), 0.35)));
    }
    const muro = intentar(() => pr.dim.getBlockFromRay(pr.pos, pr.dir, { maxDistance: CFG.aros.velocidad }));
    const toca = objetivosCerca(pr.dim, suma(pr.pos, { x: 0, y: -0.8, z: 0 }), 1.7).length > 0;
    if (muro || toca) estallar(pr, 2.8);
    if (muro || toca || pr.recorrido > CFG.aros.alcance) { pr.regresa = true; pr.vuelta = 0; }
  }
  const v = CFG.aros.velocidad * (pr.regresa ? 1.4 : 1);
  pr.pos = suma(pr.pos, por(pr.dir, v));
  pr.recorrido += v;
  particula(pr.dim, NS + "chispa_cometa", pr.pos);
  if (!intentar(() => { pr.ent.teleport(pr.pos); return true; })) { terminarAro(pr); return true; }
  return false;
}

function impulsoEstela(p) {
  enfriar(p, "dash", CFG.estela.cd);
  const v = p.getViewDirection();
  const { fuerza, alto } = CFG.estela;
  p.applyKnockback({ x: v.x * fuerza, z: v.z * fuerza }, Math.max(0.35, v.y * 0.9 + alto * 0.5));
  p.addEffect("slow_falling", 50, { showParticles: false });
  sonido(p.dimension, "item.trident.riptide_1", p.location, 1.4);
  estado(p).rastroHasta = ahora + 16;
}

const nova = {
  clave: "especial",
  total: CFG.nova.carga,
  tick(p, t) {
    if (t % 4 === 0) sonido(p.dimension, "random.orb", p.location, 0.6 + t * 0.05, 0.6);
    circulo(p, 1.5 + t * 0.08, NS + "chispa_cometa", 6, t);
  },
  fin(p) {
    enfriar(p, "especial", CFG.nova.cd);
    const cargado = ahora < estado(p).cargadoHasta;
    const radio = CFG.nova.radio * (cargado ? 1.6 : 1);
    for (const e of objetivosCerca(p.dimension, p.location, radio)) {
      danar(e, CFG.nova.dano * (cargado ? 2 : 1), p);
      empujar(e, p.location, 2, 0.6);
    }
    for (let r = 2; r <= radio; r += 1.75) circulo(p, r, NS + "chispa_cometa", Math.round(r * 5), 0);
    particula(p.dimension, "minecraft:huge_explosion_emitter", pecho(p));
    sonido(p.dimension, "random.explode", p.location, 0.8);
  },
};

function circulo(p, r, id, n, giro) {
  for (let i = 0; i < n; i++) {
    const a = (i / n) * Math.PI * 2 + giro * 0.35;
    particula(p.dimension, id, suma(p.location, { x: Math.cos(a) * r, y: 0.8, z: Math.sin(a) * r }));
  }
}

// ---------- Forjador de Tormentas ----------
function atraerMetal(p) {
  for (const it of intentar(() => p.dimension.getEntities({ type: "minecraft:item", location: p.location, maxDistance: 12 })) ?? []) {
    const id = it.getComponent("minecraft:item")?.itemStack.typeId ?? "";
    if (METAL.test(id)) intentar(() => it.applyImpulse(por(unidad(resta(pecho(p), it.location)), 0.5)));
  }
}

/** Posición de cada pieza mientras flota frente al jugador. */
function puestoChatarra(p, i, avance) {
  const v = p.getViewDirection();
  const lado = unidad({ x: -v.z, y: 0, z: v.x });
  const base = suma(p.location, por(unidad({ x: v.x, y: 0, z: v.z }), 1.8));
  const abre = i - (CFG.chatarra.piezas - 1) / 2;
  return suma(suma(base, por(lado, abre * 1.3)), { x: 0, y: 0.1 + avance * 1.9, z: 0 });
}

const chatarra = {
  clave: "ataque",
  total: CFG.chatarra.carga,
  inicio(p, a) {
    a.piezas = [];
    for (let i = 0; i < CFG.chatarra.piezas; i++) {
      const ent = intentar(() => p.dimension.spawnEntity(NS + "chatarra", puestoChatarra(p, i, 0)));
      if (ent) a.piezas.push(ent);
    }
    atraerMetal(p);
    sonido(p.dimension, "mob.irongolem.throw", p.location, 0.7);
  },
  tick(p, t, a) {
    a.piezas.forEach((ent, i) => {
      const pos = puestoChatarra(p, i, t / CFG.chatarra.carga);
      intentar(() => ent.teleport(pos));
      particula(p.dimension, NS + "chispa_metal", pos);
    });
  },
  fin(p, a) {
    enfriar(p, "ataque", CFG.chatarra.cd);
    const vista = p.getViewDirection();
    const objetivo = apuntar(p, CFG.chatarra.alcance);
    const meta = objetivo ? pecho(objetivo) : suma(p.getHeadLocation(), por(vista, CFG.chatarra.alcance));
    for (const ent of a.piezas) {
      if (!ent.isValid) continue;
      const pos = ent.location;
      proyectiles.push({
        tipo: "chatarra", ent, p, dim: p.dimension, pos, recorrido: 0, golpeados: new Set(),
        dir: unidad(resta(meta, pos)), dano: CFG.chatarra.dano,
      });
    }
    sonido(p.dimension, "random.anvil_land", p.location, 1.4, 0.6);
  },
  cancelar(p, a) { for (const ent of a.piezas) intentar(() => ent.remove()); },
};

function moverChatarra(pr) {
  if (!pr.ent.isValid) return true;
  const muro = intentar(() => pr.dim.getBlockFromRay(pr.pos, pr.dir, { maxDistance: CFG.chatarra.velocidad }));
  const toca = objetivosCerca(pr.dim, suma(pr.pos, { x: 0, y: -0.8, z: 0 }), 1.8).length > 0;
  if (muro || toca || pr.recorrido > CFG.chatarra.alcance) {
    if (muro || toca) estallar(pr, 2.5);
    intentar(() => pr.ent.remove());
    return true;
  }
  pr.pos = suma(pr.pos, por(pr.dir, CFG.chatarra.velocidad));
  pr.recorrido += CFG.chatarra.velocidad;
  particula(pr.dim, NS + "chispa_metal", pr.pos);
  if (!intentar(() => { pr.ent.teleport(pr.pos); return true; })) { intentar(() => pr.ent.remove()); return true; }
  return false;
}

function desviarProyectiles(p) {
  const centro = pecho(p);
  for (const e of intentar(() => p.dimension.getEntities({ location: centro, maxDistance: CFG.vuelo.radioDesvio })) ?? []) {
    const pr = e.getComponent("minecraft:projectile");
    if (!pr || pr.owner instanceof Player) continue;
    intentar(() => {
      e.clearVelocity();
      e.applyImpulse(por(unidad(resta(e.location, centro)), 1.2));
    });
    particula(p.dimension, NS + "chispa_metal", e.location);
  }
}

const vuelo = {
  clave: "dash",
  total: CFG.vuelo.duracion,
  inicio(p) { sonido(p.dimension, "beacon.activate", p.location, 1.5); },
  tick(p, t) {
    if (t % 2 === 0) {
      const v = p.getViewDirection();
      const f = CFG.vuelo.fuerza;
      intentar(() => p.applyKnockback({ x: v.x * f, z: v.z * f }, v.y * 0.6 + 0.12));
      circulo(p, 1, NS + "chispa_metal", 3, t);
    }
    desviarProyectiles(p);
  },
  fin(p) { aterrizar(p); },
  cancelar(p) { aterrizar(p); },
};
function aterrizar(p) {
  enfriar(p, "dash", CFG.vuelo.cd);
  intentar(() => p.addEffect("slow_falling", 80, { showParticles: false }));
}

const campo = {
  clave: "especial",
  total: CFG.campo.duracion,
  inicio(p, a) {
    a.centro = { ...p.location };
    sonido(p.dimension, "beacon.power", p.location, 0.6);
    for (const q of p.dimension.getPlayers({ location: p.location, maxDistance: CFG.carga.radio })) {
      if (rolDe(q) !== ROLES.portador) continue;
      const e = estado(q);
      e.cargadoHasta = ahora + CFG.carga.duracion;
      q.sendMessage("§6¡El campo magnético potencia tus aros!§r Tu próxima ráfaga lanza todos y golpea el doble.");
      sonido(q.dimension, "conduit.activate", q.location, 1.3);
    }
  },
  tick(p, t, a) {
    if (t % 3 === 0) lineasDeCampo(p.dimension, a.centro, t);
    if (t % 5 !== 0) return;
    desviarProyectiles(p);
    const punto = suma(a.centro, { x: 0, y: 4, z: 0 });
    for (const e of objetivosCerca(p.dimension, a.centro, CFG.campo.radio)) {
      const d = resta(punto, e.location);
      const f = largo(d) > 3 ? 0.6 : 0.1;
      const u = unidad(d);
      intentar(() => e.applyKnockback({ x: u.x * f, z: u.z * f }, e.location.y < punto.y ? 0.35 : 0.05));
    }
  },
  fin(p, a) {
    enfriar(p, "especial", CFG.campo.cd);
    for (const e of objetivosCerca(p.dimension, a.centro, CFG.campo.radio)) {
      danar(e, CFG.campo.dano, p);
      intentar(() => e.applyKnockback({ x: 0, z: 0 }, -1.2));
    }
    particula(p.dimension, "minecraft:huge_explosion_emitter", pecho(p));
    sonido(p.dimension, "random.anvil_land", a.centro, 0.5);
  },
  cancelar(p) { enfriar(p, "especial", CFG.campo.cd / 3); },
};

/** Líneas de un dipolo, r = R·sin²(θ), estiradas en vertical y girando. */
function lineasDeCampo(dim, c, t) {
  const R = 7;
  for (let k = 0; k < 5; k++) {
    const giro = (k / 5) * Math.PI * 2 + t * 0.04;
    for (let j = 0; j < 5; j++) {
      const th = (((j / 5) + t * 0.015) % 1) * Math.PI;
      const r = R * Math.sin(th) ** 2;
      const h = r * Math.sin(th);
      particula(dim, NS + "chispa_metal", {
        x: c.x + Math.cos(giro) * h, y: c.y + 3.5 + r * Math.cos(th) * 1.8, z: c.z + Math.sin(giro) * h,
      });
    }
  }
}

// ---------- Acciones sostenidas ----------
function iniciar(p, def) {
  const a = { def, t: 0, item: enMano(p) };
  estado(p).accion = a;
  def.inicio?.(p, a);
}
function cancelar(p) {
  const e = estado(p);
  const a = e.accion;
  e.accion = undefined;
  a?.def.cancelar?.(p, a);
}
function avanzarAccion(p) {
  const e = estado(p);
  const a = e.accion;
  if (!a) return;
  if (enMano(p) !== a.item) { cancelar(p); return; } // cambió de ranura
  a.t++;
  if (a.t >= a.def.total) { e.accion = undefined; a.def.fin(p, a); } else a.def.tick(p, a.t, a);
}

// ---------- Uso de ítems ----------
world.afterEvents.itemUse.subscribe(({ source: p, itemStack }) => {
  const rol = rolDe(p);
  const pos = rol?.items.indexOf(itemStack.typeId) ?? -1;
  if (pos < 0 || enMano(p) !== itemStack.typeId) return;
  const e = estado(p);
  const clave = pos === 1 ? "dash" : p.isSneaking ? "especial" : "ataque";
  if (clave === "especial" && usarNucleo(p)) { cancelar(p); return; } // el Núcleo tiene prioridad
  if (e.accion) {
    if (e.accion.def === vuelo && clave === "dash") cancelar(p); // tocar otra vez detiene el vuelo
    return;
  }
  if (clave !== "dash" && usarEnReto(p, clave === "especial")) return;
  if (restante(p, clave) > 0) return;
  if (rol === ROLES.portador) {
    if (clave === "ataque") lanzarAros(p);
    else if (clave === "dash") impulsoEstela(p);
    else iniciar(p, nova);
  } else {
    iniciar(p, { ataque: chatarra, dash: vuelo, especial: campo }[clave]);
  }
});

// ---------- Ítems bloqueados ----------
function revisarItems(p) {
  const inv = inventario(p);
  if (!inv) return;
  const debidos = new Set(rolDe(p)?.items ?? []);
  // Un ítem que se está moviendo en el menú vive en el cursor: no hay que duplicarlo.
  const cursor = p.getComponent("minecraft:cursor_inventory")?.item?.typeId;
  if (cursor) debidos.delete(cursor);
  for (let i = 0; i < inv.size; i++) {
    const id = inv.getItem(i)?.typeId;
    if (!id || !ITEMS_PODER.includes(id)) continue;
    if (!debidos.delete(id)) inv.setItem(i, undefined); // sobrante o de otro rol
  }
  for (const id of debidos) {
    if (inv.emptySlotsCount === 0) { p.onScreenDisplay.setActionBar("§cLibera un espacio para recibir tu poder"); return; }
    const it = new ItemStack(id, 1);
    it.lockMode = ItemLockMode.inventory;
    it.keepOnDeath = true;
    inv.addItem(it);
  }
}

// ---------- Órbita visual ----------
function quitarOrbita(e) {
  const o = e.orbita;
  e.orbita = undefined;
  if (!o) return;
  orbitasActivas.delete(o.id);
  intentar(() => o.remove());
}
function actualizarOrbita(p) {
  const e = estado(p);
  const rol = rolDe(p);
  const visible = rol && rol.items.includes(enMano(p));
  if (e.orbita && (!visible || !e.orbita.isValid || e.orbita.typeId !== rol.orbita || e.orbita.dimension.id !== p.dimension.id)) quitarOrbita(e);
  if (!visible) return;
  if (!e.orbita) {
    e.orbita = intentar(() => p.dimension.spawnEntity(rol.orbita, p.location));
    if (!e.orbita) return;
    orbitasActivas.add(e.orbita.id);
  }
  const o = e.orbita;
  intentar(() => {
    o.teleport(suma(p.location, por(p.getVelocity(), 1.5)));
    fijar(o, "activo", !!e.accion);
    if (rol === ROLES.portador) {
      fijar(o, "aros", e.aros);
      fijar(o, "cargado", ahora < e.cargadoHasta);
    }
  });
}
function fijar(o, nombre, valor) {
  if (o.getProperty(NS + nombre) !== valor) o.setProperty(NS + nombre, valor);
}

// ---------- Indicador en pantalla ----------
function mostrarHud(p) {
  const rol = rolDe(p);
  const dia = lineaIncursion(p);
  if (!rol || !rol.items.includes(enMano(p))) {
    if (dia) p.onScreenDisplay.setActionBar(dia);
    return;
  }
  const e = estado(p);
  const parte = (nombre, clave) => {
    const r = restante(p, clave);
    return r > 0 ? `§7${nombre} ${(r / 20).toFixed(1)}s` : `§a${nombre}`;
  };
  let txt = [parte("Ataque", "ataque"), parte("Impulso", "dash"), parte("Especial", "especial")].join(" §8| ");
  if (rol === ROLES.portador) txt += ` §8| §bAros ${e.aros}/${CFG.aros.total}`;
  if (ahora < e.cargadoHasta) txt += ` §6Potenciado ${Math.ceil((e.cargadoHasta - ahora) / 20)}s`;
  p.onScreenDisplay.setActionBar(dia ? `${dia}\n${txt}` : txt);
}

// ---------- Bucle principal ----------
system.runInterval(() => {
  ahora++;
  for (const p of world.getAllPlayers()) {
    if (!p.isValid) continue;
    avanzarAccion(p);
    actualizarOrbita(p);
    if (ahora < (estado(p).rastroHasta ?? 0)) particula(p.dimension, NS + "chispa_cometa", pecho(p));
    if (ahora % 4 === 0 && !retoActivo()) mostrarHud(p);
    if (ahora % 20 === 0) intentar(() => revisarItems(p));
  }
  for (let i = proyectiles.length - 1; i >= 0; i--) {
    const pr = proyectiles[i];
    if (pr.tipo === "aro" ? moverAro(pr) : moverChatarra(pr)) proyectiles.splice(i, 1);
  }
  aplicarDanos();
}, 1);

world.beforeEvents.playerLeave.subscribe(({ player }) => {
  const e = estados.get(player.id);
  estados.delete(player.id);
  if (!e) return;
  const piezas = e.accion?.piezas ?? [];
  system.run(() => { quitarOrbita(e); for (const x of piezas) intentar(() => x.remove()); });
});
world.afterEvents.entityDie.subscribe(({ deadEntity }) => {
  if (deadEntity instanceof Player) cancelar(deadEntity);
}, { entityTypes: ["minecraft:player"] });

// ---------- Comandos ----------
function asignar(p, clave) {
  cancelar(p);
  const e = estado(p);
  e.cd = {};
  e.cargadoHasta = 0;
  p.setDynamicProperty(NS + "rol", clave);
  anotarPoder(p, clave);
  revisarItems(p);
  if (!clave) { p.sendMessage("Ya no tienes poderes."); return; }
  p.onScreenDisplay.setTitle(ROLES[clave].nombre, { fadeInDuration: 5, stayDuration: 50, fadeOutDuration: 15 });
  p.sendMessage(`Tu poder: ${ROLES[clave].nombre}\n§7Ítem 1: usar = ataque; agachado + usar = especial.\nÍtem 2: usar = impulso.`);
  sonido(p.dimension, "random.levelup", p.location);
}

function sortear(lista = world.getAllPlayers()) {
  const js = [...lista];
  for (let i = js.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [js[i], js[j]] = [js[j], js[i]];
  }
  const claves = Math.random() < 0.5 ? ["portador", "forjador"] : ["forjador", "portador"];
  js.forEach((p, i) => asignar(p, claves[i % 2]));
}

const claveRol = (p) => p.getDynamicProperty(NS + "rol");
/** Reparte poderes solo si hace falta: el reto necesita los dos cuando hay varios jugadores. */
function iniciarReto(p, dificultad, modo) {
  const cerca = p.dimension.getPlayers({ location: p.location, maxDistance: 48 });
  if (!escenaActiva()) {
    const presentes = new Set(cerca.map(claveRol).filter(Boolean));
    if (cerca.length === 1) { if (!claveRol(p)) asignar(p, "portador"); }
    else if (cerca.length === 2) { if (presentes.size < 2) sortear(cerca); }
    else if (presentes.size < 2 || cerca.every(claveRol)) {
      // Con tres o más, dos reciben poder y los demás quedan libres para que el alba elija
      const orden = cerca.map((q) => [Math.random(), q]).sort((a, b) => a[0] - b[0]).map((x) => x[1]);
      sortear(orden.slice(0, 2));
      for (const q of orden.slice(2)) if (claveRol(q)) asignar(q, undefined);
    }
  }
  alternarEscena(p, { ligera: modo === "ligera", dificultad, roles: { rol: claveRol, principal: (q) => enMano(q) === rolDe(q)?.items[0] } });
}

conectarPoderes({ rol: claveRol, asignar, principal: (p) => enMano(p) === rolDe(p)?.items[0] });

system.beforeEvents.startup.subscribe(({ customCommandRegistry: reg }) => {
  const base = { permissionLevel: CommandPermissionLevel.GameDirectors, cheatsRequired: false };
  const ok = { status: CustomCommandStatus.Success };
  const paraJugador = (origen, fn) => {
    const p = origen.sourceEntity;
    if (!(p instanceof Player)) return { status: CustomCommandStatus.Failure, message: "Úsalo como jugador." };
    system.run(() => fn(p));
    return ok;
  };
  reg.registerEnum(NS + "rol", Object.keys(ROLES));
  reg.registerCommand({ ...base, name: NS + "sortear", description: "Reparte los poderes al azar" }, () => {
    system.run(() => sortear());
    return ok;
  });
  reg.registerCommand({
    ...base, name: NS + "poder", description: "Elige tu poder para probarlo",
    mandatoryParameters: [{ name: NS + "rol", type: CustomCommandParamType.Enum }],
  }, (origen, rol) => paraJugador(origen, (p) => asignar(p, rol)));
  reg.registerEnum(NS + "modo", ["completa", "ligera"]);
  reg.registerCommand({
    ...base, name: NS + "escena", description: "Muestra la escena final; repite el comando para detenerla",
    optionalParameters: [{ name: NS + "modo", type: CustomCommandParamType.Enum }],
  }, (origen, modo) => paraJugador(origen, (p) => alternarEscena(p, { ligera: modo === "ligera" })));
  reg.registerEnum(NS + "dificultad", Object.keys(DIFICULTADES));
  reg.registerCommand({
    ...base, name: NS + "reto", description: "Juega el choque de los dos cielos; repite el comando para detenerlo",
    optionalParameters: [
      { name: NS + "dificultad", type: CustomCommandParamType.Enum },
      { name: NS + "modo", type: CustomCommandParamType.Enum }],
  }, (origen, dificultad, modo) => paraJugador(origen, (p) => iniciarReto(p, dificultad, modo)));
  reg.registerEnum(NS + "duracion", Object.keys(DURACIONES));
  reg.registerEnum(NS + "final", ["reto", "animacion"]);
  reg.registerCommand({
    ...base, name: NS + "iniciar", description: "Empieza la incursión de 8 días",
    optionalParameters: [
      { name: NS + "duracion", type: CustomCommandParamType.Enum }, { name: NS + "dificultad", type: CustomCommandParamType.Enum },
      { name: NS + "final", type: CustomCommandParamType.Enum }],
  }, (origen, duracion, dificultad, final) => paraJugador(origen, (p) => iniciarIncursion(p, duracion, dificultad, final)));
  reg.registerCommand({ ...base, name: NS + "detener", description: "Cancela la incursión" }, (origen) => paraJugador(origen, detenerIncursion));
  reg.registerCommand({
    ...base, name: NS + "dia", description: "Salta a un día de la incursión, para probar",
    mandatoryParameters: [{ name: "numero", type: CustomCommandParamType.Integer }],
  }, (origen, n) => paraJugador(origen, (p) => saltarADia(p, n)));
  reg.registerCommand({ ...base, name: NS + "quitar", description: "Quita tu poder" },
    (origen) => paraJugador(origen, (p) => asignar(p, undefined)));
});
