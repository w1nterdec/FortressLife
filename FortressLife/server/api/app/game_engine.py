"""Server-authoritative game engine — Backend Phase 2.

Pure, deterministic functions over a GameSave dict + the published
content bundle. No DB access, no I/O, no wall-clock reads: every
function takes ``now`` (a UTC datetime) explicitly, so the rules
are unit-testable and the server clock — never the device clock —
is authoritative for progression.

Rules implemented here come from the app's own model doc
(``FortressLife/04_Docs/FortressLife_GameModels.kt``), not from
invention:

- Erosion is 0..100 per zone, with a ``fractionCarry`` 0..999
  accumulator for sub-point changes (erosion is stored in
  milli-units internally, ``deltaMilli``).
- Zone states: GREEN < 40, YELLOW >= 40, RED >= 80, with a
  hysteresis band — a zone only drops back to GREEN below 35
  (``GREEN_BACK``), so it does not flicker at the threshold.
- Red hold: a red zone can only clear when ALL of these hold —
  72h have passed since ``redTriggeredAt`` (``RED_MIN_HOLD_MS``),
  AND ``medicalConfirmedAt`` is set. Check-ins are NOT a way out.
  On clearing, erosion is clamped to 79 (``RED_EXIT_AT``).
- DeltaSource whitelist (what may lower erosion while a zone is
  red): task check-ins may NOT (reduction is 0), event-choice
  negative deltas are zeroed, daily-settlement charges still
  apply (they are penalties, not reductions).
- Daily settlement charges missed BASELINE tasks: +3 per missed
  zone per day (``DAILY_GAIN_CAP`` = 3), plus +0.3 per zone on
  emergency days (``EMERGENCY_DRIFT_MILLI`` = 30, shared period
  cap 6000 milli = +6). Done tasks were already applied at
  completion time (or by the client before sync), so settlement
  never re-applies them — it only charges what was missed.
- Stones: BASELINE 3, ADVANCED 5 (taken from the content bundle's
  ``stones`` field, which matches ``Balance.STONE_PER_*``), daily
  cap 40 (``STONE_DAILY_CAP``).
- Levels: 14 days each (``LEVEL_DAYS``), pass at 80% attainment
  (``LEVEL_PASS_RATE``) over the window's daily tallies, 7 grace
  days (``GRACE_DAYS``) to recover a failed window, then
  ``FAILED_RETRYABLE``. Passing level 6 enters the MAINTENANCE era.
- Events: per-template ``minGapDays`` from the content bundle,
  plus a global 8h minimum gap between any two events and at most
  2 events per logical day (``EVENT_MIN_GAP_MS``,
  ``EVENT_MAX_PER_DAY``).
- Logical day: 04:00 cut (``LOGICAL_DAY_CUT_HOUR``). The server
  computes it in UTC; the device's timezone is not trusted.

Engine decisions that are NOT in the app doc (documented as such):
- Task completion is today-only (server logical date). Backfilling
  old days to farm stones is rejected — the server cannot verify
  when a past check-in "really" happened.
- BASELINE tasks are always completable (they are the daily
  defence); ADVANCED tasks require the zone's level to be ACTIVE,
  PASSED, GRACE or FAILED_RETRYABLE — not LOCKED. A save that
  carries no level state at all skips level gating entirely
  (legacy / pre-level saves); the gate only applies when the save
  has usable level state.
- When any zone is red and unacknowledged (``redAckAt`` is null),
  ALL task completions are rejected (the app's ``isTaskLocked``:
  pending red alerts lock check-ins until the user reads the
  medical guidance). Once acknowledged, check-ins in the red zone
  are allowed but reduce erosion by 0.
- Stones are still awarded for a task done in a red zone — the
  effort happened; only the erosion reduction is zeroed.
- Achievement conditions are evaluated from the content bundle's
  ``condition`` strings. Where the app doc leaves a condition's
  exact definition open (COMEBACK_7D, STRENGTH_PR_UP), the
  definition used is documented on the function.
"""
import copy
from datetime import date, datetime, timedelta, timezone

# --- Constants from the app's Balance object (GameModels.kt) ---
YELLOW_AT = 40
RED_AT = 80
GREEN_BACK = 35
RED_EXIT_AT = 79
RED_MIN_HOLD_MS = 72 * 60 * 60 * 1000
DAILY_GAIN_CAP = 3
EMERGENCY_DRIFT_MILLI = 30
EMERGENCY_DRIFT_CAP = 6000
BASELINE_REQUIRED_NORMAL = 5
BASELINE_REQUIRED_EMERGENCY = 2
STONE_DAILY_CAP = 40
LEVEL_PASS_RATE = 0.80
GRACE_DAYS = 7
LEVEL_DAYS = 14
TOTAL_LEVELS = 6
EVENT_MIN_GAP_MS = 8 * 60 * 60 * 1000
EVENT_MAX_PER_DAY = 2
LOGICAL_DAY_CUT_HOUR = 4

ZONE_IDS = ("sleep", "strength", "nutrition", "surface", "mind", "posture")


class GameRuleError(Exception):
    """A game-rule rejection: carries the HTTP status + a machine code."""

    def __init__(self, status_code: int, code: str, message: str, extra: dict | None = None):
        super().__init__(message)
        self.status_code = status_code
        self.code = code
        self.message = message
        self.extra = extra or {}


def _err(status_code: int, code: str, message: str, extra: dict | None = None) -> GameRuleError:
    return GameRuleError(status_code, code, message, extra)


