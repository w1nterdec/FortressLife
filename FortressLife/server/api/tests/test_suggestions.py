"""Personalised suggestions tests — Phase 1.

Covers: personal baseline math (sleep rate + trend, training count,
zone rates), insufficient-history generic fallback (labelled, never
presented as personal), red-zone safety suggestions, the no-save
404, feedback recording, and user isolation.
"""
from conftest import admin_headers, auth_headers, make_history_save, push_save
from app.suggestions import build_suggestions, compute_baseline


# ---------- engine unit tests ----------

def test_baseline_math_sleep_rate_and_trend():
    # 14 days: sleep done on all of the first 7, none of the last 7.
    save = make_history_save(n_days=14, sleep_done_days=set(range(7)),
                             training_dates={"2026-11-18", "2026-11-25"})
    base = compute_baseline(save)
    assert base["history_days"] == 14
    assert base["personalised"] is True
    assert base["zone_rates"]["sleep"] == {"done_days": 7, "total_days": 14, "rate": 0.5}
    trend = base["sleep_trend"]
    assert trend["recent_days"] == 7 and trend["recent_done"] == 0
    assert trend["earlier_days"] == 7 and trend["earlier_done"] == 7
    assert base["training_sessions"] == 2


def test_baseline_training_counts_only_window_days():
    save = make_history_save(n_days=14, training_dates={"2026-11-01", "2026-12-01"})
    base = compute_baseline(save)
    # 2026-11-01 is outside the 14-day window; only 2026-12-01 counts.
    assert base["training_sessions"] == 1


def test_insufficient_history_falls_back_to_generic():
    save = make_history_save(n_days=3)
    result = build_suggestions(save)
    assert result["personalised"] is False
    assert result["history_days"] == 3
    assert len(result["suggestions"]) == 3
    for s in result["suggestions"]:
        assert s["source"] == "generic_fallback"
        assert s["confidence"] == "low"
        assert "3 天" in s["reason"]
        assert s["id"].startswith("generic:rule.")


def test_empty_history_falls_back_to_generic():
    save = make_history_save(n_days=0)
    result = build_suggestions(save)
    assert result["personalised"] is False
    assert result["history_days"] == 0
    assert all(s["source"] == "generic_fallback" for s in result["suggestions"])


def test_red_zone_suggestion_comes_first_and_names_the_rule():
    save = make_history_save(n_days=14, erosion={"sleep": 85})
    result = build_suggestions(save)
    assert result["personalised"] is True
    first = result["suggestions"][0]
    assert first["zone"] == "sleep"
    assert first["id"] == "personal:red:sleep"
    assert "85/100" in first["reason"]
    assert "72" in first["reason"]
    assert first["confidence"] == "high"


def test_sleep_suggestion_quotes_personal_numbers():
    save = make_history_save(n_days=14, sleep_done_days={0, 1, 2, 3},
                             training_dates={"2026-11-18", "2026-11-20", "2026-11-25"})
    result = build_suggestions(save)
    sleep = [s for s in result["suggestions"] if s["id"] == "personal:sleep:baseline"]
    assert len(sleep) == 1
    assert "4 天" in sleep[0]["reason"] and "29%" in sleep[0]["reason"]
    assert sleep[0]["source"] == "personal_baseline"
    assert sleep[0]["confidence"] == "high"


def test_no_training_suggestion_when_none_logged():
    save = make_history_save(n_days=14, training_dates=set())
    result = build_suggestions(save)
    strength = [s for s in result["suggestions"] if s["id"] == "personal:strength:training"]
    assert len(strength) == 1
    assert "一次训练都没有" in strength[0]["reason"]


def test_steady_user_gets_maintenance_not_invented_problem():
    save = make_history_save(n_days=14, sleep_done_days=set(range(14)),
                             strength_done_days=set(range(14)),
                             other_zones_done_days=set(range(14)),
                             training_dates={"2026-11-18", "2026-11-20", "2026-11-25",
                                             "2026-11-28", "2026-12-01"},
                             energy=4, stress=2)
    result = build_suggestions(save)
    assert len(result["suggestions"]) == 1
    assert result["suggestions"][0]["id"] == "personal:maintenance:steady"


