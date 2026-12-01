import os
import sys

os.environ["DATABASE_URL"] = "sqlite:///./test-scratch.db"
os.environ["JWT_SECRET"] = "test-secret"
# Phase 1: the admin account for /content/publish tests.
os.environ["ADMIN_EMAILS"] = "admin@example.com"

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker

from app.database import Base, get_db
from app.main import app
from app.rate_limit import reset_rate_limits


@pytest.fixture()
def client(tmp_path):
    """Fresh scratch DB per test — no shared file, no stale pooled connections."""
    reset_rate_limits()  # Phase 3: auth rate limits are per-IP; tests share one IP
    db_path = tmp_path / "test.db"
    engine = create_engine(f"sqlite:///{db_path}", connect_args={"check_same_thread": False})
    Base.metadata.create_all(bind=engine)
    TestingSession = sessionmaker(autocommit=False, autoflush=False, bind=engine)

    def override_get_db():
        db = TestingSession()
        try:
            yield db
        finally:
            db.close()

    app.dependency_overrides[get_db] = override_get_db
    with TestClient(app) as c:
        yield c
    app.dependency_overrides.clear()
    engine.dispose()


def register(client, email="dev@example.com", password="dev-password-123"):
    return client.post("/auth/register", json={"email": email, "password": password, "nickname": "Dev"})


def auth_headers(client, email="dev@example.com", password="dev-password-123"):
    tokens = register(client, email=email, password=password).json()
    return {"Authorization": f"Bearer {tokens['access_token']}"}


ZONE_IDS = ["sleep", "strength", "nutrition", "surface", "mind", "posture"]


def admin_headers(client, email="admin@example.com", password="dev-password-123"):
    """Headers for the ADMIN_EMAILS account (see conftest env)."""
    return auth_headers(client, email=email, password=password)


def make_history_save(n_days=14, sleep_done_days=None, strength_done_days=None,
                      other_zones_done_days=None,
                      training_dates=(), erosion=None, energy=4, stress=2,
                      save_id="save-history"):
    """GameSave with ``n_days`` of dailyRecords (logical dates
    2026-11-18 .. 2026-12-01, most recent last) plus training rows.

    ``sleep_done_days`` / ``strength_done_days`` /
    ``other_zones_done_days`` are sets of 0-based indices into the
    day list (0 = oldest day) on which that zone's baseline task was
    done (``other_zones`` = nutrition, surface, mind, posture).
    Defaults: sleep done on all days, strength and others done on
    none. ``training_dates`` is a set of logical date strings with a
    training session. ``erosion`` maps zone -> erosion value
    (default 10 everywhere).
    """
    from datetime import date, timedelta

    base = date(2026, 11, 18)
    dates = [(base + timedelta(days=i)).isoformat() for i in range(n_days)]
    sleep_done_days = set(range(n_days)) if sleep_done_days is None else set(sleep_done_days)
    strength_done_days = set() if strength_done_days is None else set(strength_done_days)
    other_zones_done_days = set() if other_zones_done_days is None else set(other_zones_done_days)
    erosion = erosion or {}
    save = make_save(save_id=save_id, erosion=0)
    for zone in save["zones"]:
        zone["erosion"] = erosion.get(zone["zoneId"], 10)
    records = []
    for i, day in enumerate(dates):
        items = []
        if i in sleep_done_days:
            items.append({"taskId": "baseline.sleep.lights_out", "tier": "BASELINE",
                          "zone": "sleep", "doneAt": 1_700_000_000_000, "erosionDelta": -3})
        if i in strength_done_days:
            items.append({"taskId": "baseline.strength.pushup", "tier": "BASELINE",
                          "zone": "strength", "doneAt": 1_700_000_000_000, "erosionDelta": -3})
        if i in other_zones_done_days:
            for zone in ("nutrition", "surface", "mind", "posture"):
                items.append({"taskId": f"baseline.{zone}.task", "tier": "BASELINE",
                              "zone": zone, "doneAt": 1_700_000_000_000, "erosionDelta": -3})
        records.append({
            "logicalDate": day, "mode": "NORMAL", "items": items,
            "energyScore": energy, "stressScore": stress,
            "baselineRequired": 5, "baselineDone": len(items),
            "advancedDone": 0, "stonesEarned": 3 * len(items),
            "firstSubmitAt": 1_700_000_000_000, "updatedAt": 1_700_000_000_000,
            "settled": True,
        })
    save["dailyRecords"] = records
    save["training"] = [
        {"id": f"tr-{d}", "date": d, "session": "A", "exercises": [],
         "sharpPain": False, "durationMin": 30, "createdAt": 1_700_000_000_000}
        for d in sorted(training_dates)
    ]
    return save


def push_save(client, headers, save, version=0):
    return client.post("/sync/push", headers=headers,
                       json={"version": version, "device_id": "pixel-8", "save": save})


def make_save(save_id="save-1", last_saved_at=1_700_000_000_000, erosion=0):
    """Minimal GameSave with the real top-level shape (see
    FortressLife/04_Docs/FortressLife_GameModels.kt). No game data is
    invented beyond what the shape requires."""
    return {
        "schemaVersion": 1,
        "saveId": save_id,
        "createdAt": 1_700_000_000_000,
        "lastSavedAt": last_saved_at,
        "profile": {"nickname": "test", "startedAt": 1_700_000_000_000, "onboardingDone": True},
        "clock": {"maxWallSeen": 1_700_000_000_000, "lastWall": 1_700_000_000_000,
                  "lastElapsedRealtime": 0, "lastZoneOffsetSec": 0, "tamperCount": 0, "frozen": False},
        "zones": [{"zoneId": z, "erosion": erosion, "fractionCarry": 0} for z in ZONE_IDS],
        "wallet": {"stones": 10},
        "levels": {},
        "dailyRecords": [],
        "events": [],
        "achievements": [],
        "training": [],
        "reports": [],
        "emergency": {},
        "skins": {},
        "stories": [],
        "photos": [],
        "settings": {},
        "audit": [],
        "appliedOps": [],
    }