# ---------------------------------------------------------------------------
# Time
# ---------------------------------------------------------------------------

def now_ms(now: datetime) -> int:
    return int(now.timestamp() * 1000)


def server_logical_date(now: datetime) -> date:
    """Server logical date: UTC date with a 04:00 cut (before 04:00
    UTC still counts as the previous day). Device time is never used."""
    utc = now.astimezone(timezone.utc)
    d = utc.date()
    if utc.hour < LOGICAL_DAY_CUT_HOUR:
        d = d - timedelta(days=1)
    return d


def _parse_date(value: str) -> date:
    try:
        return date.fromisoformat(value)
    except (TypeError, ValueError):
        raise _err(422, "bad_date", f"not an ISO date (YYYY-MM-DD): {value!r}")


# ---------------------------------------------------------------------------
# Zones / erosion
# ---------------------------------------------------------------------------

def zone_state(erosion: int, prev_snapshot: str = "GREEN") -> str:
    """ZoneStateMachine.computeWithPrev: hysteresis band 35..39 keeps
    YELLOW once yellow, so the state does not flicker at the edge."""
    if erosion >= RED_AT:
        return "RED"
    if erosion >= YELLOW_AT:
        return "YELLOW"
    if erosion < GREEN_BACK:
        return "GREEN"
    return "YELLOW" if prev_snapshot == "YELLOW" else "GREEN"


def _zone(save: dict, zone_id: str) -> dict:
    for z in save.get("zones", []):
        if z.get("zoneId") == zone_id:
            return z
    raise _err(404, "zone_missing", f"save has no zone {zone_id!r}")


def _zone_map(save: dict) -> dict[str, dict]:
    return {z["zoneId"]: z for z in save.get("zones", []) if "zoneId" in z}


def apply_milli(zone: dict, milli: int, at_ms: int) -> dict:
    """Apply a milli-unit erosion change to one zone (in place).

    Erosion is 0..100 with a 0..999 ``fractionCarry`` for sub-point
    amounts. Crossing up to >= 80 stamps ``redTriggeredAt``. Returns
    a change record for the explanation / ledger.
    """
    before = int(zone.get("erosion", 0))
    carry = int(zone.get("fractionCarry", 0))
    total = before * 1000 + carry + milli
    if total <= 0:
        new_erosion, new_carry = 0, 0
    elif total >= 100_000:
        new_erosion, new_carry = 100, 0
    else:
        new_erosion, new_carry = total // 1000, total % 1000
    red_triggered = before < RED_AT and new_erosion >= RED_AT
    zone["erosion"] = new_erosion
    zone["fractionCarry"] = new_carry
    zone["lastChangedAt"] = at_ms
    if red_triggered:
        zone["redTriggeredAt"] = at_ms
        zone["stateSnapshot"] = "RED"
    else:
        zone["stateSnapshot"] = zone_state(new_erosion, zone.get("stateSnapshot", "GREEN"))
    return {
        "zone": zone["zoneId"],
        "before": before,
        "after": new_erosion,
        "milli_applied": milli,
        "carry_after": new_carry,
        "red_triggered": red_triggered,
    }


def red_clear_status(zone: dict, at_ms: int) -> str:
    """ZoneStateMachine.canClearRed, as a status string.

    'allowed' | 'not_red' | 'no_trigger' | 'cooldown' | 'need_medical'
    """
    if int(zone.get("erosion", 0)) < RED_AT:
        return "not_red"
    triggered = zone.get("redTriggeredAt")
    if triggered is None:
        return "no_trigger"
    if at_ms - int(triggered) < RED_MIN_HOLD_MS:
        return "cooldown"
    if zone.get("medicalConfirmedAt") is None:
        return "need_medical"
    return "allowed"


def maybe_clear_red(zone: dict, at_ms: int) -> bool:
    """If the red hold is over and medical follow-up is confirmed,
    clear the red state: erosion clamps to 79 (RED_CLAMP). The
    medical confirmation is kept as history — it is the evidence
    the RED_CLEARED achievement reads. Returns True if cleared."""
    if red_clear_status(zone, at_ms) != "allowed":
        return False
    zone["erosion"] = RED_EXIT_AT
    zone["fractionCarry"] = 0
    zone["redTriggeredAt"] = None
    zone["redAckAt"] = None
    zone["stateSnapshot"] = "YELLOW"
    zone["lastChangedAt"] = at_ms
    return True


def is_task_locked(save: dict) -> tuple[bool, str]:
    """GameSave.isTaskLocked: an unacknowledged red zone (or a frozen
    clock) locks ALL task check-ins until the user reads the medical
    guidance."""
    zones = _zone_map(save)
    for zone_id, zone in zones.items():
        if int(zone.get("erosion", 0)) >= RED_AT and zone.get("redAckAt") is None:
            return True, f"zone {zone_id} is red and its medical guidance has not been acknowledged"
    if save.get("clock", {}).get("frozen"):
        return True, "save clock is frozen after a tamper detection"
    return False, ""


# ---------------------------------------------------------------------------
# Content index
# ---------------------------------------------------------------------------

