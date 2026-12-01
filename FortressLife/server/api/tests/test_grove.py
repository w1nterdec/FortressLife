"""Grove tests — Backend Phase 3.

Covers: all five tree stages are reachable, health = 100 - erosion,
streak counts consecutive tended days (a gap breaks it), last_tended
is the latest tended day, and GET /game/state carries the grove.
"""
from datetime import datetime, timezone

from conftest import make_history_save, make_save, push_save, auth_headers

from app.content import load_bundle
from app.grove import derive_grove


def _tree(grove, zone):
    return next(t for t in grove["trees"] if t["zone"] == zone)


def test_grove_all_stages_reachable():
    content = load_bundle()
    now = datetime(2026, 12, 1, 12, 0, tzinfo=timezone.utc)

    # seedling: erosion 70, never tended.
    save = make_save(erosion=70)
    g = derive_grove(save, content, now)
    t = _tree(g, "sleep")
    assert t["stage"] == "seedling" and t["health"] == 30
    assert t["streak_days"] == 0 and t["last_tended"] is None

    # sapling: erosion 50, tended once (latest day only).
    save = make_history_save(n_days=14, sleep_done_days={13}, strength_done_days=set(),
                             other_zones_done_days=set(), erosion={"sleep": 50})
    g = derive_grove(save, content, now)
    t = _tree(g, "sleep")
    assert t["stage"] == "sapling" and t["streak_days"] == 1
    assert t["last_tended"] == "2026-12-01"

    # growing: erosion 30, tended 3 days in a row.
    save = make_history_save(n_days=14, sleep_done_days={11, 12, 13}, strength_done_days=set(),
                             other_zones_done_days=set(), erosion={"sleep": 30})
    assert _tree(derive_grove(save, content, now), "sleep")["stage"] == "growing"

    # flourishing: erosion 10, tended 7 days in a row.
    save = make_history_save(n_days=14, sleep_done_days=set(range(7, 14)), strength_done_days=set(),
                             other_zones_done_days=set(), erosion={"sleep": 10})
    t = _tree(derive_grove(save, content, now), "sleep")
    assert t["stage"] == "flourishing" and t["streak_days"] == 7

    # withered: erosion 85, however long the streak.
    save = make_history_save(n_days=14, sleep_done_days=set(range(14)), strength_done_days=set(),
                             other_zones_done_days=set(), erosion={"sleep": 85})
    t = _tree(derive_grove(save, content, now), "sleep")
    assert t["stage"] == "withered" and t["health"] == 15


def test_grove_streak_breaks_on_gap():
    content = load_bundle()
    now = datetime(2026, 12, 1, 12, 0, tzinfo=timezone.utc)
    # Tended days 10, 11, 13 (day 12 missing): streak is 1, not 3.
    save = make_history_save(n_days=14, sleep_done_days={10, 11, 13}, strength_done_days=set(),
                             other_zones_done_days=set(), erosion={"sleep": 30})
    t = _tree(derive_grove(save, content, now), "sleep")
    assert t["streak_days"] == 1
    assert t["stage"] == "sapling"  # erosion 30 but streak 1 -> not growing


def test_grove_six_trees_and_summary():
    content = load_bundle()
    now = datetime(2026, 12, 1, 12, 0, tzinfo=timezone.utc)
    save = make_history_save(n_days=14, sleep_done_days=set(range(7, 14)),
                             strength_done_days=set(), other_zones_done_days=set(),
                             erosion={"sleep": 10, "strength": 85})
    g = derive_grove(save, content, now)
    assert len(g["trees"]) == 6
    assert g["summary"]["flourishing"] == 1
    assert g["summary"]["withered"] == 1
    assert 0 <= g["summary"]["average_health"] <= 100


def test_game_state_includes_grove(client):
    h = auth_headers(client)
    save = make_history_save(n_days=14, sleep_done_days=set(range(7, 14)),
                             strength_done_days=set(), other_zones_done_days=set(),
                             erosion={"sleep": 10})
    assert push_save(client, h, save).status_code == 200
    state = client.get("/game/state", headers=h).json()
    grove = state["grove"]
    assert len(grove["trees"]) == 6
    sleep = next(t for t in grove["trees"] if t["zone"] == "sleep")
    assert sleep["stage"] == "flourishing" and sleep["streak_days"] == 7
    assert grove["summary"]["flourishing"] >= 1
