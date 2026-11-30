"""Bootanimation des CF106F für einen hochkant stehenden Rahmen drehen.

Die Animation ab Werk (/system/media/bootanimation.zip, 1280x800, Logo mittig auf Schwarz) ist für das Querformat
gemacht. Das Skript dreht jedes Bild um 90° um die Bildmitte und behält 1280x800, damit desc.txt gleich bleibt.

    python android/bootanimation.py original.zip gedreht.zip portrait-flipped

Die Richtung heißt wie `orientation` in devices.yaml: portrait = gegen den Uhrzeigersinn, portrait-flipped = im
Uhrzeigersinn. Einspielen siehe README ("Startlogo").
"""

from __future__ import annotations

import io
import sys
import zipfile

from PIL import Image

ANGLES = {"portrait": 90, "portrait-flipped": -90, "landscape": 0}  # PIL: positiv = gegen den Uhrzeigersinn


def rotate_frame(data: bytes, orientation: str) -> bytes:
    img = Image.open(io.BytesIO(data))
    fmt = img.format
    rotated = img.convert("RGB").rotate(ANGLES[orientation], resample=Image.Resampling.BICUBIC, fillcolor="black")
    out = io.BytesIO()
    rotated.save(out, fmt, **({"quality": 92} if fmt == "JPEG" else {}))
    return out.getvalue()


def rotate_zip(src: str, dst: str, orientation: str) -> int:
    """Dreht alle Bilder; Reihenfolge, Ordner und desc.txt bleiben. Android verlangt ein unkomprimiertes Zip."""
    count = 0
    with zipfile.ZipFile(src) as zin, zipfile.ZipFile(dst, "w", zipfile.ZIP_STORED) as zout:
        for info in zin.infolist():
            data = zin.read(info)
            if info.filename.lower().endswith((".jpg", ".jpeg", ".png")):
                data = rotate_frame(data, orientation)
                count += 1
            zout.writestr(zipfile.ZipInfo(info.filename, info.date_time), data, zipfile.ZIP_STORED)
    return count


if __name__ == "__main__":
    if len(sys.argv) != 4 or sys.argv[3] not in ANGLES:
        sys.exit(f"Aufruf: {sys.argv[0]} original.zip gedreht.zip {{{'|'.join(ANGLES)}}}")
    print(f"{rotate_zip(*sys.argv[1:])} Bilder gedreht")