class ContentIndex:
    """Lookups over one published content bundle (v1 shape)."""

    def __init__(self, content: dict):
        self.content = content
        self.tasks = {t["id"]: t for t in content.get("tasks", [])}
        self.events = {e["id"]: e for e in content.get("events", [])}
        self.levels = {lv["id"]: lv for lv in content.get("levels", [])}
        self.level_by_zone = {lv["zone"]: lv for lv in content.get("levels", [])}
        self.achievements = {a["id"]: a for a in content.get("achievements", [])}
        self.baseline_by_zone: dict[str, dict] = {}
        for t in content.get("tasks", []):
            if t.get("tier") == "BASELINE":
                self.baseline_by_zone[t["zone"]] = t

    def task(self, task_id: str) -> dict:
        task = self.tasks.get(task_id)
        if task is None:
            raise _err(404, "unknown_task", f"no task {task_id!r} in the published content")
        return task

    def event(self, event_id: str) -> dict:
        event = self.events.get(event_id)
        if event is None:
            raise _err(404, "unknown_event", f"no event {event_id!r} in the published content")
        return event


# ---------------------------------------------------------------------------
# Save helpers
# ---------------------------------------------------------------------------

def day_record(save: dict, logical_date: str) -> dict | None:
    for rec in save.get("dailyRecords", []):
        if rec.get("logicalDate") == logical_date:
            return rec
    return None


def _applied_ops(save: dict) -> list:
    return save.setdefault("appliedOps", [])


def _emergency_on(save: dict, logical_date: str) -> bool:
    em = save.get("emergency", {}) or {}
    if em.get("manualOn"):
        return True
    for period in em.get("periods", []):
        if period.get("startDate", "") <= logical_date <= period.get("endDate", ""):
            return True
    return False


def _wallet(save: dict) -> dict:
    return save.setdefault("wallet", {})


def stones_summary(save: dict) -> dict:
    wallet = save.get("wallet", {}) or {}
    return {
        "stones": int(wallet.get("stones", 0)),
        "lifetime_earned": int(wallet.get("lifetimeEarned", 0)),
        "lifetime_spent": int(wallet.get("spent", 0)),
    }


def _level_progress_entries(save: dict) -> list[dict]:
    levels = save.get("levels", {}) or {}
    entries = levels.get("levels", []) or []
    return [e for e in entries if isinstance(e, dict) and "levelId" in e]


def _current_level_entry(save: dict) -> dict | None:
    levels = save.get("levels", {}) or {}
    current_id = levels.get("currentLevelId")
    if current_id is None:
        return None
    for entry in _level_progress_entries(save):
        if entry.get("levelId") == current_id:
            return entry
    return None


def _attainment(cycles: list[dict], end_date: str | None = None) -> float:
    """LevelProgress.attainment: sum(done capped at required) /
    sum(required) over the cycles (optionally only up to end_date)."""
    required = 0
    done = 0
    for c in cycles:
        if end_date is not None and c.get("date", "") > end_date:
            continue
        required += int(c.get("required", 0))
        done += min(int(c.get("done", 0)), int(c.get("required", 0)))
    if required == 0:
        return 0.0
    return done / required


def level_state(save: dict, content: dict, today: date) -> dict | None:
    """Derived level state for GET /game/state. Returns None when the
    save carries no usable level state (legacy save) — callers must
    not block on levels in that case."""
    idx = ContentIndex(content)
    entry = _current_level_entry(save)
    if entry is None:
        return None
    levels = save.get("levels", {}) or {}
    level_id = entry.get("levelId")
    info = idx.levels.get(level_id, {})
    start = _parse_date(entry.get("startDate")) if entry.get("startDate") else None
    end = _parse_date(entry.get("endDate")) if entry.get("endDate") else None
    cycles = entry.get("cycles", []) or []
    return {
        "level_id": level_id,
        "name": info.get("name"),
        "zone": info.get("zone"),
        "era": levels.get("era", "FOUNDATION"),
        "status": entry.get("status", "ACTIVE"),
        "start_date": entry.get("startDate"),
        "end_date": entry.get("endDate"),
        "days_remaining": max(0, (end - today).days) if end else None,
        "days_elapsed": max(0, (today - start).days + 1) if start else None,
        "attainment": round(_attainment(cycles), 3),
        "attainment_in_window": round(_attainment(cycles, entry.get("endDate")), 3),
        "grace_days_used": int(entry.get("graceDaysUsed", 0)),
        "passed_at": entry.get("passedAt"),
        "cycles_recorded": len(cycles),
    }


# ---------------------------------------------------------------------------
# Achievements
# ---------------------------------------------------------------------------

def _record_dates(save: dict) -> list[date]:
    dates = set()
    for rec in save.get("dailyRecords", []) or []:
        try:
            dates.add(date.fromisoformat(rec["logicalDate"]))
        except (KeyError, TypeError, ValueError):
            continue
    return sorted(dates)


def _training_volume(record: dict, exercise_id: str) -> float:
    total = 0.0
    for ex in record.get("exercises", []) or []:
        if ex.get("exerciseId") == exercise_id:
            total += (ex.get("loadKg") or 0.0) * int(ex.get("sets", 0)) * int(ex.get("reps", 0))
    return total


