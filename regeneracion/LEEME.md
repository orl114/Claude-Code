# Regeneración

Tu personaje pierde partes, sangra y las vuelve a crecer. No cambia tu skin.
Las partes que caen usan la textura de Steve del propio juego; el mod no la incluye, solo la llama. Requiere Minecraft Bedrock 1.26.10 o posterior.

## Comandos (anfitrión u operador)

- `/regeneracion:poder` y `/regeneracion:quitar`
- `/regeneracion:arrancar <brazo_d|brazo_i|pierna_d|pierna_i|cabeza|torso|vertical|diagonal|vientre|organos|azar>`: para probar; `torso` corta por la cintura
- `/regeneracion:colores <piel> <camisa> <pantalon> <pelo>`: cambia a Steve por piel y ropa del color que elijas
- `/regeneracion:steve`: vuelve a las partes de Steve
- `/regeneracion:sangre <si|no>`: con `no` sale polvo claro

## Editar

Los números están en `BP/scripts/ajustes.js`. Para instalarlo de nuevo, comprime **solo** `BP` y `RP` juntas en un ZIP y cambia la
extensión a `.mcaddon`, o ejecuta `python tools/generar.py empaquetar`. Sin la palabra `empaquetar`, ese programa vuelve a crear
modelos, texturas y sonidos, y borra lo que hayas cambiado a mano en ellos.
