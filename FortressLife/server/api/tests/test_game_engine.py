"""Game engine unit tests — Backend Phase 2.

Pure-function tests: no DB, no HTTP. ``now`` is fixed so the
server logical date is deterministic (2026-12-01, 10:00 UTC).
Content is the real bundled v1 (loaded from api/content/content.json).
"""
import copy
from datetime import date, datetime, timedelta, timezone

import pytest

from app.content import load_bundle
from app.game_engine import (
    GameRuleError,
    apply_milli,
    complete_task,
    derive_state,
    evaluate_achievements,
    level_state,
    maybe_clear_red,
    red_clear_status,
    resolve_event,
    server_logical_date,
    settle_day,
    zone_state,
)
from tests.conftest import ZONE_IDS, make_save

NOW = datetime(2026, 12, 1, 10, 0, tzinfo=timezone.utc)
NOW_MS = int(NOW.timestamp() * 1000)
TODAY = date(2026, 12, 1)


@pytest.fixture(scope="module")
def content():
    return load_bundle()


def game_save(**overrides):
    """make_save + a proper LevelState anchored so level 1 covers
    2026-11-24 .. 2026-12-07 (today is inside the window)."""
    save = make_save()
    start = date(2026, 11, 24)
    levels = []
    for i in range(1, 7):
        s = start + timedelta(days=(i - 1) * 14)
        levels.append({
            "levelId": i,
            "startDate": s.isoformat(),
            "endDate": (s + timedelta(days=13)).isoformat(),
            "status": "ACTIVE" if i == 1 else "LOCKED",
            "cycles": [],
            "passedAt": None,
            "narrativeSeen": False,
            "graceDaysUsed": 0,
        })
    save["levels"] = {"era": "FOUNDATION", "currentLevelId": 1, "levels": levels}
    for key, value in overrides.items():
        save[key] = value
    return save


def set_erosion(save, zone_id, erosion, **extra):
    for z in save["zones"]:
        if z["zoneId"] == zone_id:
            z["erosion"] = erosion
            z.update(extra)
            return z
    raise AssertionError(zone_id)


def zone_of(save, zone_id):
    return next(z for z in save["zones"] if z["zoneId"] == zone_id)


# --- time / zone state ------------------------------------------------------

def test_server_logical_date_cut():
    assert server_logical_date(datetime(2026, 12, 1, 3, 59, tzinfo=timezone.utc)) == date(2026, 11, 30)
    assert server_logical_date(datetime(2026, 12, 1, 4, 0, tzinfo=timezone.utc)) == date(2026, 12, 1)
    assert server_logical_date(datetime(2026, 12, 1, 23, 0, tzinfo=timezone.utc)) == date(2026, 12, 1)


def test_zone_state_hysteresis():
    assert zone_state(0) == "GREEN"
    assert zone_state(39, "GREEN") == "GREEN"
    assert zone_state(39, "YELLOW") == "YELLOW"  # 35..39 keeps yellow
    assert zone_state(34, "YELLOW") == "GREEN"    # below 35 always green
    assert zone_state(40) == "YELLOW"
    assert zone_state(79) == "YELLOW"
    assert zone_state(80) == "RED"


def test_apply_milli_carry_and_clamp():
    zone = {"zoneId": "sleep", "erosion": 10, "fractionCarry": 0}
    change = apply_milli(zone, 30, NOW_MS)  # +0.03
    assert (zone["erosion"], zone["fractionCarry"]) == (10, 30)
    assert change["red_triggered"] is False
    apply_milli(zone, 30 * 33, NOW_MS)  # +0.99 -> total carry 1020
    assert (zone["erosion"], zone["fractionCarry"]) == (11, 20)
    apply_milli(zone, -50_000, NOW_MS)
    assert (zone["erosion"], zone["fractionCarry"]) == (0, 0)  # clamped at 0
    apply_milli(zone, 150_000, NOW_MS)
    assert zone["erosion"] == 100  # clamped at 100


def test_apply_milli_red_trigger():
    zone = {"zoneId": "sleep", "erosion": 79, "fractionCarry": 0}
    change = apply_milli(zone, 1000, NOW_MS)
    assert change["red_triggered"] is True
    assert zone["erosion"] == 80
    assert zone["redTriggeredAt"] == NOW_MS
    assert zone["stateSnapshot"] == "RED"