def _achievement_met(save: dict, condition: str) -> bool:
    """Evaluate one achievement condition from the save data only.
    Unknown conditions are never granted."""
    records = save.get("dailyRecords", []) or []
    if condition == "FIRST_TASK":
        return any((rec.get("items") or []) for rec in records)
    if condition == "COMEBACK_7D":
        # Returned after >= 7 days away: two consecutive recorded
        # dates at least 7 days apart, with a record after the gap.
        dates = _record_dates(save)
        return any((dates[i] - dates[i - 1]).days >= 7 for i in range(1, len(dates)))
    if condition == "USE_EMERGENCY":
        em = save.get("emergency", {}) or {}
        return bool(em.get("manualOn") or em.get("periods")) or any(
            rec.get("mode") == "EMERGENCY" for rec in records
        )
    if condition == "RED_CLEARED":
        # A zone that went through red and came out: medical
        # confirmation on file, erosion back below 80, and the red
        # trigger cleared by the engine (kept medicalConfirmedAt as
        # the evidence; see maybe_clear_red).
        for zone in save.get("zones", []) or []:
            if (
                zone.get("medicalConfirmedAt") is not None
                and int(zone.get("erosion", 0)) < RED_AT
                and zone.get("redTriggeredAt") is None
            ):
                return True
        return False
    if condition == "RECORD_SHARP_PAIN":
        return any(rec.get("sharpPain") for rec in save.get("training", []) or [])
    if condition == "FIRST_REVIEW":
        return bool(save.get("reports"))
    if condition == "ONE_SUGGESTION_ONLY":
        return any(len(rep.get("suggestions", []) or []) == 1 for rep in save.get("reports", []) or [])
    if condition == "TEN_WEEKS_RECORDED":
        return len(_record_dates(save)) >= 70
    if condition == "STRENGTH_PR_UP":
        # A later training record beats every earlier volume for the
        # same exercise (volume = loadKg x sets x reps; bodyweight
        # with no load counts 0, per the model doc).
        training = sorted(save.get("training", []) or [], key=lambda r: r.get("date", ""))
        seen: dict[str, float] = {}
        for rec in training:
            for ex in rec.get("exercises", []) or []:
                ex_id = ex.get("exerciseId")
                if not ex_id:
                    continue
                vol = _training_volume(rec, ex_id)
                if ex_id in seen and vol > seen[ex_id]:
                    return True
                seen[ex_id] = max(seen.get(ex_id, 0.0), vol)
        return False
    if condition == "STORY_5":
        return len(save.get("stories", []) or []) >= 5
    if condition == "ENTER_MAINTENANCE":
        levels = save.get("levels", {}) or {}
        return levels.get("era") == "MAINTENANCE" or int(levels.get("currentLevelId") or 0) > TOTAL_LEVELS
    if condition == "UNLOCK_SKIN":
        unlocked = (save.get("skins", {}) or {}).get("unlocked", []) or []
        return any(s != "skin_default" for s in unlocked)
    return False


def evaluate_achievements(save: dict, content: dict) -> list[dict]:
    """Achievements whose condition is met but which are not yet
    unlocked in the save. Never grants on missing evidence."""
    unlocked_ids = {
        a.get("achievementId")
        for a in save.get("achievements", []) or []
        if a.get("unlockedAt") is not None
    }
    newly = []
    for ach in content.get("achievements", []) or []:
        if ach["id"] in unlocked_ids:
            continue
        if _achievement_met(save, ach.get("condition", "")):
            newly.append({
                "achievement_id": ach["id"],
                "name": ach.get("name"),
                "condition": ach.get("condition"),
            })
    return newly


def unlock_achievements(save: dict, content: dict, at_ms: int) -> list[dict]:
    """Append newly-met achievements to the save (in place) and
    return them. Idempotent: already-unlocked ones are skipped."""
    newly = evaluate_achievements(save, content)
    records = save.setdefault("achievements", [])
    for ach in newly:
        records.append({"achievementId": ach["achievement_id"], "unlockedAt": at_ms, "seen": False})
    return newly


def _check_red_clears(save: dict, at_ms: int) -> list[dict]:
    """Auto-clear any red zone whose hold + medical conditions are
    met (RED_CLAMP is not player-triggerable). Returns clears."""
    clears = []
    for zone in save.get("zones", []) or []:
        if maybe_clear_red(zone, at_ms):
            clears.append({"zone": zone["zoneId"], "erosion_after": RED_EXIT_AT})
    return clears


# ---------------------------------------------------------------------------
# Task completion
# ---------------------------------------------------------------------------

