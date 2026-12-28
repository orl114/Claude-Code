# Remiendos

Un inmortal cosido con parches: se le caen las partes, sangra y vuelve a crecer. Requiere Minecraft Bedrock 1.26.10 o posterior.

## Comandos (anfitrión u operador)

- `/remiendos:poder` y `/remiendos:quitar`
- `/remiendos:arrancar <brazo_d|brazo_i|pierna_d|pierna_i|cabeza|azar>`: para probar
- `/remiendos:sangre <si|no>`: con `no` sale algodón

## Editar

Los números están en `BP/scripts/ajustes.js`. Para instalarlo de nuevo, comprime **solo** `BP` y `RP` juntas en un ZIP y cambia la
extensión a `.mcaddon`, o ejecuta `python tools/generar.py empaquetar`. Sin la palabra `empaquetar`, ese programa vuelve a crear
modelos, texturas y sonidos, y borra lo que hayas cambiado a mano en ellos.
