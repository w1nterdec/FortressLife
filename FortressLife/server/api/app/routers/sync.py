"""Cloud sync — Backend Phase 0.

The Android app's GameSave is one opaque JSON document per user.
The server stores the latest document versioned and hands it back
verbatim. It never interprets, normalises or "fixes" game data.

Conflict rule (documented, enforced here):
- Every user has a server-side integer ``version``. No save yet
  means version 0. The first accepted push must carry
  ``version == 0`` and becomes version 1; each accepted push after
  that must carry ``version == current server version`` and becomes
  version + 1.
- A push whose ``version`` is behind the server version is a stale
  write: it is rejected with 409 and the response body carries the
  current server copy (version + save) so the client can rebase and
  retry. The rejected attempt is recorded in sync_history.
- A push whose ``version`` is ahead of the server version is also
  rejected with 409 — the client is on a fork the server has never
  seen, and silently overwriting the server copy would lose data.

This is last-write-wins *by version*, not by wall clock: a client
whose clock is wrong (the app's own ClockState exists precisely
because device clocks get tampered with) cannot win a conflict by
lying about its time.
"""
import json
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy.orm import Session

from ..config import settings
from ..database import get_db
from ..deps import get_current_user, scoped_query
from ..game_save import validate_game_save
from ..models import AuditLog, SyncHistory, User, UserSave
from ..schemas import SyncPullResponse, SyncPushRequest, SyncPushResponse, SyncStatusResponse

router = APIRouter(prefix="/sync", tags=["sync"])


def _record_history(db: Session, user_id: str, version: int, base_version: int, device_id: str | None, result: str, size_bytes: int) -> None:
    db.add(SyncHistory(
        user_id=user_id, version=version, base_version=base_version,
        device_id=device_id, result=result, size_bytes=size_bytes,
    ))


def _audit(db: Session, user_id: str, action: str, result: str) -> None:
    db.add(AuditLog(user_id=user_id, actor=f"user:{user_id}", action=action, result=result))


def _iso(dt: datetime | None) -> str | None:
    return dt.isoformat() if dt else None


@router.get("/status", response_model=SyncStatusResponse)
def sync_status(current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    save = scoped_query(db, UserSave, current_user.id).first()
    if save is None:
        return SyncStatusResponse(has_save=False, version=0, device_id=None, save_id=None,
                                  schema_version=None, client_updated_at=None, updated_at=None, size_bytes=0)
    return SyncStatusResponse(has_save=True, version=save.version, device_id=save.device_id,
                              save_id=save.save_id, schema_version=save.schema_version,
                              client_updated_at=save.client_updated_at, updated_at=_iso(save.updated_at),
                              size_bytes=save.size_bytes)


@router.get("/pull", response_model=SyncPullResponse)
def sync_pull(current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    save = scoped_query(db, UserSave, current_user.id).first()
    if save is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="no save on server yet")
    return SyncPullResponse(version=save.version, device_id=save.device_id, save_id=save.save_id,
                            schema_version=save.schema_version, client_updated_at=save.client_updated_at,
                            updated_at=_iso(save.updated_at), size_bytes=save.size_bytes,
                            save=json.loads(save.save_json))


@router.post("/push", response_model=SyncPushResponse, status_code=status.HTTP_200_OK)
def sync_push(payload: SyncPushRequest, current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    # 1. Validate shape BEFORE any version check: a malformed document
    #    must never overwrite a good save, even a stale one.
    game_save = validate_game_save(payload.save)
    raw = json.dumps(game_save, ensure_ascii=False, separators=(",", ":"))
    size_bytes = len(raw.encode("utf-8"))
    if size_bytes > settings.max_save_bytes:
        raise HTTPException(status_code=status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
                            detail=f"save exceeds {settings.max_save_bytes} bytes")

    existing = scoped_query(db, UserSave, current_user.id).first()
    server_version = existing.version if existing else 0

    # 2. Version check — the conflict rule.
    if payload.version != server_version:
        _record_history(db, current_user.id, server_version, payload.version, payload.device_id, "stale_rejected", size_bytes)
        _audit(db, current_user.id, "sync.push", "stale_rejected")
        db.commit()
        # 409 carries the server copy so the client can rebase.
        server_save = json.loads(existing.save_json) if existing else None
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail={
                "error": "stale_version",
                "message": f"client based its write on version {payload.version}, server is at {server_version}",
                "server_version": server_version,
                "server_save": server_save,
            },
        )

    # 3. Accept: store verbatim, bump the version.
    new_version = server_version + 1
    now = datetime.now(timezone.utc)
    if existing is None:
        existing = UserSave(user_id=current_user.id)
        db.add(existing)
    existing.version = new_version
    existing.device_id = payload.device_id
    existing.save_id = game_save.get("saveId")
    existing.schema_version = game_save.get("schemaVersion")
    existing.save_json = raw
    existing.size_bytes = size_bytes
    existing.client_updated_at = payload.client_updated_at
    existing.updated_at = now
    _record_history(db, current_user.id, new_version, payload.version, payload.device_id, "accepted", size_bytes)
    _audit(db, current_user.id, "sync.push", "ok")
    db.commit()
    db.refresh(existing)
    return SyncPushResponse(version=existing.version, save_id=existing.save_id,
                            schema_version=existing.schema_version,
                            updated_at=_iso(existing.updated_at), size_bytes=existing.size_bytes)