def complete_task(save: dict, content: dict, task_id: str, logical_date: str,
                 now: datetime, device_id: str | None = None) -> tuple[dict, dict]:
    """Server-side task completion. Mutates a deep copy the caller
    made; returns (new_save, result). Raises GameRuleError."""
    at_ms = now_ms(now)
    today = server_logical_date(now)
    idx = ContentIndex(content)
    task = idx.task(task_id)
    target_date = _parse_date(logical_date)
    if target_date != today:
        raise _err(422, "not_today",
                   f"tasks can only be completed for the server logical date {today.isoformat()} "
                   f"(got {logical_date}); device time is not trusted for progression")
    if target_date > today:
        raise _err(422, "future_date", f"logical date {logical_date} is in the future")

    locked, lock_reason = is_task_locked(save)
    if locked:
        raise _err(409, "tasks_locked", f"task check-ins are locked: {lock_reason}")

    # Level window: ADVANCED tasks need the zone's level unlocked.
    # BASELINE tasks are the daily defence and are always allowed.
    if task.get("tier") == "ADVANCED":
        entry = _current_level_entry(save)
        zone_level = idx.level_by_zone.get(task["zone"])
        if entry is not None and zone_level is not None:
            level_entries = {e.get("levelId"): e for e in _level_progress_entries(save)}
            zone_entry = level_entries.get(zone_level["id"])
            if zone_entry is not None and zone_entry.get("status") == "LOCKED":
                raise _err(409, "level_locked",
                           f"advanced task {task_id} belongs to level {zone_level['id']} "
                           f"({zone_level.get('name')}), which is still locked")

    record = day_record(save, logical_date)
    done_ids = {it.get("taskId") for it in (record.get("items", []) if record else [])}
    if task_id in done_ids:
        raise _err(409, "already_completed",
                   f"task {task_id} was already completed on {logical_date}")

    zone = _zone(save, task["zone"])
    zone_was_red = int(zone.get("erosion", 0)) >= RED_AT
    # DeltaSource whitelist: task reductions are 0 while the zone is red.
    milli = int(task.get("erosionMilli", 0))
    applied_milli = 0 if zone_was_red else milli
    change = apply_milli(zone, applied_milli, at_ms)
    whole_delta = change["after"] - change["before"]

    # Stones, with the daily cap (STONE_DAILY_CAP = 40).
    stones_today = int(record.get("stonesEarned", 0)) if record else 0
    award = min(int(task.get("stones", 0)), max(0, STONE_DAILY_CAP - stones_today))
    wallet = _wallet(save)
    wallet["stones"] = int(wallet.get("stones", 0)) + award
    wallet["lifetimeEarned"] = int(wallet.get("lifetimeEarned", 0)) + award

    # Record the check-in in the day's DailyTaskRecord.
    if record is None:
        record = {
            "logicalDate": logical_date,
            "mode": "EMERGENCY" if _emergency_on(save, logical_date) else "NORMAL",
            "items": [],
            "energyScore": None,
            "stressScore": None,
            "baselineRequired": BASELINE_REQUIRED_EMERGENCY if _emergency_on(save, logical_date) else BASELINE_REQUIRED_NORMAL,
            "baselineDone": 0,
            "advancedDone": 0,
            "stonesEarned": 0,
            "firstSubmitAt": at_ms,
            "updatedAt": at_ms,
            "settled": False,
        }
        save.setdefault("dailyRecords", []).append(record)
    record["items"].append({
        "taskId": task_id,
        "tier": task.get("tier"),
        "zone": task["zone"],
        "doneAt": at_ms,
        "erosionDelta": whole_delta,
        "note": None,
    })
    if task.get("tier") == "BASELINE":
        record["baselineDone"] = int(record.get("baselineDone", 0)) + 1
    else:
        record["advancedDone"] = int(record.get("advancedDone", 0)) + 1
    record["stonesEarned"] = stones_today + award
    record["updatedAt"] = at_ms

    _applied_ops(save).append(f"task:{task_id}:{logical_date}")
    save["lastSavedAt"] = at_ms
    clears = _check_red_clears(save, at_ms)
    newly = unlock_achievements(save, content, at_ms)

    explanation = [f"完成了「{task.get('title')}」（{task['zone']}区，{task.get('tier')}）。"]
    if zone_was_red:
        explanation.append(f"{task['zone']}区正处红灯期，打卡不降低侵蚀（红灯期规则），侵蚀保持 {change['after']}。")
    elif whole_delta:
        explanation.append(f"{task['zone']}区侵蚀 {change['before']} → {change['after']}（任务效果 {milli / 1000:g}）。")
    else:
        explanation.append(f"{task['zone']}区侵蚀保持 {change['after']}（已到下限）。")
    if award:
        explanation.append(f"获得 {award} 颗基石（今日已得 {stones_today + award}/{STONE_DAILY_CAP}）。")
    else:
        explanation.append("今日基石已达 40 颗上限，本次无基石奖励。")
    if change["red_triggered"]:
        explanation.append(f"{task['zone']}区侵蚀达到 {change['after']}，触发红灯：需就医确认并经过 72 小时观察才能解除。")
    for clear in clears:
        explanation.append(f"{clear['zone']}区红灯已解除，侵蚀复位到 79（就医确认 + 72 小时已满）。")

    result = {
        "action": "task_complete",
        "task_id": task_id,
        "logical_date": logical_date,
        "zone": task["zone"],
        "erosion": {"before": change["before"], "after": change["after"], "delta": whole_delta,
                    "red_zone_zeroed": bool(zone_was_red)},
        "stones_awarded": award,
        "wallet": stones_summary(save),
        "red_triggered": change["red_triggered"],
        "red_cleared": clears,
        "newly_unlocked_achievements": newly,
        "explanation": explanation,
    }
    return save, result


# ---------------------------------------------------------------------------
# Event resolution
# ---------------------------------------------------------------------------

