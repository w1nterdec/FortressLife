import os
import sys

os.environ["DATABASE_URL"] = "sqlite:///./test-scratch.db"
os.environ["JWT_SECRET"] = "test-secret"

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker

from app.database import Base, get_db
from app.main import app


@pytest.fixture()
def client(tmp_path):
    """Fresh scratch DB per test — no shared file, no stale pooled connections."""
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