def test_red_clear_status_and_clamp():
    zone = {"zoneId": "sleep", "erosion": 85, "redTriggeredAt": NOW_MS - 73 * 3600 * 1000,
            "medicalConfirmedAt": NOW_MS - 1000}
    assert red_clear_status(zone, NOW_MS) == "allowed"
    assert maybe_clear_red(zone, NOW_MS) is True
    assert zone["erosion"] == 79
    assert zone["redTriggeredAt"] is None
    assert zone["medicalConfirmedAt"] is not None  # kept as evidence

    zone = {"zoneId": "sleep", "erosion": 85, "redTriggeredAt": NOW_MS - 10 * 3600 * 1000,
            "medicalConfirmedAt": NOW_MS}
    assert red_clear_status(zone, NOW_MS) == "cooldown"
    assert maybe_clear_red(zone, NOW_MS) is False

    zone = {"zoneId": "sleep", "erosion": 85, "redTriggeredAt": NOW_MS - 80 * 3600 * 1000}
    assert red_clear_status(zone, NOW_MS) == "need_medical"

    zone = {"zoneId": "sleep", "erosion": 50}
    assert red_clear_status(zone, NOW_MS) == "not_red"


# --- task completion --------------------------------------------------------

def test_complete_baseline_task(content):
    save = game_save()
    new_save, result = complete_task(copy.deepcopy(save), content,
                                     "baseline.sleep.lights_out", "2026-12-01", NOW)
    assert result["erosion"] == {"before": 0, "after": 0, "delta": 0, "red_zone_zeroed": False}
    # erosion was 0 in the fixture, so -3 clamps at 0; use a save with erosion to see the drop
    save = game_save()
    set_erosion(save, "sleep", 10)
    new_save, result = complete_task(copy.deepcopy(save), content,
                                     "baseline.sleep.lights_out", "2026-12-01", NOW)
    assert result["erosion"]["before"] == 10 and result["erosion"]["after"] == 7
    assert result["stones_awarded"] == 3
    assert result["wallet"]["stones"] == 13  # fixture wallet starts at 10
    assert result["wallet"]["lifetime_earned"] == 3
    rec = next(r for r in new_save["dailyRecords"] if r["logicalDate"] == "2026-12-01")
    assert rec["baselineDone"] == 1
    assert rec["items"][0]["taskId"] == "baseline.sleep.lights_out"
    assert rec["items"][0]["erosionDelta"] == -3
    assert "task:baseline.sleep.lights_out:2026-12-01" in new_save["appliedOps"]


def test_complete_task_double_rejected(content):
    save = game_save()
    save, _ = complete_task(save, content, "baseline.sleep.lights_out", "2026-12-01", NOW)
    with pytest.raises(GameRuleError) as exc:
        complete_task(copy.deepcopy(save), content, "baseline.sleep.lights_out", "2026-12-01", NOW)
    assert exc.value.code == "already_completed" and exc.value.status_code == 409


def test_complete_task_unknown_and_wrong_day(content):
    save = game_save()
    with pytest.raises(GameRuleError) as exc:
        complete_task(copy.deepcopy(save), content, "baseline.nope", "2026-12-01", NOW)
    assert exc.value.status_code == 404
    with pytest.raises(GameRuleError) as exc:
        complete_task(copy.deepcopy(save), content, "baseline.sleep.lights_out", "2026-11-30", NOW)
    assert exc.value.code == "not_today" and exc.value.status_code == 422
    with pytest.raises(GameRuleError) as exc:
        complete_task(copy.deepcopy(save), content, "baseline.sleep.lights_out", "2026-12-02", NOW)
    assert exc.value.code == "not_today"


def test_complete_task_daily_stone_cap(content):
    save = game_save()
    # Pre-fill today with 38 stones earned (cap is 40).
    rec = {
        "logicalDate": "2026-12-01", "mode": "NORMAL", "items": [],
        "energyScore": None, "stressScore": None, "baselineRequired": 5,
        "baselineDone": 0, "advancedDone": 0, "stonesEarned": 38,
        "firstSubmitAt": NOW_MS, "updatedAt": NOW_MS, "settled": False,
    }
    save["dailyRecords"] = [rec]
    # Baseline task (3 stones): 38 already earned, cap 40 -> award 2.
    _, result = complete_task(copy.deepcopy(save), content,
                              "baseline.strength.move", "2026-12-01", NOW)
    assert result["stones_awarded"] == 2  # 3 requested, capped at 40 - 38
    assert "40" in " ".join(result["explanation"])


