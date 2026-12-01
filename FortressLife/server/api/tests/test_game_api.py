"""Game engine endpoint tests — Backend Phase 2.

End-to-end through the real API (TestClient + scratch SQLite DB):
register -> push a GameSave -> complete a task -> resolve an event
-> settle a day -> state / ledger / export. "Today" is the real
server logical date, so level windows are anchored to it.
"""
from datetime import date, datetime, timedelta, timezone

from app.game_engine import server_logical_date
from tests.conftest import auth_headers, make_save, push_save, register

TODAY = server_logical_date(datetime.now(timezone.utc))
TODAY_STR = TODAY.isoformat()
YESTERDAY = TODAY - timedelta(days=1)


def game_save_with_levels():
    """make_save + a LevelState whose level-1 window covers today
    (started 5 days ago, ends 8 days from now)."""
    save = make_save()
    start = TODAY - timedelta(days=5)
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
    for z in save["zones"]:
        z["erosion"] = 10
    return save


def setup_user(client):
    headers = auth_headers(client)
    save = game_save_with_levels()
    resp = push_save(client, headers, save, version=0)
    assert resp.status_code == 200, resp.text
    assert resp.json()["version"] == 1
    return headers


def test_game_requires_save(client):
    headers = auth_headers(client)
    assert client.get("/game/state", headers=headers).status_code == 404
    assert client.post("/game/task/complete", headers=headers,
                       json={"task_id": "baseline.sleep.lights_out"}).status_code == 404
    assert client.post("/game/event/resolve", headers=headers,
                       json={"event_id": "event.exam_night", "option_id": "sleep"}).status_code == 404
    assert client.post("/game/daily/settle", headers=headers, json={}).status_code == 404
    # Ledger of a user with no save is empty, not an error.
    assert client.get("/game/ledger", headers=headers).json()["events"] == []


def test_game_requires_auth(client):
    assert client.get("/game/state").status_code == 401
    assert client.post("/game/task/complete",
                       json={"task_id": "baseline.sleep.lights_out"}).status_code == 401


def test_task_complete_flow(client):
    headers = setup_user(client)
    resp = client.post("/game/task/complete", headers=headers,
                       json={"task_id": "baseline.sleep.lights_out"})
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["version"] == 2  # save version bumped 1 -> 2
    assert body["erosion"]["before"] == 10 and body["erosion"]["after"] == 7
    assert body["stones_awarded"] == 3
    assert body["wallet"]["stones"] == 13
    assert body["newly_unlocked_achievements"][0]["achievement_id"] == "ach.first_step"
    assert body["explanation"]  # human-readable why

    # The save on the server now contains the check-in.
    pulled = client.get("/sync/pull", headers=headers).json()
    assert pulled["version"] == 2
    rec = next(r for r in pulled["save"]["dailyRecords"] if r["logicalDate"] == TODAY_STR)
    assert rec["items"][0]["taskId"] == "baseline.sleep.lights_out"

    # Double completion is rejected, version unchanged.
    resp = client.post("/game/task/complete", headers=headers,
                       json={"task_id": "baseline.sleep.lights_out"})
    assert resp.status_code == 409
    assert resp.json()["detail"]["error"] == "already_completed"
    assert client.get("/sync/status", headers=headers).json()["version"] == 2

    # Unknown task -> 404; wrong day -> 422.
    assert client.post("/game/task/complete", headers=headers,
                       json={"task_id": "baseline.nope"}).status_code == 404
    resp = client.post("/game/task/complete", headers=headers,
                       json={"task_id": "baseline.strength.move",
                             "logical_date": YESTERDAY.isoformat()})
    assert resp.status_code == 422


def test_event_resolve_flow_and_gap(client):
    headers = setup_user(client)
    resp = client.post("/game/event/resolve", headers=headers,
                       json={"event_id": "event.exam_night", "option_id": "sleep"})
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["version"] == 2
    sleep = next(c for c in body["changes"] if c["zone"] == "sleep")
    assert sleep["before"] == 10 and sleep["after"] == 8
    # Same event again: minGapDays 3 -> 409.
    resp = client.post("/game/event/resolve", headers=headers,
                       json={"event_id": "event.exam_night", "option_id": "one_hour"})
    assert resp.status_code == 409
    assert resp.json()["detail"]["error"] == "event_gap"
    # Unknown option -> 404.
    assert client.post("/game/event/resolve", headers=headers,
                       json={"event_id": "event.exam_night", "option_id": "nope"}).status_code == 404


