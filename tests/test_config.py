from datetime import time

import pytest

from bilderrahmen.config import load_config

YAML = """
timezone: Europe/Berlin
devices:
  - id: oma-opa
    album: Rahmen Oma+Opa
    orientation: landscape
    wake: "07:30"
"""


def write(tmp_path, text=YAML):
    path = tmp_path / "devices.yaml"
    path.write_text(text, encoding="utf-8")
    return path


def test_loads_device_with_password_from_env(tmp_path):
    cfg = load_config(write(tmp_path), {"FRAME_PASSWORD_OMA_OPA": "x" * 20})
    dev = cfg.devices["oma-opa"]
    assert dev.album == "Rahmen Oma+Opa"
    assert dev.orientation == "landscape"
    assert dev.wake == time(7, 30)
    assert dev.password == "x" * 20


def test_missing_or_short_password_rejected(tmp_path):
    with pytest.raises(ValueError, match="FRAME_PASSWORD_OMA_OPA"):
        load_config(write(tmp_path), {"FRAME_PASSWORD_OMA_OPA": "kurz"})


def test_invalid_id_rejected(tmp_path):
    with pytest.raises(ValueError, match="Geräte-ID"):
        load_config(write(tmp_path, "devices:\n  - id: Oma/../x\n    album: a\n"), {})


def test_orientation_defaults_to_landscape(tmp_path):
    cfg = load_config(write(tmp_path, "devices:\n  - id: oma\n    album: a\n"), {"FRAME_PASSWORD_OMA": "x" * 20})
    assert cfg.devices["oma"].orientation == "landscape"


@pytest.mark.parametrize("value", ["landscape", "portrait", "portrait-flipped"])
def test_orientation_values_accepted(tmp_path, value):
    text = f"devices:\n  - id: oma\n    album: a\n    orientation: {value}\n"
    assert load_config(write(tmp_path, text), {"FRAME_PASSWORD_OMA": "x" * 20}).devices["oma"].orientation == value


def test_invalid_orientation_rejected(tmp_path):
    text = "devices:\n  - id: oma\n    album: a\n    orientation: hochkant\n"
    with pytest.raises(ValueError, match="orientation"):
        load_config(write(tmp_path, text), {"FRAME_PASSWORD_OMA": "x" * 20})


def test_display_times_default_and_override(tmp_path):
    env = {"FRAME_PASSWORD_OMA": "x" * 20}
    dev = load_config(write(tmp_path, "devices:\n  - id: oma\n    album: a\n"), env).devices["oma"]
    assert (dev.display_on, dev.display_off) == (time(7, 0), time(22, 0))
    text = 'devices:\n  - id: oma\n    album: a\n    display_on: "06:30"\n    display_off: "21:15"\n'
    dev = load_config(write(tmp_path, text), env).devices["oma"]
    assert (dev.display_on, dev.display_off) == (time(6, 30), time(21, 15))


@pytest.mark.parametrize("value", ["25:00", "7", "07:60", "abends"])
def test_invalid_time_rejected(tmp_path, value):
    text = f'devices:\n  - id: oma\n    album: a\n    display_off: "{value}"\n'
    with pytest.raises(ValueError, match="display_off"):
        load_config(write(tmp_path, text), {"FRAME_PASSWORD_OMA": "x" * 20})
