import importlib.util
import io
import zipfile
from pathlib import Path

from PIL import Image

_spec = importlib.util.spec_from_file_location(
    "bootanimation", Path(__file__).resolve().parents[1] / "android" / "bootanimation.py"
)
bootanimation = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(bootanimation)

DESC = b"1280 800 10\np 1 0 part0\n"


def frame() -> bytes:
    # Schwarzes Bild mit weißem Balken oberhalb der Mitte (wie der obere Teil des Logos)
    img = Image.new("RGB", (1280, 800), "black")
    img.paste((255, 255, 255), (560, 250, 720, 300))
    out = io.BytesIO()
    img.save(out, "JPEG", quality=95)
    return out.getvalue()


def make_zip(path: Path) -> None:
    with zipfile.ZipFile(path, "w", zipfile.ZIP_STORED) as z:
        z.writestr("desc.txt", DESC)
        z.writestr("part0/", b"")
        z.writestr("part0/001.jpg", frame())


def test_portrait_flipped_turns_clockwise_and_keeps_zip_layout(tmp_path):
    src, dst = tmp_path / "in.zip", tmp_path / "out.zip"
    make_zip(src)
    assert bootanimation.rotate_zip(str(src), str(dst), "portrait-flipped") == 1
    with zipfile.ZipFile(dst) as z:
        assert [i.filename for i in z.infolist()] == ["desc.txt", "part0/", "part0/001.jpg"]
        assert all(i.compress_type == zipfile.ZIP_STORED for i in z.infolist())
        assert z.read("desc.txt") == DESC
        img = Image.open(io.BytesIO(z.read("part0/001.jpg"))).convert("L")
    assert img.size == (1280, 800)
    # Oben in der Mitte wandert bei 90° im Uhrzeigersinn nach rechts in die Mitte
    assert img.getpixel((640 + 115, 400)) > 200
    assert img.getpixel((640 - 115, 400)) < 50
    assert img.getpixel((640, 275)) < 50


def test_portrait_turns_counterclockwise(tmp_path):
    img = Image.open(io.BytesIO(bootanimation.rotate_frame(frame(), "portrait"))).convert("L")
    assert img.getpixel((640 - 115, 400)) > 200
    assert img.getpixel((640 + 115, 400)) < 50