def test_complete_task_red_zone_zeroed_and_locked(content):
    save = game_save()
    set_erosion(save, "sleep", 85, redTriggeredAt=NOW_MS - 1000, redAckAt=None)
    # Unacknowledged red locks ALL check-ins.
    with pytest.raises(GameRuleError) as exc:
        complete_task(copy.deepcopy(save), content, "baseline.strength.move", "2026-12-01", NOW)
    assert exc.value.code == "tasks_locked" and exc.value.status_code == 409
    # Once acknowledged, check-ins in the red zone apply 0 erosion.
    set_erosion(save, "sleep", 85, redTriggeredAt=NOW_MS - 1000, redAckAt=NOW_MS - 500)
    _, result = complete_task(copy.deepcopy(save), content,
                              "baseline.sleep.lights_out", "2026-12-01", NOW)
    assert result["erosion"]["delta"] == 0
    assert result["erosion"]["red_zone_zeroed"] is True
    assert result["stones_awarded"] == 3  # effort still earns stones


def test_complete_advanced_task_level_locked(content):
    save = game_save()
    # Strength is level 2, still LOCKED while level 1 is current.
    with pytest.raises(GameRuleError) as exc:
        complete_task(copy.deepcopy(save), content, "advanced.strength.session_a", "2026-12-01", NOW)
    assert exc.value.code == "level_locked" and exc.value.status_code == 409
    # Baseline tasks are always allowed even for locked levels' zones.
    _, result = complete_task(copy.deepcopy(save), content, "baseline.strength.move", "2026-12-01", NOW)
    assert result["stones_awarded"] == 3


def test_complete_task_no_level_state_skips_gate(content):
    save = make_save()  # levels == {} — legacy save, no gate
    _, result = complete_task(copy.deepcopy(save), content, "advanced.strength.session_a", "2026-12-01", NOW)
    assert result["stones_awarded"] == 5


# --- event resolution -------------------------------------------------------

def test_resolve_event_success(content):
    save = game_save()
    set_erosion(save, "sleep", 10)
    set_erosion(save, "mind", 10)
    _, result = resolve_event(copy.deepcopy(save), content, "event.exam_night", "sleep", NOW)
    change = next(c for c in result["changes"] if c["zone"] == "sleep")
    assert change["before"] == 10 and change["after"] == 8 and change["delta"] == -2
    mind = next(c for c in result["changes"] if c["zone"] == "mind")
    assert mind["before"] == 10 and mind["after"] == 9 and mind["delta"] == -1
    assert any("合上书" in line for line in result["explanation"])


def test_resolve_event_unknown_option(content):
    save = game_save()
    with pytest.raises(GameRuleError) as exc:
        resolve_event(copy.deepcopy(save), content, "event.exam_night", "nope", NOW)
    assert exc.value.status_code == 404


def test_resolve_event_gap_enforced(content):
    save = game_save()
    save["events"] = [{
        "eventId": "evt-1", "templateId": "event.exam_night",
        "occurredAt": NOW_MS - 2 * 24 * 3600 * 1000, "logicalDate": "2026-11-29",
        "chosenOptionId": "sleep", "deltas": {"sleep": -2}, "contextTags": [],
    }]
    with pytest.raises(GameRuleError) as exc:
        resolve_event(copy.deepcopy(save), content, "event.exam_night", "sleep", NOW)
    assert exc.value.code == "event_gap" and exc.value.status_code == 409
    assert exc.value.extra["days_remaining"] == 1  # minGap 3, 2 days passed
    # A different event is fine (global 8h gap passed).
    _, result = resolve_event(copy.deepcopy(save), content, "event.short_video", "stop", NOW)
    assert result["event_id"] == "event.short_video"


