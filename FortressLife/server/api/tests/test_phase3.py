"""Phase 3 integration tests: /me/backup, backup.sh/restore.sh
round-trip on the SQLite fallback, auth rate limiting, level-up
notification decision.
"""
import json
import subprocess
import tarfile
from datetime import datetime, timezone
from pathlib import Path

from conftest import auth_headers, make_save, push_save, register

from app.config import settings
from app.notifications import decide_due


def test_me_backup_includes_notifications(client):
    h = auth_headers(client)
    save = make_save()
    assert push_save(client, h, save).status_code == 200
    token = "fcm-token-abcdef-1234567890"
    assert client.post("/notifications/register-device", headers=h,
                       json={"device_token": token, "platform": "android"}).status_code == 201
    assert client.patch("/notifications/settings", headers=h,
                        json={"disabled_types": ["reminder"]}).status_code == 200
    r = client.get("/me/backup", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    assert data["save"] is not None
    backup = data["backup"]
    assert backup["kind"] == "fortresslife-user-backup"
    assert len(backup["notification_devices"]) == 1
    assert backup["notification_devices"][0]["token_last4"] == "7890"
    assert token not in r.text  # full token never leaves the server
    assert backup["notification_settings"]["disabled_types"] == ["reminder"]
    assert isinstance(backup["notification_outbox"], list)


def test_backup_and_restore_scripts_round_trip(tmp_path, monkeypatch):
    """backup.sh -> tar.gz -> restore.sh -> same users + content rows."""
    server_root = Path(__file__).resolve().parents[2]  # FortressLife/server/
    db_path = tmp_path / "fortress.db"
    db_url = f"sqlite:///{db_path}"
    monkeypatch.setenv("DATABASE_URL", db_url)

    # Build a scratch DB with real rows via the app's own models.
    from sqlalchemy import create_engine
    from sqlalchemy.orm import sessionmaker

    from app.content_store import ensure_v1_seeded, ensure_v2_published
    from app.database import Base
    from app.models import ContentVersion, User

    engine = create_engine(db_url, connect_args={"check_same_thread": False})
    Base.metadata.create_all(bind=engine)
    Session = sessionmaker(bind=engine)
    db = Session()
    db.add(User(email="backup@example.com", password_hash="x"))
    db.commit()
    ensure_v1_seeded(db)
    ensure_v2_published(db)
    assert db.query(User).count() == 1
    assert db.query(ContentVersion).count() == 2
    db.close()
    engine.dispose()

    backup_dir = tmp_path / "backups"
    env = {"PATH": "/usr/bin:/bin", "BACKUP_DIR": str(backup_dir),
           "DATABASE_URL": db_url, "HOME": str(tmp_path)}
    r = subprocess.run(["bash", "infra/backup.sh"], cwd=str(server_root),
                       env=env, capture_output=True, text=True, timeout=120)
    assert r.returncode == 0, r.stderr
    archives = list(backup_dir.glob("fortresslife-backup-*.tar.gz"))
    assert len(archives) == 1
    with tarfile.open(archives[0]) as tf:
        names = tf.getnames()
    assert any(n.endswith("fortress.db") for n in names)
    assert any(n.endswith("manifest.json") for n in names)
    assert any("content.json" in n for n in names)

    # Wipe the DB file, restore from the archive, verify the rows.
    db_path.unlink()
    r = subprocess.run(["bash", "infra/restore.sh", str(archives[0])],
                       cwd=str(server_root), env=env, capture_output=True,
                       text=True, timeout=120)
    assert r.returncode == 0, r.stderr
    assert db_path.exists()
    engine = create_engine(db_url, connect_args={"check_same_thread": False})
    Session = sessionmaker(bind=engine)
    db = Session()
    assert db.query(User).count() == 1
    assert db.query(ContentVersion).count() == 2
    db.close()
    engine.dispose()


def test_login_rate_limit(client, monkeypatch):
    register(client)  # dev@example.com / dev-password-123
    monkeypatch.setattr(settings, "rate_limit_login_per_hour", 2)
    payload = {"email": "dev@example.com", "password": "dev-password-123"}
    assert client.post("/auth/login", json=payload).status_code == 200
    assert client.post("/auth/login", json=payload).status_code == 200
    r = client.post("/auth/login", json=payload)
    assert r.status_code == 429, r.text
    assert "Retry-After" in r.headers
    assert r.json()["detail"]["error"] == "rate_limited"


def test_level_up_decision():
    now = datetime(2026, 12, 1, 12, 0, tzinfo=timezone.utc)
    save = make_save()
    save["levels"] = {
        "currentLevelId": 1,
        "levels": [{"levelId": 1, "status": "PASSED",
                    "passedAt": int(now.timestamp() * 1000) - 3_600_000,
                    "startDate": "2026-11-18", "endDate": "2026-12-01", "cycles": []}],
    }
    due = decide_due(save, {"tasks": []},
                     {"enabled": True, "timezone": "Asia/Shanghai", "disabled_types": []},
                     now, 0, set())
    assert any(d["type"] == "level_up" for d in due)

    # Passed more than 24h ago: no congratulation.
    save["levels"]["levels"][0]["passedAt"] = int(now.timestamp() * 1000) - 25 * 3_600_000
    assert all(d["type"] != "level_up" for d in
               decide_due(save, {"tasks": []},
                          {"enabled": True, "timezone": "Asia/Shanghai", "disabled_types": []},
                          now, 0, set()))
