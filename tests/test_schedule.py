from datetime import datetime, time, timezone
from zoneinfo import ZoneInfo

from bilderrahmen.schedule import refresh_seconds

TZ = "Europe/Berlin"
BERLIN = ZoneInfo(TZ)


def at(*args):
    return datetime(*args, tzinfo=BERLIN)


def test_evening_waits_until_next_morning():
    assert refresh_seconds(at(2026, 11, 22, 20, 0), time(6, 0), TZ) == 10 * 3600


def test_just_after_wake_caps_at_one_day():
    # 06:01 -> nächster Termin morgen 06:00 = 23:59 h
    assert refresh_seconds(at(2026, 11, 22, 6, 1), time(6, 0), TZ) == 86400 - 60


def test_shortly_before_wake_asks_again_right_at_wake():
    # Die App fragt stündlich; kurz vor 06:00 soll sie um 06:00 wiederkommen, nicht erst eine Stunde später
    assert refresh_seconds(at(2026, 11, 22, 5, 58), time(6, 0), TZ) == 120


def test_at_least_one_minute():
    assert refresh_seconds(at(2026, 11, 22, 5, 59, 50), time(6, 0), TZ) == 60


def test_before_wake_window():
    assert refresh_seconds(at(2026, 11, 22, 3, 0), time(6, 0), TZ) == 3 * 3600


def test_dst_spring_forward():
    # Nacht 28./29.3.2026: 02:00 -> 03:00, die Nacht hat nur 23 h
    assert refresh_seconds(at(2026, 3, 28, 22, 0), time(6, 0), TZ) == 7 * 3600


def test_dst_fall_back():
    # Nacht 24./25.10.2026: 03:00 -> 02:00, die Nacht hat 25 h
    assert refresh_seconds(at(2026, 10, 24, 22, 0), time(6, 0), TZ) == 9 * 3600


def test_utc_input():
    now = datetime(2026, 11, 22, 19, 0, tzinfo=timezone.utc)  # 20:00 in Berlin
    assert refresh_seconds(now, time(6, 0), TZ) == 10 * 3600