def test_resolve_event_global_gap_and_daily_limit(content):
    save = game_save()
    save, _ = resolve_event(save, content, "event.short_video", "stop", NOW)
    # Second event within 8h is rejected.
    with pytest.raises(GameRuleError) as exc:
        resolve_event(copy.deepcopy(save), content, "event.exam_night", "sleep", NOW)
    assert exc.value.code == "event_too_soon"
    # After 9h it is allowed (still same logical day, second of two).
    later = NOW + timedelta(hours=9)
    save, _ = resolve_event(save, content, "event.exam_night", "sleep", later)
    # Third event the same day hits the daily limit (03:30 next
    # morning is still the 2026-12-01 logical day, 04:00 cut).
    later2 = later + timedelta(hours=8, minutes=30)
    with pytest.raises(GameRuleError) as exc:
        resolve_event(copy.deepcopy(save), content, "event.sitting", "walk", later2)
    assert exc.value.code == "event_daily_limit"


def test_resolve_event_red_zone_negative_zeroed(content):
    save = game_save()
    set_erosion(save, "sleep", 85, redTriggeredAt=NOW_MS - 1000, redAckAt=NOW_MS - 500)
    _, result = resolve_event(copy.deepcopy(save), content, "event.exam_night", "sleep", NOW)
    change = next(c for c in result["changes"] if c["zone"] == "sleep")
    assert change["requested_delta"] == -2 and change["delta"] == 0
    assert change["red_zone_zeroed"] is True


# --- daily settlement -------------------------------------------------------

def test_settle_charges_missed_baselines(content):
    save = game_save()
    set_erosion(save, "sleep", 10)
    set_erosion(save, "strength", 5)
    _, result = settle_day(copy.deepcopy(save), content, "2026-12-01", NOW)
    assert result["already_settled"] is False
    by_zone = {c["zone"]: c for c in result["changes"]}
    assert by_zone["sleep"]["before"] == 10 and by_zone["sleep"]["after"] == 13
    assert by_zone["strength"]["after"] == 8
    assert all(c["missed"] for c in result["changes"])


def test_settle_done_tasks_not_charged(content):
    save = game_save()
    set_erosion(save, "sleep", 10)
    save, _ = complete_task(save, content, "baseline.sleep.lights_out", "2026-12-01", NOW)
    assert zone_of(save, "sleep")["erosion"] == 7
    save, result = settle_day(save, content, "2026-12-01", NOW)
    by_zone = {c["zone"]: c for c in result["changes"]}
    assert by_zone["sleep"]["missed"] is False and by_zone["sleep"]["after"] == 7
    assert by_zone["strength"]["after"] == 3  # missed, 0 -> 3
    rec = next(r for r in save["dailyRecords"] if r["logicalDate"] == "2026-12-01")
    assert rec["settled"] is True
    assert save["clock"]["lastSettledDate"] == "2026-12-01"


def test_settle_idempotent(content):
    save = game_save()
    save, first = settle_day(save, content, "2026-12-01", NOW)
    _, second = settle_day(copy.deepcopy(save), content, "2026-12-01", NOW)
    assert second["already_settled"] is True
    assert zone_of(save, "sleep")["erosion"] == 3  # charged exactly once


def test_settle_future_date_rejected(content):
    save = game_save()
    with pytest.raises(GameRuleError) as exc:
        settle_day(copy.deepcopy(save), content, "2026-12-02", NOW)
    assert exc.value.code == "future_date"


def test_settle_emergency_drift(content):
    save = game_save()
    save["dailyRecords"] = [{
        "logicalDate": "2026-12-01", "mode": "EMERGENCY", "items": [],
        "energyScore": None, "stressScore": None, "baselineRequired": 2,
        "baselineDone": 0, "advancedDone": 0, "stonesEarned": 0,
        "firstSubmitAt": NOW_MS, "updatedAt": NOW_MS, "settled": False,
    }]
    _, result = settle_day(copy.deepcopy(save), content, "2026-12-01", NOW)
    assert result["emergency"] is True
    by_zone = {c["zone"]: c for c in result["changes"]}
    # missed baseline +3 plus emergency drift +0.3 -> fractionCarry 30, erosion +3
    assert by_zone["sleep"]["after"] == 3
    assert zone_of(save, "sleep")["fractionCarry"] == 0  # fixture save, not mutated copy
    new_save, _ = settle_day(copy.deepcopy(save), content, "2026-12-01", NOW)
    assert zone_of(new_save, "sleep")["fractionCarry"] == 30
    assert new_save["emergency"]["periodDriftMilli"] == 30 * 6


