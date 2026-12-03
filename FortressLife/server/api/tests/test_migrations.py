"""Migration test — Alembic up / down / up creates all Phase 0 + Phase 1 tables,
and the Phase 1 migration seeds the bundled content v1 verbatim."""
import hashlib
from pathlib import Path

import pytest
from sqlalchemy import create_engine, inspect, text


@pytest.fixture()
def alembic_cfg(tmp_path, monkeypatch):
    db_path = tmp_path / "mig.db"
    monkeypatch.setenv("DATABASE_URL", f"sqlite:///{db_path}")
    from alembic.config import Config

    cfg = Config(str(Path(__file__).resolve().parents[1] / "alembic.ini"))
    cfg.set_main_option("sqlalchemy.url", f"sqlite:///{db_path}")
    return cfg, str(db_path)


def test_migrations_up_down_up(alembic_cfg):
    cfg, db_path = alembic_cfg
    from alembic import command

    command.upgrade(cfg, "head")
    engine = create_engine(f"sqlite:///{db_path}")
    tables = set(inspect(engine).get_table_names())
    assert {"users", "user_saves", "sync_history", "audit_logs",
            "content_versions", "suggestion_feedback", "game_events",
            "notification_devices", "notification_settings",
            "notification_outbox", "alembic_version"} <= tables

    # Phase 1 migration seeds the bundled v1 verbatim.
    bundled = Path(__file__).resolve().parents[1] / "content" / "content.json"
    raw = bundled.read_bytes()
    with engine.connect() as conn:
        row = conn.execute(
            text("SELECT version, sha256, size_bytes, published FROM content_versions")
        ).fetchone()
    assert row is not None
    assert row[0] == 1
    assert row[1] == hashlib.sha256(raw).hexdigest()
    assert row[2] == len(raw)
    assert row[3] in (1, True)

    # Phase 3 migration seeds the published v2 bundle verbatim.
    bundled_v2 = Path(__file__).resolve().parents[1] / "content" / "content_v2.json"
    with engine.connect() as conn:
        row = conn.execute(
            text("SELECT version, size_bytes, published FROM content_versions WHERE version = 2")
        ).fetchone()
    assert row is not None
    assert row[0] == 2
    assert row[1] == len(bundled_v2.read_bytes())
    assert row[2] in (1, True)

    command.downgrade(cfg, "base")
    tables = set(inspect(engine).get_table_names())
    assert "users" not in tables and "user_saves" not in tables
    assert "content_versions" not in tables and "suggestion_feedback" not in tables
    assert "game_events" not in tables
    assert "notification_devices" not in tables and "notification_outbox" not in tables

    command.upgrade(cfg, "head")
    tables = set(inspect(engine).get_table_names())
    assert {"users", "user_saves", "sync_history", "audit_logs",
            "content_versions", "suggestion_feedback", "game_events",
            "notification_devices", "notification_settings",
            "notification_outbox"} <= tables
    engine.dispose()
