// Dos Cielos - Todo lo que conviene editar está aquí.
// El tiempo se mide en ticks: 20 ticks = 1 segundo. Distancias en bloques. 2 de daño = 1 corazón.
// "cd" es el tiempo de espera antes de poder usar la habilidad otra vez.

// ---------- Poderes ----------
export const CFG = {
  // "total" no debe pasar de 7: es la cantidad de aros que tiene el modelo
  aros: { total: 7, porRafaga: 3, dano: 6, alcance: 26, velocidad: 1.3, cd: 12 },
  estela: { fuerza: 2.6, alto: 0.75, cd: 50 },
  nova: { radio: 9, dano: 12, carga: 16, cd: 240 },
  chatarra: { piezas: 3, dano: 8, alcance: 30, velocidad: 1.5, carga: 12, cd: 28 },
  vuelo: { duracion: 80, fuerza: 0.9, cd: 140, radioDesvio: 5 },
  campo: { radio: 12, duracion: 60, dano: 14, cd: 300 },
  carga: { radio: 10, duracion: 200 }, // bono que el Forjador da a los aros
};

// ---------- Reto ----------
/** segundos: tiempo mínimo de carga; ritmo: frecuencia de problemas; mecha: ticks para salvar un aro. */
export const DIFICULTADES = {
  facil: { segundos: 45, ritmo: 0.75, mecha: 170 },
  normal: { segundos: 65, ritmo: 1, mecha: 130 },
  dificil: { segundos: 85, ritmo: 1.4, mecha: 95 },
};
export const ROTOS_PARA_CEDER = 4;
export const MAX_PARCHES = 2;
export const RADIO_ZONA = 26;
export const VUELO_METEORO = 80;
export const AVISO_PULSO = 45;
export const ESPERA = { facil: 45, normal: 30, dificil: 20 }; // segundos para que el elegido llegue al centro

// ---------- Escena final ----------
/** Momento del resplandor desde que el elegido llega al centro. El sonido "ascenso" dura lo mismo: si cambias uno, cambia el otro. */
export const RESPLANDOR = 9 * 20;
export const TEXTOS = {
  heraldo: "§eHeraldo del Alba",
  victoria: "§eAmaneció",
  victoriaSub: "El otro cielo se aleja",
  derrota: "§cLos cielos chocaron",
  derrotaSub: "Nadie llegó al centro a tiempo",
};

// ---------- Incursión de 8 días ----------
/** Ticks que dura cada día. normal: 2 h 40 min en total; rapida: 15 min; prueba: unos 4 min. */
export const DURACIONES = { normal: 24000, rapida: 2250, prueba: 600 };
export const INCURSION = {
  gracia: 180, // segundos antes de pasar el poder de alguien que se desconectó
  maxDistancia: 50, // distancia máxima del Núcleo al primer elegido
  radioNucleo: 10, // qué tan cerca hay que estar para activarlo
  ventana: 5, // segundos entre una activación y la otra
};
/** Título y subtítulo de cada día. */
export const AVISOS = [
  ["§eDía 1", "Hay algo nuevo en el cielo"],
  ["§eDía 2", "El suelo empezó a temblar"],
  ["§eDía 3", "El horizonte cambió de color"],
  ["§6Día 4", "Ya se distinguen sus mares"],
  ["§6Día 5", "La gravedad empieza a fallar"],
  ["§6Día 6", "Se puede oír desde aquí"],
  ["§cDía 7", "La tormenta no se detiene"],
  ["§cDía 8", "Busquen el Núcleo"],
];