def test_daily_settle_flow_and_idempotency(client):
    headers = setup_user(client)
    # Complete one task first, then settle: done zone not charged.
    client.post("/game/task/complete", headers=headers,
                json={"task_id": "baseline.sleep.lights_out"})
    resp = client.post("/game/daily/settle", headers=headers, json={})
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["already_settled"] is False
    by_zone = {c["zone"]: c for c in body["changes"]}
    assert by_zone["sleep"]["after"] == 7 and by_zone["sleep"]["missed"] is False
    assert by_zone["strength"]["after"] == 13 and by_zone["strength"]["missed"] is True
    version_after_settle = body["version"]

    # Repeat settle: same result, no version bump, no double charge.
    resp = client.post("/game/daily/settle", headers=headers, json={})
    assert resp.status_code == 200
    assert resp.json()["already_settled"] is True
    assert resp.json()["version"] == version_after_settle
    pulled = client.get("/sync/pull", headers=headers).json()
    assert pulled["save"]["zones"][0]["erosion"] == 7  # sleep zone

    # Settling a future date is rejected.
    resp = client.post("/game/daily/settle", headers=headers,
                       json={"logical_date": (TODAY + timedelta(days=1)).isoformat()})
    assert resp.status_code == 422


def test_game_state_and_ledger(client):
    headers = setup_user(client)
    state = client.get("/game/state", headers=headers).json()
    assert state["version"] == 1
    assert state["server_logical_date"] == TODAY_STR
    assert state["level"]["level_id"] == 1
    assert state["level"]["status"] == "ACTIVE"
    assert len(state["tasks_today"]) == 18  # Phase 3: v2 has 18 tasks
    assert state["wallet"]["stones"] == 10

    client.post("/game/task/complete", headers=headers,
                json={"task_id": "baseline.sleep.lights_out"})
    client.post("/game/event/resolve", headers=headers,
                json={"event_id": "event.exam_night", "option_id": "sleep"})
    client.post("/game/daily/settle", headers=headers, json={})

    state = client.get("/game/state", headers=headers).json()
    sleep_task = next(t for t in state["tasks_today"] if t["id"] == "baseline.sleep.lights_out")
    assert sleep_task["done_today"] is True
    assert state["achievements_unlocked"][0]["achievement_id"] == "ach.first_step"

    ledger = client.get("/game/ledger", headers=headers).json()
    assert ledger["count"] == 3
    assert [e["type"] for e in ledger["events"]] == [
        "daily_settle", "event_resolve", "task_complete"]  # newest first
    assert ledger["total_stones_earned"] == 3
    task_event = next(e for e in ledger["events"] if e["type"] == "task_complete")
    assert task_event["stones_delta"] == 3
    assert task_event["result"]["erosion"]["after"] == 7


def test_game_stale_base_version_409(client):
    headers = setup_user(client)
    resp = client.post("/game/task/complete", headers=headers,
                       json={"task_id": "baseline.sleep.lights_out", "base_version": 99})
    assert resp.status_code == 409
    assert resp.json()["detail"]["error"] == "stale_version"
    assert resp.json()["detail"]["server_version"] == 1
    # Correct base version works.
    resp = client.post("/game/task/complete", headers=headers,
                       json={"task_id": "baseline.sleep.lights_out", "base_version": 1})
    assert resp.status_code == 200
    assert resp.json()["version"] == 2


def test_game_user_isolation(client):
    headers = setup_user(client)
    other = auth_headers(client, email="other@example.com")
    assert client.get("/game/state", headers=other).status_code == 404
    assert client.get("/game/ledger", headers=other).json()["events"] == []
    # Other user cannot spend our version.
    resp = client.post("/game/task/complete", headers=other,
                       json={"task_id": "baseline.sleep.lights_out"})
    assert resp.status_code == 404
    # Our state is untouched.
    assert client.get("/game/state", headers=headers).json()["version"] == 1


def test_game_red_lock_flow(client):
    headers = setup_user(client)
    # Push a save with an unacknowledged red sleep zone (version 2).
    save = game_save_with_levels()
    for z in save["zones"]:
        if z["zoneId"] == "sleep":
            z["erosion"] = 85
            z["redTriggeredAt"] = 1_700_000_000_000
            z["redAckAt"] = None
    assert push_save(client, headers, save, version=1).status_code == 200
    resp = client.post("/game/task/complete", headers=headers,
                       json={"task_id": "baseline.strength.move"})
    assert resp.status_code == 409
    assert resp.json()["detail"]["error"] == "tasks_locked"
    state = client.get("/game/state", headers=headers).json()
    assert state["tasks_locked"] is True
    sleep = next(z for z in state["zones"] if z["zone"] == "sleep")
    assert sleep["red"] is True and sleep["red_clear_status"] == "need_medical"


def test_game_export_and_delete_include_ledger(client):
    headers = setup_user(client)
    client.post("/game/task/complete", headers=headers,
                json={"task_id": "baseline.sleep.lights_out"})
    export = client.get("/me/export", headers=headers).json()
    assert len(export["game_events"]) == 1
    assert export["game_events"][0]["type"] == "task_complete"
    del_headers = auth_headers(client, email="del@example.com")
    resp = client.request("DELETE", "/me", headers=del_headers, json={"confirm": "del@example.com"})
    assert resp.status_code == 200
