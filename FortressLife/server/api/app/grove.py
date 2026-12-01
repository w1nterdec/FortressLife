"""Grove-style forest state — Backend Phase 3.

One tree per zone, derived purely from the user's latest GameSave +
the published content bundle. No new storage, no new writes: the
client draws the forest from GET /game/state's ``grove`` object.

Mapping (documented in the server README):
- health = 100 - erosion (erosion is 0..100 per zone).
- streak_days = consecutive calendar days ending on the latest
  recorded day on which the zone's BASELINE task was done. A missing
  day breaks the streak; days with no record at all count as not
  done. Streaks are computed from dailyRecords, never invented.
- last_tended = the latest logical date on which the zone's BASELINE
  task was done, or null if never.
- stage (one of five, thresholds below):
  - withered:    erosion >= 80 (the app's RED threshold)
  - flourishing: erosion <= 20 and streak >= 7
  - growing:     erosion <= 40 and streak >= 3
  - sapling:     erosion <= 60 and streak >= 1
  - seedling:    everything else (new, neglected, or recovering)

The tone follows the Finch/Forest direction the owner chose: a tree
never "dies" as a punishment — withered means "needs care", and the
very next tended day starts it growing again. There is no
PERFECT/STREAK achievement anywhere in this mapping (the app's own
red line forbids perfectionism achievements).
"""
from datetime import date, timedelta

from .game_engine import ZONE_IDS, server_logical_date, zone_state

WITHERED_AT = 80


def _baseline_task_ids(content: dict) -> dict[str, str]:
    """zone -> id of its BASELINE task (from the published content)."""
    out: dict[str, str] = {}
    for task in content.get("tasks", []) or []:
        if task.get("tier") == "BASELINE" and task.get("zone") in ZONE_IDS:
            out.setdefault(task["zone"], task["id"])
    return out


def _zone_done_on(record: dict, zone: str, baseline_id: str | None) -> bool:
    """True if the zone's BASELINE task is recorded done in this day record."""
    for item in record.get("items", []) or []:
        if not isinstance(item, dict):
            continue
        if item.get("zone") != zone:
            continue
        if baseline_id is not None:
            if item.get("taskId") == baseline_id:
                return True
        elif item.get("tier") == "BASELINE":
            return True
    return False


def _parse_day(value: str | None) -> date | None:
    if not isinstance(value, str):
        return None
    try:
        return date.fromisoformat(value)
    except ValueError:
        return None


def zone_tree(save: dict, content: dict, zone: str, today: date) -> dict:
    zones = {z.get("zoneId"): z for z in save.get("zones", []) if isinstance(z, dict)}
    zone_row = zones.get(zone, {})
    erosion = int(zone_row.get("erosion", 0))
    health = max(0, min(100, 100 - erosion))

    baseline_ids = _baseline_task_ids(content)
    baseline_id = baseline_ids.get(zone)

    records = [r for r in save.get("dailyRecords", []) or [] if isinstance(r, dict)]
    done_dates: set[date] = set()
    for record in records:
        day = _parse_day(record.get("logicalDate"))
        if day is not None and _zone_done_on(record, zone, baseline_id):
            done_dates.add(day)

    last_tended = max(done_dates).isoformat() if done_dates else None

    # Streak: consecutive days ending on the latest tended day.
    streak = 0
    if done_dates:
        cursor = max(done_dates)
        while cursor in done_dates:
            streak += 1
            cursor -= timedelta(days=1)

    if erosion >= WITHERED_AT:
        stage = "withered"
    elif erosion <= 20 and streak >= 7:
        stage = "flourishing"
    elif erosion <= 40 and streak >= 3:
        stage = "growing"
    elif erosion <= 60 and streak >= 1:
        stage = "sapling"
    else:
        stage = "seedling"

    return {
        "zone": zone,
        "stage": stage,
        "health": health,
        "erosion": erosion,
        "state": zone_state(erosion, zone_row.get("stateSnapshot", "GREEN")),
        "streak_days": streak,
        "last_tended": last_tended,
    }


def derive_grove(save: dict, content: dict, now) -> dict:
    """The whole forest: one tree per zone + a one-line summary."""
    today = server_logical_date(now)
    trees = [zone_tree(save, content, zone, today) for zone in ZONE_IDS]
    flourishing = sum(1 for t in trees if t["stage"] == "flourishing")
    withered = sum(1 for t in trees if t["stage"] == "withered")
    return {
        "trees": trees,
        "summary": {
            "flourishing": flourishing,
            "withered": withered,
            "average_health": round(sum(t["health"] for t in trees) / len(trees), 1) if trees else 0,
        },
    }