def resolve_event(save: dict, content: dict, event_id: str, option_id: str,
                  now: datetime, device_id: str | None = None) -> tuple[dict, dict]:
    """Apply one scenario-event choice. Mutates a caller-made deep
    copy; returns (new_save, result). Raises GameRuleError."""
    at_ms = now_ms(now)
    today = server_logical_date(now)
    today_str = today.isoformat()
    idx = ContentIndex(content)
    event = idx.event(event_id)
    option = None
    for opt in event.get("options", []) or []:
        if opt.get("id") == option_id:
            option = opt
            break
    if option is None:
        raise _err(404, "unknown_option",
                   f"event {event_id} has no option {option_id!r}")

    # Gap rules: per-template minGapDays, global 8h gap, max 2/day.
    events = save.get("events", []) or []
    last_same = None
    for ev in events:
        if ev.get("templateId") == event_id:
            if last_same is None or ev.get("logicalDate", "") > last_same.get("logicalDate", ""):
                last_same = ev
    if last_same is not None:
        gap = (today - _parse_date(last_same["logicalDate"])).days
        min_gap = int(event.get("minGapDays", 0))
        if gap < min_gap:
            raise _err(409, "event_gap",
                       f"event {event_id} last occurred {last_same['logicalDate']} "
                       f"({gap} days ago); it needs {min_gap} days between occurrences "
                       f"({min_gap - gap} more day(s))",
                       extra={"last_date": last_same["logicalDate"], "days_remaining": min_gap - gap})
    recent = [ev for ev in events if int(ev.get("occurredAt", 0)) > at_ms - EVENT_MIN_GAP_MS]
    if recent:
        raise _err(409, "event_too_soon",
                   "another event was resolved less than 8 hours ago; events need at least 8 hours apart")
    today_count = sum(1 for ev in events if ev.get("logicalDate") == today_str)
    if today_count >= EVENT_MAX_PER_DAY:
        raise _err(409, "event_daily_limit",
                   f"at most {EVENT_MAX_PER_DAY} events can be resolved per day")

    zones = _zone_map(save)
    changes = []
    explanation = [f"事件「{event.get('title')}」：选择了「{option.get('label')}」。"]
    applied_deltas: dict[str, int] = {}
    for zone_id, delta in (option.get("deltas", {}) or {}).items():
        zone = zones.get(zone_id)
        if zone is None:
            continue
        zone_is_red = int(zone.get("erosion", 0)) >= RED_AT
        # DeltaSource whitelist: event-choice negative deltas are
        # zeroed while the zone is red.
        applied = 0 if (zone_is_red and delta < 0) else int(delta)
        change = apply_milli(zone, applied * 1000, at_ms)
        applied_deltas[zone_id] = change["after"] - change["before"]
        changes.append({
            "zone": zone_id, "before": change["before"], "after": change["after"],
            "delta": change["after"] - change["before"],
            "requested_delta": int(delta),
            "red_zone_zeroed": bool(zone_is_red and delta < 0),
            "red_triggered": change["red_triggered"],
        })
        if zone_is_red and delta < 0:
            explanation.append(f"{zone_id}区正处红灯期，该选择的减侵蚀效果被归零（红灯期规则），侵蚀保持 {change['after']}。")
        elif change["after"] != change["before"]:
            explanation.append(f"{zone_id}区侵蚀 {change['before']} → {change['after']}（{delta:+d}）。")
        if change["red_triggered"]:
            explanation.append(f"{zone_id}区侵蚀达到 {change['after']}，触发红灯：需就医确认并经过 72 小时观察才能解除。")

    save.setdefault("events", []).append({
        "eventId": f"evt-{at_ms}",
        "templateId": event_id,
        "occurredAt": at_ms,
        "logicalDate": today_str,
        "chosenOptionId": option_id,
        "deltas": applied_deltas,
        "contextTags": list(event.get("tags", []) or []),
    })
    _applied_ops(save).append(f"event:{event_id}:{at_ms}")
    save["lastSavedAt"] = at_ms
    clears = _check_red_clears(save, at_ms)
    newly = unlock_achievements(save, content, at_ms)
    for clear in clears:
        explanation.append(f"{clear['zone']}区红灯已解除，侵蚀复位到 79（就医确认 + 72 小时已满）。")
    if option.get("resultText"):
        explanation.append(option["resultText"])

    result = {
        "action": "event_resolve",
        "event_id": event_id,
        "option_id": option_id,
        "logical_date": today_str,
        "changes": changes,
        "red_cleared": clears,
        "newly_unlocked_achievements": newly,
        "explanation": explanation,
    }
    return save, result


# ---------------------------------------------------------------------------
# Daily settlement
# ---------------------------------------------------------------------------

def _settle_level(save: dict, content: dict, settle_date: date, at_ms: int, explanation: list) -> dict | None:
    """Update the current level's tally + pass/fail/grace after a
    day is settled. Returns a level summary, or None when the save
    carries no usable level state."""
    entry = _current_level_entry(save)
    if entry is None:
        return None
    idx = ContentIndex(content)
    levels = save.get("levels", {}) or {}
    record = day_record(save, settle_date.isoformat())
    emergency = record.get("mode") == "EMERGENCY" if record else _emergency_on(save, settle_date.isoformat())
    required = int(record.get("baselineRequired", 0)) if record else (
        BASELINE_REQUIRED_EMERGENCY if emergency else BASELINE_REQUIRED_NORMAL)
    done = int(record.get("baselineDone", 0)) if record else 0
    cycles = entry.setdefault("cycles", [])
    if not any(c.get("date") == settle_date.isoformat() for c in cycles):
        cycles.append({
            "date": settle_date.isoformat(),
            "mode": "EMERGENCY" if emergency else "NORMAL",
            "required": required,
            "done": done,
        })

    end = _parse_date(entry["endDate"]) if entry.get("endDate") else None
    status = entry.get("status", "ACTIVE")
    level_info = idx.levels.get(entry["levelId"], {})
    # Settling the window's last day completes the window, so the
    # pass/fail evaluation runs on settle_date >= end (not > end).
    if end is not None and settle_date >= end and status in ("ACTIVE", "GRACE"):
        in_window = _attainment(cycles, entry["endDate"])
        overall = _attainment(cycles)  # window + grace days so far
        if in_window >= LEVEL_PASS_RATE or (status == "GRACE" and overall >= LEVEL_PASS_RATE):
            _pass_level(save, entry, at_ms, explanation)
        elif settle_date <= end + timedelta(days=GRACE_DAYS):
            entry["status"] = "GRACE"
            entry["graceDaysUsed"] = (settle_date - end).days
            explanation.append(
                f"第 {entry['levelId']} 关（{level_info.get('name')}）两周达成率 "
                f"{in_window:.0%}，未到 80%，进入 7 天宽限期（已用 {(settle_date - end).days} 天）。")
        else:
            entry["status"] = "FAILED_RETRYABLE"
            explanation.append(
                f"第 {entry['levelId']} 关（{level_info.get('name')}）宽限期已过，达成率 "
                f"{overall:.0%}，未通过，可重试。")
    return {
        "level_id": entry["levelId"],
        "status": entry.get("status"),
        "attainment": round(_attainment(cycles), 3),
        "grace_days_used": int(entry.get("graceDaysUsed", 0)),
    }


