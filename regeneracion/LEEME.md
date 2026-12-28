# Regeneración

Tu personaje pierde partes, sangra y las vuelve a crecer. No cambia tu skin.
Las partes que caen usan la textura de Steve del propio juego; el mod no la incluye, solo la llama. Requiere Minecraft Bedrock 1.26.10 o posterior.

## Comandos (anfitrión u operador)

- `/regeneracion:poder` y `/regeneracion:quitar`
- `/regeneracion:arrancar <brazo_d|brazo_i|pierna_d|pierna_i|cabeza|torso|vertical|diagonal|vientre|pecho|espalda|mano_d|mano_i|pie_d|pie_i|columna|reventar|calcinado|aplastado|organos|azar>`: para probar; `torso` corta por la cintura
- `/regeneracion:colores <piel> <camisa> <pantalon> <pelo>`: cambia a Steve por piel y ropa del color que elijas
- `/regeneracion:steve`: vuelve a las partes de Steve
- `/regeneracion:sangre <si|no>`: con `no` sale polvo claro

## Ítems

- **Pulso Vital:** te regenera al instante.
- **Brazo Arrojadizo:** te arrancas un brazo y lo lanzas.
- **Garra:** apunta a un zombi o jugador a menos de 3.5 bloques y úsala. No cambies de ranura.

Contra jugadores hace falta que el mundo tenga PvP activado. Para impedirlo siempre, pon `CONTRA_JUGADORES` en `false` en `ajustes.js`.

## Editar

Los números están en `BP/scripts/ajustes.js`. Para instalarlo de nuevo, comprime **solo** `BP` y `RP` juntas en un ZIP y cambia la
extensión a `.mcaddon`, o ejecuta `python tools/generar.py empaquetar`. Sin la palabra `empaquetar`, ese programa vuelve a crear
modelos, texturas y sonidos, y borra lo que hayas cambiado a mano en ellos.
