# Regeneración

Tu personaje pierde partes, sangra y las vuelve a crecer. No cambia tu skin. Requiere Minecraft Bedrock 1.26.10 o posterior.

## Comandos (anfitrión u operador)

- `/regeneracion:poder` y `/regeneracion:quitar`
- `/regeneracion:arrancar <brazo_d|brazo_i|pierna_d|pierna_i|cabeza|azar>`: para probar
- `/regeneracion:colores <piel> <camisa> <pantalon> <pelo>`: colores de las partes que caen
- `/regeneracion:sangre <si|no>`: con `no` sale polvo claro

## Editar

Los números están en `BP/scripts/ajustes.js`. Para instalarlo de nuevo, comprime **solo** `BP` y `RP` juntas en un ZIP y cambia la
extensión a `.mcaddon`, o ejecuta `python tools/generar.py empaquetar`. Sin la palabra `empaquetar`, ese programa vuelve a crear
modelos, texturas y sonidos, y borra lo que hayas cambiado a mano en ellos.
