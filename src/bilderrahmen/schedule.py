"""Sekunden bis zum nächsten Tagesbild berechnen (Header X-Refresh-Seconds)."""

from __future__ import annotations

from datetime import datetime, time, timedelta
from zoneinfo import ZoneInfo

MIN_REFRESH = 60
MAX_REFRESH = 86400


def refresh_seconds(now: datetime, wake: time, tz: str) -> int:
    """Sekunden bis zur nächsten Uhrzeit `wake` (Ortszeit in `tz`), begrenzt auf 60..86400.

    Die App fragt ohnehin spätestens stündlich; dieser Wert sorgt dafür, dass sie zum Wechsel pünktlich kommt.
    """
    zone = ZoneInfo(tz)
    local_now = now.astimezone(zone)
    target = datetime.combine(local_now.date(), wake, tzinfo=zone)
    if target <= local_now:
        target = datetime.combine(local_now.date() + timedelta(days=1), wake, tzinfo=zone)
    # Über UTC rechnen, damit Sommer-/Winterzeit-Wechsel richtig zählen
    seconds = int((target.astimezone(ZoneInfo("UTC")) - local_now.astimezone(ZoneInfo("UTC"))).total_seconds())
    return max(MIN_REFRESH, min(MAX_REFRESH, seconds))
