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
