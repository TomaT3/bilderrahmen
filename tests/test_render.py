import io

from PIL import Image

from bilderrahmen.render import PANEL_H, PANEL_W, render


def photo(w, h, color=(200, 120, 40), exif_orientation=None, marker=False):
    img = Image.new("RGB", (w, h), color)
    if marker:
        # obere Hälfte schwarz, untere weiß
        img.paste((0, 0, 0), (0, 0, w, h // 2))
        img.paste((255, 255, 255), (0, h // 2, w, h))
    buf = io.BytesIO()
    kwargs = {}
    if exif_orientation:
        exif = Image.Exif()
        exif[0x0112] = exif_orientation
        kwargs["exif"] = exif
    img.save(buf, "JPEG", quality=95, **kwargs)
    return buf.getvalue()


def decode(data):
    img = Image.open(io.BytesIO(data))
    assert img.format == "JPEG"
    return img.convert("RGB")


def dark(px):
    return sum(px) < 150


def light(px):
    return sum(px) > 600


def test_panel_is_1280x800_landscape():
    assert (PANEL_W, PANEL_H) == (1280, 800)


def test_output_is_jpeg_in_panel_size():
    assert decode(render(photo(4000, 3000))).size == (PANEL_W, PANEL_H)


def test_colors_are_kept():
    # LCD: keine Palette, kein Dithering, Farbe bleibt (bis auf JPEG-Rundung) erhalten
    r, g, b = decode(render(photo(4000, 3000, (90, 160, 210)))).getpixel((PANEL_W // 2, PANEL_H // 2))
    assert abs(r - 90) < 8 and abs(g - 160) < 8 and abs(b - 210) < 8


def test_landscape_is_default_and_not_rotated():
    # Querformat-Foto, oben schwarz / unten weiß, quer hängender Rahmen: bleibt oben schwarz
    img = decode(render(photo(1600, 1000, marker=True)))
    assert dark(img.getpixel((PANEL_W // 2, 10)))
    assert light(img.getpixel((PANEL_W // 2, PANEL_H - 10)))


def test_portrait_device_rotates_portrait_photo():
    # Hochformat-Foto, oben schwarz / unten weiß, hochkant hängender Rahmen:
    # nach 90° Drehung gegen den Uhrzeigersinn liegt Schwarz links, Weiß rechts
    img = decode(render(photo(1000, 1600, marker=True), "portrait"))
    assert dark(img.getpixel((10, PANEL_H // 2)))
    assert light(img.getpixel((PANEL_W - 10, PANEL_H // 2)))


def test_portrait_flipped_device_rotates_the_other_way():
    # Rahmen steht auf der anderen Schmalseite: 90° im Uhrzeigersinn, Schwarz (oben im Foto) liegt rechts
    img = decode(render(photo(1000, 1600, marker=True), "portrait-flipped"))
    assert dark(img.getpixel((PANEL_W - 10, PANEL_H // 2)))
    assert light(img.getpixel((10, PANEL_H // 2)))


def test_exif_rotation_applied():
    # Pixel liegen hochkant (oben schwarz), EXIF 6 = 90° im Uhrzeigersinn drehen -> schwarz rechts
    img = decode(render(photo(1000, 1600, marker=True, exif_orientation=6)))
    assert dark(img.getpixel((PANEL_W - 10, PANEL_H // 2)))
    assert light(img.getpixel((10, PANEL_H // 2)))


def test_other_orientation_is_contained_on_dimmed_background():
    # Hochformat-Foto in Querformat-Rahmen: ganz zu sehen, links und rechts abgedunkelter Hintergrund aus dem Foto
    img = decode(render(photo(1200, 1600, (240, 240, 240))))
    center = img.getpixel((PANEL_W // 2, PANEL_H // 2))
    edge = img.getpixel((5, PANEL_H // 2))
    assert light(center)
    assert sum(edge) < sum(center) * 0.6
    assert sum(edge) > 150  # kein reines Schwarz, sondern das gedimmte Foto
