"""Gerätekonfiguration aus devices.yaml, Geheimnisse aus Umgebungsvariablen."""

from __future__ import annotations

import os
import re
from dataclasses import dataclass
from datetime import time
from pathlib import Path
from typing import Mapping

import yaml

_ID_RE = re.compile(r"^[a-z0-9][a-z0-9-]{0,31}$")
_TIME_RE = re.compile(r"^([01]?\d|2[0-3]):([0-5]\d)$")
# landscape = quer (nativ); portrait / portrait-flipped = hochkant auf der einen bzw. anderen Schmalseite
ORIENTATIONS = ("landscape", "portrait", "portrait-flipped")


@dataclass(frozen=True)
class Device:
    id: str
    album: str
    password: str
    orientation: str = "landscape"  # siehe ORIENTATIONS
    wake: time = time(6, 0)  # ab dieser Uhrzeit gibt es das neue Tagesbild
    # Display an von display_on bis display_off (Ortszeit); gleiche Uhrzeiten = immer an
    display_on: time = time(7, 0)
    display_off: time = time(22, 0)


@dataclass(frozen=True)
class Config:
    devices: Mapping[str, Device]
    timezone: str = "Europe/Berlin"


def password_env_name(device_id: str) -> str:
    return "FRAME_PASSWORD_" + device_id.upper().replace("-", "_")


def _parse_time(dev_id: str, key: str, value: object) -> time:
    match = _TIME_RE.match(str(value))
    if not match:
        raise ValueError(f"{dev_id}: {key} muss als HH:MM angegeben sein, nicht {value!r}")
    return time(int(match[1]), int(match[2]))


def load_config(path: Path, env: Mapping[str, str] | None = None) -> Config:
    env = os.environ if env is None else env
    raw = yaml.safe_load(path.read_text(encoding="utf-8")) or {}
    devices: dict[str, Device] = {}
    for item in raw.get("devices", []):
        dev_id = str(item["id"])
        if not _ID_RE.match(dev_id):
            raise ValueError(f"Ungültige Geräte-ID {dev_id!r} (erlaubt: a-z, 0-9, -)")
        if dev_id in devices:
            raise ValueError(f"Geräte-ID {dev_id!r} doppelt")
        orientation = item.get("orientation", "landscape")
        if orientation not in ORIENTATIONS:
            raise ValueError(f"{dev_id}: orientation muss eines von {', '.join(ORIENTATIONS)} sein")
        env_name = password_env_name(dev_id)
        password = env.get(env_name, "")
        if len(password) < 16:
            raise ValueError(f"{dev_id}: {env_name} fehlt oder ist kürzer als 16 Zeichen")
        devices[dev_id] = Device(
            id=dev_id,
            album=str(item["album"]),
            password=password,
            orientation=orientation,
            wake=_parse_time(dev_id, "wake", item.get("wake", "06:00")),
            display_on=_parse_time(dev_id, "display_on", item.get("display_on", "07:00")),
            display_off=_parse_time(dev_id, "display_off", item.get("display_off", "22:00")),
        )
    return Config(
        devices=devices,
        timezone=str(raw.get("timezone", "Europe/Berlin")),
    )