def test_settle_triggers_red(content):
    save = game_save()
    set_erosion(save, "sleep", 78)
    new_save, result = settle_day(copy.deepcopy(save), content, "2026-12-01", NOW)
    by_zone = {c["zone"]: c for c in result["changes"]}
    assert by_zone["sleep"]["after"] == 81
    assert by_zone["sleep"]["red_triggered"] is True
    assert zone_of(new_save, "sleep")["redTriggeredAt"] == NOW_MS


def test_settle_level_pass_and_advance(content):
    save = game_save()
    # 14 days of cycles at 100% attainment inside the level-1 window.
    entry = save["levels"]["levels"][0]
    entry["cycles"] = [
        {"date": (date(2026, 11, 24) + timedelta(days=i)).isoformat(),
         "mode": "NORMAL", "required": 5, "done": 5}
        for i in range(14)
    ]
    # Settle the window's last day (2026-12-07) with a matching now.
    now = datetime(2026, 12, 7, 10, 0, tzinfo=timezone.utc)
    new_save, result = settle_day(copy.deepcopy(save), content, "2026-12-07", now)
    assert result["level"]["status"] == "PASSED"
    assert new_save["levels"]["currentLevelId"] == 2
    assert new_save["levels"]["levels"][1]["status"] == "ACTIVE"


def test_settle_level_fail_goes_to_grace_then_fails(content):
    save = game_save()
    entry = save["levels"]["levels"][0]
    entry["cycles"] = [
        {"date": (date(2026, 11, 24) + timedelta(days=i)).isoformat(),
         "mode": "NORMAL", "required": 5, "done": 2}
        for i in range(14)
    ]
    new_save, result = settle_day(copy.deepcopy(save), content, "2026-12-07",
                                   datetime(2026, 12, 7, 10, 0, tzinfo=timezone.utc))
    assert result["level"]["status"] == "GRACE"
    assert result["level"]["grace_days_used"] == 0  # settle date == end date
    # Settle 8 days after the window end: grace expired, still failing.
    new_save, result = settle_day(new_save, content, "2026-12-15",
                                  datetime(2026, 12, 15, 10, 0, tzinfo=timezone.utc))
    assert result["level"]["status"] == "FAILED_RETRYABLE"


def test_settle_level_six_pass_enters_maintenance(content):
    save = game_save()
    save["levels"]["currentLevelId"] = 6
    for e in save["levels"]["levels"]:
        e["status"] = "PASSED" if e["levelId"] < 6 else "ACTIVE"
    entry = save["levels"]["levels"][5]
    entry["cycles"] = [
        {"date": (date(2027, 1, 26) + timedelta(days=i)).isoformat(),
         "mode": "NORMAL", "required": 5, "done": 5}
        for i in range(14)
    ]
    entry["startDate"] = "2027-01-26"
    entry["endDate"] = "2027-02-08"
    new_save, result = settle_day(copy.deepcopy(save), content, "2027-02-08",
                                  datetime(2027, 2, 8, 10, 0, tzinfo=timezone.utc))
    assert new_save["levels"]["era"] == "MAINTENANCE"
    assert result["level"]["status"] == "PASSED"


# --- achievements -----------------------------------------------------------

def test_achievements_first_task_and_comeback(content):
    save = game_save()
    assert evaluate_achievements(save, content) == []
    save, _ = complete_task(save, content, "baseline.sleep.lights_out", "2026-12-01", NOW)
    # complete_task already unlocked it (idempotent): it is in the save now.
    assert [a["achievementId"] for a in save["achievements"]] == ["ach.first_step"]
    assert evaluate_achievements(save, content) == []  # nothing left to unlock
    # A 7+ day gap between recorded dates counts as a comeback.
    save2 = game_save()
    save2["dailyRecords"] = [
        {"logicalDate": "2026-11-01", "mode": "NORMAL", "items": [{"taskId": "x"}],
         "baselineRequired": 5, "baselineDone": 1, "firstSubmitAt": 1, "updatedAt": 1, "settled": True},
        {"logicalDate": "2026-11-10", "mode": "NORMAL", "items": [{"taskId": "x"}],
         "baselineRequired": 5, "baselineDone": 1, "firstSubmitAt": 1, "updatedAt": 1, "settled": True},
    ]
    ids = {a["achievement_id"] for a in evaluate_achievements(save2, content)}
    assert "ach.comeback" in ids and "ach.first_step" in ids


