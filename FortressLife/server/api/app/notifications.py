"""Push notifications, server side — Backend Phase 3.

Design (the owner chose the Finch/Forest direction: gentle, caring,
never shaming):
- The server DECIDES what is due and QUEUES it; it does not talk to
  FCM/APNs directly. Delivery goes through a provider interface, and
  the only provider shipped is a log provider: it records what WOULD
  be sent (title, body, device) in the JSON logs and marks the row
  ``sent``. A real FCM provider is a later, owner-decided step and
  needs a real service-account key — none is committed here.
- Device tokens are NEVER stored in full: only a SHA-256 hash (for
  dedup) and the last 4 characters (so the user can recognise which
  device it is) are kept. That is stronger than "encrypted at rest"
  — a leaked database cannot yield a usable token.
- Policy, enforced in decide_due():
  - at most MAX_PER_DAY (2) notifications per user per day;
  - quiet hours QUIET_START..QUIET_END (23:00-07:00) in the user's
    own timezone (default Asia/Shanghai) — nothing is due then;
  - per-type opt-out in notification settings is always respected;
  - copy is gentle: a red zone is "needs care", a comeback is
    "the fortress is still here, the light is still on" — never
    guilt, never "you failed", never a streak threat.
- Types, in priority order: red_zone > level_up > comeback > reminder.
  - red_zone: any zone at erosion >= 80.
  - level_up: a level entry whose passedAt is within the last 24h.
  - comeback: the save has dailyRecords, but none in the last 7 days.
  - reminder: it is 18:00 or later (user-local) and today's BASELINE
    tasks are not all done yet.

All functions here are pure (save + content + settings + now) so
they are unit-testable without a database or a provider.
"""
import hashlib
import logging
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

from .game_engine import ZONE_IDS, server_logical_date

logger = logging.getLogger("fortresslife.notifications")

MAX_PER_DAY = 2
QUIET_START_HOUR = 23
QUIET_END_HOUR = 7
REMINDER_FROM_HOUR = 18
COMEBACK_AFTER_DAYS = 7
DEFAULT_TIMEZONE = "Asia/Shanghai"

NOTIFICATION_TYPES = ("reminder", "red_zone", "level_up", "comeback")

# Gentle copy. Chinese, second person, no guilt, no streak threats.
_COPY = {
    "red_zone": (
        "堡垒有个分区需要照顾",
        "有个分区侵蚀到红线了，别着急，先看看医生怎么说，堡垒等你回来。",
    ),
    "level_up": (
        "这一关，你打过去了",
        "两周的坚持有了结果。堡垒亮了一格，剩下的慢慢来。",
    ),
    "comeback": (
        "堡垒还在，灯还亮着",
        "好几天没见了。回来做一件小事就好，不用把落下的全补上。",
    ),
    "reminder": (
        "今天还有 {n} 件小事没做",
        "不着急，睡前把剩下的做一件，堡垒今天就稳住了。",
    ),
}


def hash_device_token(token: str) -> tuple[str, str]:
    """SHA-256 of the token + its last 4 chars. The full token is never stored."""
    digest = hashlib.sha256(token.encode("utf-8")).hexdigest()
    return digest, token[-4:] if len(token) >= 4 else token


class NotificationProvider:
    """Delivery interface. Implementations send (title, body) to one device."""

    def send(self, device_token_hash: str, title: str, body: str) -> bool:
        raise NotImplementedError


class LogNotificationProvider(NotificationProvider):
    """Null provider: logs what WOULD be sent, delivers nothing.

    This is the only provider shipped in Phase 3. A real FCM/APNs
    provider needs a service-account key the owner has not provided;
    wiring one in is a later step, and it must implement this same
    interface so the scheduler never changes.
    """

    def send(self, device_token_hash: str, title: str, body: str) -> bool:
        logger.info("notification would send (log provider) device=%s title=%s body=%s",
                    device_token_hash[:12], title, body)
        return True


def _local_now(now: datetime, tz_name: str) -> datetime:
    try:
        tz = ZoneInfo(tz_name or DEFAULT_TIMEZONE)
    except Exception:
        tz = ZoneInfo(DEFAULT_TIMEZONE)
    aware = now if now.tzinfo is not None else now.replace(tzinfo=timezone.utc)
    return aware.astimezone(tz)