def _pass_level(save: dict, entry: dict, at_ms: int, explanation: list) -> None:
    """Mark the current level PASSED and advance (or enter
    MAINTENANCE after level 6)."""
    levels = save.get("levels", {}) or {}
    entry["status"] = "PASSED"
    entry["passedAt"] = at_ms
    current_id = int(entry["levelId"])
    explanation.append(f"第 {current_id} 关通过！达成率 {_attainment(entry.get('cycles', [])):.0%}。")
    if current_id >= TOTAL_LEVELS:
        levels["era"] = "MAINTENANCE"
        levels["maintenance"] = {"startedAt": entry.get("endDate"), "quarters": []}
        explanation.append("六关全部通过，进入维稳时代。")
        return
    levels["currentLevelId"] = current_id + 1
    for other in _level_progress_entries(save):
        if other.get("levelId") == current_id + 1 and other.get("status") == "LOCKED":
            other["status"] = "ACTIVE"
            explanation.append(f"第 {current_id + 1} 关已解锁。")


def settle_day(save: dict, content: dict, logical_date: str,
               now: datetime, device_id: str | None = None) -> tuple[dict, dict]:
    """Daily erosion settlement for one logical date. Charges missed
    BASELINE tasks (+3 per missed zone, capped at 3/day/zone) and
    emergency drift (+0.3/zone, shared period cap +6). Done tasks are
    NOT re-charged here: their reductions were already applied at
    completion time (see complete_task) or by the client before sync,
    and the day record carries them as evidence.

    Idempotent: if the day was already settled (appliedOps contains
    the settle op, or the day record is marked settled), the save is
    returned unchanged with ``already_settled: True`` — the router
    replays the stored ledger result instead of charging twice.
    """
    at_ms = now_ms(now)
    today = server_logical_date(now)
    target = _parse_date(logical_date)
    if target > today:
        raise _err(422, "future_date", f"cannot settle a future date: {logical_date}")
    idx = ContentIndex(content)
    op_id = f"settle:{logical_date}"
    record = day_record(save, logical_date)
    if op_id in _applied_ops(save) or (record is not None and record.get("settled")):
        return save, {
            "action": "daily_settle",
            "logical_date": logical_date,
            "already_settled": True,
            "explanation": [f"{logical_date} 已结算过，本次不重复扣侵蚀。"],
        }

    zones = _zone_map(save)
    emergency = (record.get("mode") == "EMERGENCY") if record else _emergency_on(save, logical_date)
    em = save.setdefault("emergency", {})
    drift_remaining = max(0, EMERGENCY_DRIFT_CAP - int(em.get("periodDriftMilli", 0)))
    changes = []
    explanation = [f"结算 {logical_date}（{'应急日' if emergency else '普通日'}）。"]
    total_drift = 0
    for zone_id in ZONE_IDS:
        baseline = idx.baseline_by_zone.get(zone_id)
        done = False
        done_delta = None
        if record is not None and baseline is not None:
            for item in record.get("items", []) or []:
                if item.get("taskId") == baseline["id"]:
                    done = True
                    done_delta = item.get("erosionDelta")
                    break
        zone = zones[zone_id]
        before = int(zone.get("erosion", 0))
        if done:
            explanation.append(
                f"{zone_id}区：基础任务已完成（结算前已减侵蚀 {done_delta}），今日不扣。")
            change = {"zone": zone_id, "before": before, "after": before,
                      "delta": 0, "missed": False, "red_triggered": False}
        else:
            # Missed baseline: +3 (DAILY_GAIN_CAP). Settlement is a
            # penalty, so it still applies in a red zone.
            change = apply_milli(zone, DAILY_GAIN_CAP * 1000, at_ms)
            change = {"zone": zone_id, "before": before, "after": change["after"],
                      "delta": change["after"] - before, "missed": True,
                      "red_triggered": change["red_triggered"]}
            explanation.append(
                f"{zone_id}区：基础任务漏做，侵蚀 {before} → {change['after']}（+{DAILY_GAIN_CAP}）。")
            if change["red_triggered"]:
                explanation.append(
                    f"{zone_id}区侵蚀达到 {change['after']}，触发红灯：需就医确认并经过 72 小时观察才能解除。")
        # Emergency drift, shared period cap.
        if emergency and drift_remaining > 0:
            drift = min(EMERGENCY_DRIFT_MILLI, drift_remaining)
            drift_change = apply_milli(zone, drift, at_ms)
            total_drift += drift
            drift_remaining -= drift
            change["after"] = drift_change["after"]
            change["delta"] = drift_change["after"] - before
            change["red_triggered"] = change["red_triggered"] or drift_change["red_triggered"]
            explanation.append(f"{zone_id}区：应急日漂移 +{drift / 1000:g}。")
        changes.append(change)

    if emergency:
        em["periodDriftMilli"] = int(em.get("periodDriftMilli", 0)) + total_drift
        if total_drift == 0 and EMERGENCY_DRIFT_CAP - int(em.get("periodDriftMilli", 0)) <= 0:
            explanation.append("应急漂移已达本周期上限 +6，不再增加。")

    if record is not None:
        record["settled"] = True
        record["updatedAt"] = at_ms
    clock = save.setdefault("clock", {})
    clock["lastSettledDate"] = logical_date
    _applied_ops(save).append(op_id)
    save["lastSavedAt"] = at_ms
    level_summary = _settle_level(save, content, target, at_ms, explanation)
    clears = _check_red_clears(save, at_ms)
    for clear in clears:
        explanation.append(f"{clear['zone']}区红灯已解除，侵蚀复位到 79（就医确认 + 72 小时已满）。")
    newly = unlock_achievements(save, content, at_ms)

    result = {
        "action": "daily_settle",
        "logical_date": logical_date,
        "already_settled": False,
        "emergency": emergency,
        "changes": changes,
        "level": level_summary,
        "red_cleared": clears,
        "newly_unlocked_achievements": newly,
        "explanation": explanation,
    }
    return save, result


