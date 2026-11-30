"""Foto für das LCD des Bilderrahmens CF106F (10,1", 1280x800, Android) aufbereiten.

Ausgabe ist ein JPEG in nativer Displaygröße (Querformat). Die App zeigt es unverändert im Vollbild.
"""

from __future__ import annotations

import io

from PIL import Image, ImageEnhance, ImageFilter, ImageOps

try:  # HEIC-Fotos vom iPhone
    from pillow_heif import register_heif_opener

    register_heif_opener()
except ImportError:  # pragma: no cover
    pass

PANEL_W, PANEL_H = 1280, 800  # nativ Querformat
JPEG_QUALITY = 90


def _fit(img: Image.Image, size: tuple[int, int]) -> Image.Image:
    """Gleiche Ausrichtung: auf Format zuschneiden. Andere Ausrichtung: einpassen vor unscharfem Hintergrund."""
    tw, th = size
    same_orientation = (img.width >= img.height) == (tw >= th)
    if same_orientation:
        return ImageOps.fit(img, size, method=Image.Resampling.LANCZOS, centering=(0.5, 0.4))
    # Hintergrund: dasselbe Foto bildfüllend, stark weichgezeichnet und abgedunkelt
    background = ImageOps.fit(img, (tw // 8, th // 8), method=Image.Resampling.BILINEAR)
    background = background.filter(ImageFilter.GaussianBlur(4)).resize(size, Image.Resampling.BILINEAR)
    background = ImageEnhance.Brightness(background).enhance(0.45)
    contained = ImageOps.contain(img, size, method=Image.Resampling.LANCZOS)
    background.paste(contained, ((tw - contained.width) // 2, (th - contained.height) // 2))
    return background


def render(photo: bytes, orientation: str = "landscape") -> bytes:
    """Foto (JPEG/PNG/HEIC …) -> JPEG in 1280x800 für den Rahmen."""
    img = Image.open(io.BytesIO(photo))
    img = ImageOps.exif_transpose(img).convert("RGB")
    if orientation in ("portrait", "portrait-flipped"):
        # Rahmen steht hochkant: im Hochformat zuschneiden, dann in die native Querlage drehen
        # (portrait: 90° gegen den Uhrzeigersinn, portrait-flipped: andere Schmalseite, 90° im Uhrzeigersinn)
        turn = Image.Transpose.ROTATE_90 if orientation == "portrait" else Image.Transpose.ROTATE_270
        img = _fit(img, (PANEL_H, PANEL_W)).transpose(turn)
    else:
        img = _fit(img, (PANEL_W, PANEL_H))
    out = io.BytesIO()
    img.save(out, "JPEG", quality=JPEG_QUALITY, optimize=True)
    return out.getvalue()
