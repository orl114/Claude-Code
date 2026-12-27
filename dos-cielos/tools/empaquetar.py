"""Junta BP y RP en dist/DosCielos.mcaddon sin cambiar nada más. Solo necesita Python.
Uso: python tools/empaquetar.py"""
import json, zipfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent


def empaquetar():
    for f in [*RAIZ.glob("BP/**/*.json"), *RAIZ.glob("RP/**/*.json")]:
        try:
            json.loads(f.read_text(encoding="utf-8"))
        except ValueError as err:
            raise SystemExit(f"Error de formato en {f.relative_to(RAIZ)}: {err}")
    destino = RAIZ / "dist" / "DosCielos.mcaddon"
    destino.parent.mkdir(exist_ok=True)
    with zipfile.ZipFile(destino, "w", zipfile.ZIP_DEFLATED) as z:
        for base in ("BP", "RP"):
            for f in sorted((RAIZ / base).rglob("*")):
                if f.is_file():
                    z.write(f, f"DosCielos_{base}/{f.relative_to(RAIZ / base).as_posix()}")
    print("Listo:", destino)


if __name__ == "__main__":
    empaquetar()
