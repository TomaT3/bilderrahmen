import base64
import io
from datetime import datetime, time, timezone

import pytest
from fastapi.testclient import TestClient
from PIL import Image

from bilderrahmen.app import create_app
from bilderrahmen.config import Config, Device

PW = "geheim-geheim-geheim"
URL = "/frame/oma/image.jpg"


class FakePhotos:
    def __init__(self, items):
        self.items = items
        self.downloads = 0

    def list_items(self, album):
        assert album == "Rahmen Oma"
        return list(self.items)

    def download(self, album, item_id):
        self.downloads += 1
        buf = io.BytesIO()
        Image.new("RGB", (1200, 1600), (30, 90, 200)).save(buf, "JPEG")
        return buf.getvalue()


class Clock:
    def __init__(self):
        self.value = datetime(2026, 11, 22, 5, 0, tzinfo=timezone.utc)  # 06:00 Berlin

    def __call__(self):
        return self.value


def auth(user="oma", pw=PW):
    return {"Authorization": "Basic " + base64.b64encode(f"{user}:{pw}".encode()).decode()}


@pytest.fixture
def env(tmp_path):
    device = Device(
        id="oma", album="Rahmen Oma", password=PW, wake=time(6, 0), display_on=time(6, 30), display_off=time(21, 45)
    )
    photos = FakePhotos(["1", "2", "3"])
    clock = Clock()
    app = create_app(Config(devices={"oma": device}), photos, tmp_path, status_port=8081, now=clock)
    return TestClient(app), photos, clock


@pytest.mark.parametrize(
    "headers",
    [{}, auth(pw="falsch-falsch-falsch"), auth(user="opa"), {"Authorization": "Basic !!!"}, {"Authorization": "Bearer x"}],
)
def test_image_requires_auth(env, headers):
    client, photos, _ = env
    resp = client.get(URL, headers=headers)
    assert resp.status_code == 401
    assert photos.downloads == 0


def test_unknown_device_is_401(env):
    client, _, _ = env
    assert client.get("/frame/opa/image.jpg", headers=auth(user="opa")).status_code == 401


def test_image_is_jpeg_with_refresh_display_and_etag(env):
    client, _, _ = env
    resp = client.get(URL, headers=auth())
    assert resp.status_code == 200
    assert resp.headers["content-type"] == "image/jpeg"
    assert Image.open(io.BytesIO(resp.content)).size == (1280, 800)
    assert resp.headers["ETag"].startswith('"2026-11-22-')
    assert int(resp.headers["X-Refresh-Seconds"]) == 86400  # 06:00 -> morgen 06:00
    assert resp.headers["X-Display-On"] == "06:30"
    assert resp.headers["X-Display-Off"] == "21:45"


def test_same_day_etag_gives_304_with_schedule_and_no_rerender(env):
    client, photos, _ = env
    first = client.get(URL, headers=auth())
    resp = client.get(URL, headers={**auth(), "If-None-Match": first.headers["ETag"]})
    assert resp.status_code == 304
    assert "X-Refresh-Seconds" in resp.headers
    assert resp.headers["X-Display-Off"] == "21:45"
    assert photos.downloads == 1


def test_next_day_new_image(env):
    client, _, clock = env
    first = client.get(URL, headers=auth()).headers["ETag"]
    clock.value = datetime(2026, 11, 23, 5, 0, tzinfo=timezone.utc)
    resp = client.get(URL, headers={**auth(), "If-None-Match": first})
    assert resp.status_code == 200
    assert resp.headers["ETag"] != first
    assert resp.headers["ETag"].split("-")[-1] != first.split("-")[-1]


def test_synology_metadata_folder_in_cache_does_not_block_new_image(env, tmp_path):
    # DSM legt in Ordnern mit Bildern von sich aus "@eaDir" an
    client, _, clock = env
    client.get(URL, headers=auth())
    cache = tmp_path / "cache" / "oma"
    (cache / "@eaDir").mkdir()
    clock.value = datetime(2026, 11, 23, 5, 0, tzinfo=timezone.utc)
    assert client.get(URL, headers=auth()).status_code == 200
    assert (cache / "@eaDir").is_dir()
    # Das Bild von gestern ist trotzdem aufgeräumt
    assert [p.name[:10] for p in cache.glob("*.jpg")] == ["2026-11-23"]


def test_orientation_change_rerenders_and_changes_etag(tmp_path):
    # Wird orientation in devices.yaml geändert und der Dienst neu gestartet, muss der Rahmen noch am selben Tag das
    # neu gedrehte Bild bekommen, statt per 304 das alte zu behalten
    photos = FakePhotos(["1"])
    clock = Clock()

    def client(orientation):
        device = Device(id="oma", album="Rahmen Oma", password=PW, orientation=orientation)
        return TestClient(create_app(Config(devices={"oma": device}), photos, tmp_path, now=clock))

    first = client("landscape").get(URL, headers=auth())
    resp = client("portrait").get(URL, headers={**auth(), "If-None-Match": first.headers["ETag"]})
    assert resp.status_code == 200
    assert resp.headers["ETag"] != first.headers["ETag"]
    assert resp.content != first.content
    assert photos.downloads == 2


def test_empty_album_is_404(env):
    client, photos, _ = env
    photos.items = []
    assert client.get(URL, headers=auth()).status_code == 404


def test_source_failure_is_503_with_schedule(env):
    client, photos, _ = env

    def boom(album):
        raise RuntimeError("NAS weg")

    photos.list_items = boom
    resp = client.get(URL, headers=auth())
    assert resp.status_code == 503
    # Auch ohne Bild soll der Rahmen den Display-Zeitplan kennen
    assert resp.headers["X-Display-On"] == "06:30"


def test_status_headers_recorded_and_status_only_on_lan_port(env):
    client, _, _ = env
    client.get(
        URL,
        headers={**auth(), "X-Frame-WiFi-RSSI": "-61", "X-Frame-App-Version": "1.0.0", "X-Frame-Uptime-Seconds": "42"},
    )
    # TestClient meldet sich als Server "testserver:80" -> nicht der Status-Port
    assert client.get("/status").status_code == 404
    lan = TestClient(client.app, base_url="http://nas:8081")
    status = lan.get("/status").json()["oma"]
    assert status["status"]["rssi"] == "-61"
    assert status["status"]["app_version"] == "1.0.0"
    assert status["status"]["uptime_s"] == "42"
    assert status["album_count"] == 3


def test_preview_only_on_lan_port(env):
    client, _, _ = env
    assert client.get("/preview/oma.jpg").status_code == 404
    lan = TestClient(client.app, base_url="http://nas:8081")
    resp = lan.get("/preview/oma.jpg")
    assert resp.status_code == 200
    assert Image.open(io.BytesIO(resp.content)).size == (1280, 800)


def test_eink_endpoints_are_gone(env):
    client, _, _ = env
    assert client.get("/frame/oma/image.bin", headers=auth()).status_code == 404
    assert client.get("/frame/oma/image.bmp", headers=auth()).status_code == 404
