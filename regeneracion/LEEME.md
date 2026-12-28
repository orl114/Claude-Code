# Regeneración

Tu personaje pierde partes, sangra y las vuelve a crecer. No cambia tu skin.
Las partes que caen usan la textura de Steve del propio juego; el mod no la incluye, solo la llama. Requiere Minecraft Bedrock 1.26.10 o posterior.

## Comandos (anfitrión u operador)

- `/regeneracion:poder` y `/regeneracion:quitar`
- `/regeneracion:arrancar <brazo_d|brazo_i|pierna_d|pierna_i|cabeza|torso|vertical|diagonal|vientre|pecho|espalda|mano_d|mano_i|pie_d|pie_i|columna|reventar|calcinado|aplastado|organos|azar>`: para probar; `torso` corta por la cintura
- `/regeneracion:colores <piel> <camisa> <pantalon> <pelo>`: cambia a Steve por piel y ropa del color que elijas
- `/regeneracion:steve`: vuelve a las partes de Steve
- `/regeneracion:sangre <si|no>`: con `no` sale polvo claro

## Arrancar la cabeza a un zombi

Con el Pulso Vital en la mano, agáchate, apunta a un zombi a menos de 3.5 bloques y usa el ítem. No cambies de ranura.

## Editar

Los números están en `BP/scripts/ajustes.js`. Para instalarlo de nuevo, comprime **solo** `BP` y `RP` juntas en un ZIP y cambia la
extensión a `.mcaddon`, o ejecuta `python tools/generar.py empaquetar`. Sin la palabra `empaquetar`, ese programa vuelve a crear
modelos, texturas y sonidos, y borra lo que hayas cambiado a mano en ellos.
