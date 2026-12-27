# Dos Cielos: guía para editar

## Qué editar

| Quiero cambiar | Archivo | Programa |
|---|---|---|
| Daño, esperas, dificultad, textos, segundo del resplandor | `BP/scripts/ajustes.js` | VS Code o Bloc de notas |
| Días, Núcleo y planeta en el cielo | `BP/scripts/incursion.js` | VS Code |
| Poderes | `BP/scripts/main.js` | VS Code |
| Escena, cámaras y final | `BP/scripts/escena.js` | VS Code |
| Reglas del reto | `BP/scripts/reto.js` | VS Code |
| Texturas | `RP/textures/` | Paint.NET, GIMP o Blockbench |
| Modelos | `RP/models/entity/*.geo.json` | Blockbench |
| Animaciones | `RP/animations/` | VS Code o Blockbench |
| Partículas | `RP/particles/` | VS Code o Snowstorm |
| Efectos de sonido | `RP/sounds/doscielos/*.ogg` (conserva el nombre) | Audacity, en mono y OGG |

Las texturas de cristales, planeta y halo usan la transparencia para el brillo: menos opacidad es más luz propia.
Usa un editor que conserve el canal alfa.

## Volver a armar el mod

1. Sube el número de versión en `BP/manifest.json` y `RP/manifest.json` (en todos los lugares donde aparece, incluida la
   dependencia de BP hacia RP), para que Minecraft lo tome como actualización.
2. **Con Python:** ejecuta `python tools/empaquetar.py`. También avisa si un JSON quedó mal escrito.
3. **Sin Python:** entra a la carpeta del proyecto, selecciona **solo** `BP` y `RP` (no la carpeta que las contiene), comprímelas juntas en un `.zip` y cambia la extensión a `.mcaddon`.

## Probar más rápido en Windows

Copia `BP` dentro de `development_behavior_packs` y `RP` dentro de `development_resource_packs`, en la carpeta `com.mojang`.
Así, los cambios se cargan al volver a entrar al mundo, sin importar el archivo cada vez.

## Cuidado con `tools/generar.py`

Ese programa vuelve a crear los modelos, texturas y JSON, y **borra lo que hayas cambiado a mano en ellos**.
Úsalo solo si prefieres editar el diseño desde el código (necesita `pip install pillow numpy`).

## Comandos

- `/doscielos:iniciar [normal|rapida|prueba] [facil|normal|dificil] [reto|animacion]`: incursión de 8 días
- `/doscielos:dia <1 a 8>` para saltar de día y `/doscielos:detener` para cancelarla
- `/doscielos:poder portador` o `forjador`, `/doscielos:sortear`, `/doscielos:quitar`
- `/doscielos:escena [completa|ligera]`
- `/doscielos:reto [facil|normal|dificil] [completa|ligera]`