def test_suggestions_capped_at_five():
    save = make_history_save(n_days=14, sleep_done_days=set(),
                             erosion={"sleep": 90, "mind": 85}, energy=2, stress=5)
    result = build_suggestions(save)
    assert len(result["suggestions"]) <= 5


def test_seven_days_is_enough_for_personalised():
    save = make_history_save(n_days=7, sleep_done_days={0, 1, 2})
    result = build_suggestions(save)
    assert result["personalised"] is True
    assert all(s["source"] == "personal_baseline" for s in result["suggestions"])
    assert result["suggestions"][0]["confidence"] in {"medium", "high"}


# ---------- endpoint tests ----------

def test_suggestions_no_save_404(client):
    h = auth_headers(client)
    r = client.get("/suggestions", headers=h)
    assert r.status_code == 404, r.text
    assert "no save" in r.json()["detail"]


def test_suggestions_personalised_end_to_end(client):
    h = auth_headers(client)
    save = make_history_save(n_days=14, sleep_done_days={0, 1, 2, 3},
                             training_dates={"2026-11-18", "2026-11-20"})
    assert push_save(client, h, save).status_code == 200
    r = client.get("/suggestions", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    assert data["personalised"] is True
    assert data["history_days"] == 14
    assert data["window_days"] == 14
    assert data["sync_count"] == 1
    assert 1 <= len(data["suggestions"]) <= 5
    sleep = [s for s in data["suggestions"] if s["zone"] == "sleep"]
    assert sleep and "4 天" in sleep[0]["reason"]


def test_suggestions_generic_fallback_end_to_end(client):
    h = auth_headers(client)
    save = make_history_save(n_days=3)
    assert push_save(client, h, save).status_code == 200
    r = client.get("/suggestions", headers=h)
    assert r.status_code == 200
    data = r.json()
    assert data["personalised"] is False
    assert all(s["source"] == "generic_fallback" for s in data["suggestions"])


def test_suggestions_requires_auth(client):
    assert client.get("/suggestions").status_code == 401


def test_feedback_recorded(client):
    h = auth_headers(client)
    save = make_history_save(n_days=14, sleep_done_days={0, 1})
    assert push_save(client, h, save).status_code == 200
    sug = client.get("/suggestions", headers=h).json()["suggestions"][0]
    r = client.post("/suggestions/feedback", headers=h, json={
        "suggestion_id": sug["id"], "zone": sug["zone"], "outcome": "acted",
        "note": "did it",
    })
    assert r.status_code == 201, r.text
    data = r.json()
    assert data["suggestion_id"] == sug["id"]
    assert data["outcome"] == "acted"
    # It shows up in the user's own export, and nowhere else.
    export = client.get("/me/export", headers=h).json()
    assert len(export["suggestion_feedback"]) == 1
    assert export["suggestion_feedback"][0]["suggestion_id"] == sug["id"]


def test_feedback_rejects_bad_outcome_and_zone(client):
    h = auth_headers(client)
    base = {"suggestion_id": "personal:sleep:baseline", "zone": "sleep"}
    assert client.post("/suggestions/feedback", headers=h,
                       json={**base, "outcome": "ignored"}).status_code == 422
    assert client.post("/suggestions/feedback", headers=h,
                       json={**base, "zone": "luck", "outcome": "acted"}).status_code == 422


def test_user_isolation(client):
    # User A has a rich save; user B has none. B must not see A's
    # suggestions, and B's feedback must not leak into A's export.
    h_a = auth_headers(client, email="a@example.com")
    h_b = auth_headers(client, email="b@example.com")
    save = make_history_save(n_days=14)
    assert push_save(client, h_a, save).status_code == 200
    assert client.get("/suggestions", headers=h_b).status_code == 404
    assert client.get("/suggestions", headers=h_a).status_code == 200
    r = client.post("/suggestions/feedback", headers=h_b, json={
        "suggestion_id": "generic:rule.sleep.duration", "zone": "sleep", "outcome": "dismissed"})
    assert r.status_code == 201
    assert client.get("/me/export", headers=h_a).json()["suggestion_feedback"] == []
    assert len(client.get("/me/export", headers=h_b).json()["suggestion_feedback"]) == 1