def test_achievements_never_granted_without_evidence(content):
    save = game_save()
    save["training"] = [{"id": "t1", "date": "2026-12-01", "session": "A",
                         "exercises": [{"exerciseId": "squat", "sets": 3, "reps": 8, "loadKg": None}],
                         "sharpPain": False, "createdAt": NOW_MS}]
    ids = {a["achievement_id"] for a in evaluate_achievements(save, content)}
    assert "ach.strength_up" not in ids  # no load recorded -> no volume PR
    assert "ach.pain_honest" not in ids
    save["training"][0]["sharpPain"] = True
    ids = {a["achievement_id"] for a in evaluate_achievements(save, content)}
    assert "ach.pain_honest" in ids


def test_achievements_pr_up_and_red_cleared(content):
    save = game_save()
    save["training"] = [
        {"id": "t1", "date": "2026-11-20", "session": "A",
         "exercises": [{"exerciseId": "squat", "sets": 3, "reps": 8, "loadKg": 40.0}],
         "sharpPain": False, "createdAt": NOW_MS},
        {"id": "t2", "date": "2026-11-27", "session": "A",
         "exercises": [{"exerciseId": "squat", "sets": 3, "reps": 8, "loadKg": 45.0}],
         "sharpPain": False, "createdAt": NOW_MS},
    ]
    ids = {a["achievement_id"] for a in evaluate_achievements(save, content)}
    assert "ach.strength_up" in ids
    # Red cleared: medical confirmation on file, erosion back below 80.
    set_erosion(save, "sleep", 79, medicalConfirmedAt=NOW_MS - 1000, redTriggeredAt=None)
    ids = {a["achievement_id"] for a in evaluate_achievements(save, content)}
    assert "ach.red_survived" in ids


def test_achievements_ten_weeks_stories_skin(content):
    save = game_save()
    save["dailyRecords"] = [
        {"logicalDate": (date(2026, 9, 23) + timedelta(days=i)).isoformat(),
         "mode": "NORMAL", "items": [{"taskId": "x"}],
         "baselineRequired": 5, "baselineDone": 1, "firstSubmitAt": 1, "updatedAt": 1, "settled": True}
        for i in range(70)
    ]
    save["stories"] = [{"id": f"s{i}", "kind": "STORY", "refId": "x", "title": "t", "body": "b", "createdAt": 1}
                       for i in range(5)]
    save["skins"] = {"unlocked": ["skin_default", "skin_night"], "equipped": "skin_night"}
    ids = {a["achievement_id"] for a in evaluate_achievements(save, content)}
    assert {"ach.ten_weeks", "ach.story_5", "ach.skin_first"} <= ids


# --- derived state ----------------------------------------------------------

def test_derive_state(content):
    save = game_save()
    set_erosion(save, "sleep", 45)
    state = derive_state(save, content, NOW)
    assert state["server_logical_date"] == "2026-12-01"
    sleep = next(z for z in state["zones"] if z["zone"] == "sleep")
    assert sleep["erosion"] == 45 and sleep["state"] == "YELLOW" and sleep["red"] is False
    assert state["level"]["level_id"] == 1 and state["level"]["status"] == "ACTIVE"
    assert state["wallet"]["stones"] == 10
    assert state["wallet"]["stones_daily_remaining"] == 40
    assert len(state["tasks_today"]) == 14
    assert all(t["done_today"] is False for t in state["tasks_today"])
    adv = next(t for t in state["tasks_today"] if t["id"] == "advanced.strength.session_a")
    assert adv["locked"] is True and adv["lock_reason"] == "level_locked"
    assert state["events_remaining_today"] == 2


def test_level_state_none_without_levels(content):
    save = make_save()
    assert level_state(save, content, TODAY) is None
    state = derive_state(save, content, NOW)
    assert state["level"] is None