# ---------------------------------------------------------------------------
# Derived state (read-only)
# ---------------------------------------------------------------------------

def derive_state(save: dict, content: dict, now: datetime) -> dict:
    """Read-only derived game state for GET /game/state. Never
    mutates the save; achievements listed under
    ``would_unlock`` are computed, not persisted."""
    at_ms = now_ms(now)
    today = server_logical_date(now)
    today_str = today.isoformat()
    idx = ContentIndex(content)
    zones = _zone_map(save)
    locked, lock_reason = is_task_locked(save)
    record = day_record(save, today_str)
    done_ids = {it.get("taskId") for it in (record.get("items", []) if record else [])}
    stones_today = int(record.get("stonesEarned", 0)) if record else 0

    zone_list = []
    for zone_id in ZONE_IDS:
        zone = zones.get(zone_id)
        if zone is None:
            continue
        erosion = int(zone.get("erosion", 0))
        zone_list.append({
            "zone": zone_id,
            "erosion": erosion,
            "state": zone_state(erosion, zone.get("stateSnapshot", "GREEN")),
            "red": erosion >= RED_AT,
            "red_triggered_at": zone.get("redTriggeredAt"),
            "red_acknowledged": zone.get("redAckAt") is not None,
            "red_clear_status": red_clear_status(zone, at_ms),
            "medical_confirmed": zone.get("medicalConfirmedAt") is not None,
        })

    level = level_state(save, content, today)

    tasks = []
    for task in content.get("tasks", []) or []:
        zone = zones.get(task["zone"], {})
        zone_red = int(zone.get("erosion", 0)) >= RED_AT
        level_locked = False
        if task.get("tier") == "ADVANCED":
            zone_level = idx.level_by_zone.get(task["zone"])
            if zone_level is not None:
                entries = {e.get("levelId"): e for e in _level_progress_entries(save)}
                ze = entries.get(zone_level["id"])
                if ze is not None and ze.get("status") == "LOCKED":
                    level_locked = True
        tasks.append({
            "id": task["id"],
            "title": task.get("title"),
            "zone": task["zone"],
            "tier": task.get("tier"),
            "stones": task.get("stones"),
            "erosion_milli": task.get("erosionMilli"),
            "done_today": task["id"] in done_ids,
            "effect_if_done": 0 if zone_red else int(task.get("erosionMilli", 0)) // 1000,
            "locked": locked or level_locked,
            "lock_reason": ("tasks_locked: " + lock_reason) if locked else (
                "level_locked" if level_locked else None),
        })

    unlocked = [
        {"achievement_id": a.get("achievementId"), "unlocked_at": a.get("unlockedAt")}
        for a in save.get("achievements", []) or []
        if a.get("unlockedAt") is not None
    ]
    # Phase 3: Grove-style forest — one tree per zone, derived purely
    # from this save + the published content (see app/grove.py).
    from .grove import derive_grove
    grove = derive_grove(save, content, now)
    return {
        "server_logical_date": today_str,
        "zones": zone_list,
        "grove": grove,
        "level": level,
        "wallet": {**stones_summary(save), "stones_today": stones_today,
                   "stones_daily_cap": STONE_DAILY_CAP,
                   "stones_daily_remaining": max(0, STONE_DAILY_CAP - stones_today)},
        "tasks_today": tasks,
        "achievements_unlocked": unlocked,
        "achievements_would_unlock": evaluate_achievements(save, content),
        "tasks_locked": locked,
        "tasks_lock_reason": lock_reason or None,
        "events_today": sum(
            1 for ev in save.get("events", []) or [] if ev.get("logicalDate") == today_str),
        "events_remaining_today": max(0, EVENT_MAX_PER_DAY - sum(
            1 for ev in save.get("events", []) or [] if ev.get("logicalDate") == today_str)),
    }
