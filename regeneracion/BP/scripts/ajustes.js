// Regeneración - Ajustes. 20 ticks = 1 segundo; 2 puntos de vida = 1 corazón.
export const REGEN = { espera: 60, cada: 10, puntos: 1 }; // sin recibir daño por "espera" ticks, cura "puntos" cada "cada" ticks
export const CRECER = { brazo_d: 80, brazo_i: 80, pierna_d: 80, pierna_i: 80, cabeza: 60, vientre: 90, torso: 30, vertical: 30, diagonal: 30 }; // ticks antes de que empiece a reconstruirse cada parte
/** Lo que dura la reconstrucción: hueso, músculo y piel. Va junto con las animaciones "crece". */
export const RECONSTRUIR = 26;
export const RECONSTRUIR_TORSO = 44;
export const PERDIDA = {
  organo: 0.5, // probabilidad de que una explosión también lance un órgano
  explosionFuerte: 14, // desde este daño, una explosión arranca dos partes
  golpeFuerte: 9, probabilidadGolpe: 0.25, // golpes y proyectiles
  caida: 7, // desde este daño de caída se pierde una pierna
};
export const INMORTAL = true; // false: los golpes mortales sí matan
export const COLAPSO = 60; // ticks tirado después de un golpe mortal
/** Si el golpe mortal viene de una de estas armas, te parte a la mitad. */
export const ARMA_QUE_PARTE = /sword/;
/** Criaturas que atacan con espada, por si el juego no informa qué llevan en la mano. */
export const CON_ESPADA = /wither_skeleton|zombie_pigman|vex/;
export const CAMARA_AL_PARTIRTE = true; // muestra la escena en tercera persona
/** Cortes posibles; se elige uno al azar. Quita los que no quieras. */
export const CORTES = ["torso", "vertical", "diagonal"];
/** Órganos que salen volando con cada corte. Déjalos vacíos, [], si no los quieres. */
export const ORGANOS = {
  torso: ["higado", "intestino", "pulmon"],
  vertical: ["cerebro", "corazon", "pulmon", "intestino"],
  diagonal: ["corazon", "pulmon", "higado"],
};
export const ACELERAR = { cura: 6, cd: 400 };
export const BRAZAZO = { dano: 8, alcance: 18, velocidad: 1.2, cd: 40 };
export const MAX_PARTES = 32; // partes tiradas al mismo tiempo
export const DURAN = 300; // ticks que permanecen en el suelo
/** Criaturas que no sangran. */
export const SIN_SANGRE = /skeleton|stray|bogged|parched|golem|blaze|breeze|vex|allay|slime|magma_cube|shulker|armor_stand|wither|creaking|ghast|item|minecart|boat|painting|crystal|doscielos:|regeneracion:/;