def _in_quiet_hours(local_now: datetime) -> bool:
    hour = local_now.hour
    return hour >= QUIET_START_HOUR or hour < QUIET_END_HOUR


def _baseline_ids(content: dict) -> dict[str, str]:
    out: dict[str, str] = {}
    for task in content.get("tasks", []) or []:
        if task.get("tier") == "BASELINE" and task.get("zone") in ZONE_IDS:
            out.setdefault(task["zone"], task["id"])
    return out


def _today_done_ids(save: dict, today: str) -> set[str]:
    for record in save.get("dailyRecords", []) or []:
        if isinstance(record, dict) and record.get("logicalDate") == today:
            return {it.get("taskId") for it in record.get("items", []) if isinstance(it, dict)}
    return set()


def decide_due(save: dict, content: dict, settings: dict, now: datetime,
               sent_today: int, sent_types_today: set[str]) -> list[dict]:
    """Decide which notifications are due for one user, right now.

    ``settings``: {"enabled": bool, "timezone": str, "disabled_types": [..]}.
    ``sent_today`` / ``sent_types_today`` come from the outbox (rows
    created today with status queued/sent). Returns at most the
    remaining slots (MAX_PER_DAY - sent_today) in priority order.
    """
    if not settings.get("enabled", True):
        return []
    local = _local_now(now, settings.get("timezone") or DEFAULT_TIMEZONE)
    if _in_quiet_hours(local):
        return []
    remaining = MAX_PER_DAY - int(sent_today)
    if remaining <= 0:
        return []
    disabled = set(settings.get("disabled_types") or [])
    today = server_logical_date(now).isoformat()
    candidates: list[dict] = []

    def _add(ntype: str, title: str, body: str, reason: str) -> None:
        if ntype in disabled or ntype in sent_types_today:
            return
        candidates.append({"type": ntype, "title": title, "body": body, "reason": reason})

    # 1. red zone — any zone at erosion >= 80.
    red_zones = [z.get("zoneId") for z in save.get("zones", []) or []
                 if isinstance(z, dict) and int(z.get("erosion", 0)) >= 80]
    if red_zones:
        title, body = _COPY["red_zone"]
        _add("red_zone", title, body, f"red zones: {','.join(red_zones)}")

    # 2. level up — a level passed within the last 24h.
    now_ms = int(now.timestamp() * 1000)
    levels = save.get("levels", {}) or {}
    for entry in levels.get("levels", []) or []:
        if not isinstance(entry, dict):
            continue
        passed_at = entry.get("passedAt")
        if entry.get("status") == "PASSED" and isinstance(passed_at, int) and 0 <= now_ms - passed_at <= 24 * 60 * 60 * 1000:
            title, body = _COPY["level_up"]
            _add("level_up", title, body, f"level {entry.get('levelId')} passed")
            break

    # 3. comeback — records exist, but none in the last 7 days.
    record_dates = []
    for record in save.get("dailyRecords", []) or []:
        if isinstance(record, dict) and record.get("logicalDate"):
            record_dates.append(record["logicalDate"])
    if record_dates:
        latest = max(record_dates)
        try:
            from datetime import date as _date
            latest_d = _date.fromisoformat(latest)
            today_d = _date.fromisoformat(today)
            if (today_d - latest_d).days >= COMEBACK_AFTER_DAYS:
                title, body = _COPY["comeback"]
                _add("comeback", title, body, f"last record {latest}, { (today_d - latest_d).days } days ago")
        except ValueError:
            pass

    # 4. evening reminder — 18:00+ local, baseline tasks still undone.
    if local.hour >= REMINDER_FROM_HOUR:
        baseline = _baseline_ids(content)
        done = _today_done_ids(save, today)
        missing = [z for z, tid in baseline.items() if tid not in done]
        if missing:
            title, body = _COPY["reminder"]
            _add("reminder", title.format(n=len(missing)), body,
                 f"unfinished baseline zones: {','.join(missing)}")

    return candidates[:remaining]
