"""Notification tests — Backend Phase 3.

Covers (pure scheduler, no provider key needed):
- quiet hours block everything (23:00-07:00 Asia/Shanghai);
- max 2 per user per day, per-type dedup within a day;
- red-zone warning fires when a zone is >= 80;
- comeback fires after 7 days of silence, never with no history;
- evening reminder fires after 18:00 local with unfinished baseline;
- opt-out per type is respected; disabling notifications kills all;
- device registration stores only a token hash + last 4;
- settings PATCH validation; outbox lists what was queued/sent.
"""
from datetime import datetime, timezone

from conftest import auth_headers, make_history_save, make_save, push_save

from app.notifications import decide_due


def _settings(**over):
    s = {"enabled": True, "timezone": "Asia/Shanghai", "disabled_types": []}
    s.update(over)
    return s


def _noon_utc():
    # 2026-12-01 12:00 UTC = 20:00 Asia/Shanghai (evening, not quiet).
    return datetime(2026, 12, 1, 12, 0, tzinfo=timezone.utc)


def test_quiet_hours_block_all():
    save = make_save(erosion=85)  # red zone AND would otherwise remind
    # 2026-12-01 16:00 UTC = 2026-12-02 00:00 Shanghai (quiet).
    now = datetime(2026, 12, 1, 16, 0, tzinfo=timezone.utc)
    assert decide_due(save, {"tasks": []}, _settings(), now, 0, set()) == []
    # 2026-12-01 22:00 UTC = 06:00 Shanghai (still quiet).
    now = datetime(2026, 12, 1, 22, 0, tzinfo=timezone.utc)
    assert decide_due(save, {"tasks": []}, _settings(), now, 0, set()) == []


def test_red_zone_and_max_two_per_day():
    save = make_save(erosion=85)
    due = decide_due(save, {"tasks": []}, _settings(), _noon_utc(), 0, set())
    assert [d["type"] for d in due] == ["red_zone"]
    # One already sent today: only one slot left, red zone still wins.
    due = decide_due(save, {"tasks": []}, _settings(), _noon_utc(), 1, {"reminder"})
    assert [d["type"] for d in due] == ["red_zone"]
    # Two already sent: nothing more today.
    assert decide_due(save, {"tasks": []}, _settings(), _noon_utc(), 2, set()) == []
    # Same type already sent today: no duplicate red-zone nag.
    assert decide_due(save, {"tasks": []}, _settings(), _noon_utc(), 0, {"red_zone"}) == []


def test_comeback_after_seven_days_silence():
    # Last record 2026-11-18; "today" is 2026-12-01 -> 13 days of silence.
    save = make_history_save(n_days=1, sleep_done_days={0}, strength_done_days=set(),
                             other_zones_done_days=set())
    due = decide_due(save, {"tasks": []}, _settings(), _noon_utc(), 0, set())
    assert any(d["type"] == "comeback" for d in due)
    # No history at all: no comeback (never invent a relationship).
    save = make_save()
    assert all(d["type"] != "comeback" for d in
               decide_due(save, {"tasks": []}, _settings(), _noon_utc(), 0, set()))


def test_evening_reminder_only_after_18_and_only_when_unfinished():
    from app.content import load_bundle
    content = load_bundle()
    # Morning in Shanghai (2026-12-01 02:00 UTC = 10:00 CST): no reminder.
    save = make_history_save(n_days=14, sleep_done_days=set(), strength_done_days=set(),
                             other_zones_done_days=set())
    morning = datetime(2026, 12, 1, 2, 0, tzinfo=timezone.utc)
    assert all(d["type"] != "reminder" for d in
               decide_due(save, content, _settings(), morning, 0, set()))
    # Evening, nothing done today: reminder fires.
    due = decide_due(save, content, _settings(), _noon_utc(), 0, set())
    assert any(d["type"] == "reminder" for d in due)
    # Evening, everything done today: no reminder. (Rewrite the last
    # day's items to the real BASELINE ids from the content bundle —
    # the conftest helper uses placeholder ids for non-sleep zones.)
    save = make_history_save(n_days=14, sleep_done_days={13}, strength_done_days={13},
                             other_zones_done_days={13})
    baseline = {t["zone"]: t["id"] for t in content["tasks"] if t["tier"] == "BASELINE"}
    for record in save["dailyRecords"]:
        if record["logicalDate"] == "2026-12-01":
            record["items"] = [
                {"taskId": baseline[zone], "tier": "BASELINE", "zone": zone,
                 "doneAt": 1_700_000_000_000, "erosionDelta": -3}
                for zone in baseline
            ]
    assert all(d["type"] != "reminder" for d in
               decide_due(save, content, _settings(), _noon_utc(), 0, set()))


def test_opt_out_respected():
    save = make_save(erosion=85)
    due = decide_due(save, {"tasks": []}, _settings(disabled_types=["red_zone"]), _noon_utc(), 0, set())
    assert all(d["type"] != "red_zone" for d in due)
    assert decide_due(save, {"tasks": []}, _settings(enabled=False), _noon_utc(), 0, set()) == []


def test_notification_copy_is_gentle():
    save = make_save(erosion=85)
    due = decide_due(save, {"tasks": []}, _settings(), _noon_utc(), 0, set())
    body = due[0]["body"]
    for shaming in ("失败", "你又", "惩罚", "扣"):
        assert shaming not in body


def test_register_device_stores_hash_only(client):
    h = auth_headers(client)
    token = "fcm-token-abcdef-1234567890"
    r = client.post("/notifications/register-device", headers=h,
                    json={"device_token": token, "platform": "android"})
    assert r.status_code == 201, r.text
    data = r.json()
    assert data["token_last4"] == "7890"
    assert token not in r.text
    # Re-registering the same token updates, not duplicates.
    r2 = client.post("/notifications/register-device", headers=h,
                     json={"device_token": token, "platform": "android"})
    assert r2.status_code == 201
    assert r2.json()["id"] == data["id"]
    # Bad platform rejected.
    assert client.post("/notifications/register-device", headers=h,
                       json={"device_token": token, "platform": "watch"}).status_code == 422


def test_settings_get_patch_and_outbox(client):
    h = auth_headers(client)
    r = client.get("/notifications/settings", headers=h)
    assert r.status_code == 200
    assert r.json()["enabled"] is True
    assert r.json()["timezone"] == "Asia/Shanghai"
    assert r.json()["max_per_day"] == 2

    r = client.patch("/notifications/settings", headers=h,
                     json={"disabled_types": ["reminder"], "timezone": "UTC"})
    assert r.status_code == 200, r.text
    assert r.json()["disabled_types"] == ["reminder"]
    assert r.json()["timezone"] == "UTC"

    r = client.patch("/notifications/settings", headers=h,
                     json={"disabled_types": ["nope"]})
    assert r.status_code == 422

    # Outbox starts empty; run-due with a red zone queues (or reports
    # quiet hours — either way the response is honest about it).
    save = make_save(erosion=85)
    assert push_save(client, h, save).status_code == 200
    r = client.post("/notifications/run-due", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    if data["skipped_quiet_hours"]:
        assert data["queued"] == 0
    else:
        assert data["queued"] == 1
        assert data["decisions"][0]["type"] == "red_zone"
    outbox = client.get("/notifications/outbox", headers=h).json()
    assert outbox["count"] == data["queued"]
    if data["queued"]:
        assert outbox["notifications"][0]["status"] == "sent"


def test_run_due_without_save(client):
    h = auth_headers(client)
    r = client.post("/notifications/run-due", headers=h)
    assert r.status_code == 200
    assert r.json()["queued"] == 0
