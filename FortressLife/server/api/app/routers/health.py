"""Health — Backend Phase 0, extended in Phase 3.

/health reports real dependency checks, not just "ok": database
(a SELECT 1) and redis (PING). The API is "ok" only when both answer;
Redis down is "degraded" (sync does not need Redis in Phase 0) and a
dead database is "error".

Phase 3 adds two more checks: the latest published content version
and the last machine backup (newest archive in BACKUP_DIR, "never"
when none exists — backups are the owner's job, see README).
"""
import json
from pathlib import Path

from fastapi import APIRouter, Depends
from sqlalchemy import text
from sqlalchemy.orm import Session

from ..config import settings
from ..content_store import latest_published
from ..database import get_db

router = APIRouter(tags=["health"])


def _check_db(db: Session) -> dict:
    try:
        db.execute(text("SELECT 1"))
        return {"status": "ok"}
    except Exception as exc:  # noqa: BLE001 — health must report, not raise
        return {"status": "error", "detail": str(exc)[:200]}


def _check_redis() -> dict:
    try:
        import redis

        client = redis.Redis.from_url(settings.redis_url, socket_connect_timeout=2)
        if client.ping():
            return {"status": "ok"}
        return {"status": "error", "detail": "ping returned false"}
    except Exception as exc:  # noqa: BLE001 — health must report, not raise
        return {"status": "unavailable", "detail": str(exc)[:200]}


def _check_content(db: Session) -> dict:
    try:
        row = latest_published(db)
        if row is None:
            return {"status": "error", "detail": "no published content"}
        return {"status": "ok", "version": row.version, "sha256": row.sha256[:12]}
    except Exception as exc:  # noqa: BLE001 — health must report, not raise
        return {"status": "error", "detail": str(exc)[:200]}


def _check_backup() -> dict:
    """Newest fortresslife-backup-*.tar.gz in BACKUP_DIR, or "never"."""
    try:
        backup_dir = Path(settings.backup_dir)
        if not backup_dir.exists():
            return {"status": "never", "detail": "no backups directory"}
        archives = sorted(backup_dir.glob("fortresslife-backup-*.tar.gz"))
        if not archives:
            return {"status": "never", "detail": "no backup archive yet"}
        newest = archives[-1]
        import datetime

        age_hours = (datetime.datetime.now(datetime.timezone.utc).timestamp()
                     - newest.stat().st_mtime) / 3600
        return {"status": "ok" if age_hours <= 24 * 7 else "stale",
                "archive": newest.name, "age_hours": round(age_hours, 1)}
    except Exception as exc:  # noqa: BLE001 — health must report, not raise
        return {"status": "error", "detail": str(exc)[:200]}


@router.get("/health")
def health(db: Session = Depends(get_db)):
    db_check = _check_db(db)
    redis_check = _check_redis()
    content_check = _check_content(db)
    backup_check = _check_backup()
    status = "ok" if db_check["status"] == "ok" and redis_check["status"] == "ok" else "degraded"
    if db_check["status"] != "ok":
        status = "error"
    return {
        "status": status,
        "service": "fortresslife-sync-api",
        "version": "0.4.0",
        "phase": 3,
        "checks": {"database": db_check, "redis": redis_check,
                   "content": content_check, "backup": backup_check},
    }
