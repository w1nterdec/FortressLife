"""Migration test — Alembic up / down / up creates all Phase 0 tables."""
from pathlib import Path

import pytest
from sqlalchemy import create_engine, inspect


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
    assert {"users", "user_saves", "sync_history", "audit_logs", "alembic_version"} <= tables

    command.downgrade(cfg, "base")
    tables = set(inspect(engine).get_table_names())
    assert "users" not in tables and "user_saves" not in tables

    command.upgrade(cfg, "head")
    tables = set(inspect(engine).get_table_names())
    assert {"users", "user_saves", "sync_history", "audit_logs"} <= tables
    engine.dispose()
