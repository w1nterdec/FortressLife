"""Server-authoritative game engine endpoints — Backend Phase 2.

- POST /game/task/complete — complete one task (server validates,
  applies erosion + stones, bumps the save version).
- POST /game/event/resolve — resolve one scenario event choice.
- POST /game/daily/settle — daily erosion settlement (idempotent
  per logical date: a repeat replays the stored ledger result).
- GET /game/state — derived game state (read-only, computed from
  the latest save; nothing here writes).
- GET /game/ledger — the stone / erosion audit trail.

All endpoints are JWT-authenticated and scoped by user_id. All
mutating actions write the GameSave through the same versioned
write path as /sync/push (version +1, optimistic concurrency on
the server version, stale write -> 409 with the server copy), and
record one row in ``game_events`` with the full result payload.

Server time is authoritative: the logical date is computed from
the server clock (UTC, 04:00 cut). Device-reported times are
recorded but never trusted for progression.
"""
import copy
import json
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy import update
from sqlalchemy.orm import Session

from ..config import settings
from ..database import get_db
from ..deps import get_current_user, scoped_query
from ..content_store import latest_published
from ..game_engine import (
    GameRuleError,
    complete_task,
    derive_state,
    resolve_event,
    server_logical_date,
    settle_day,
)
from ..game_save import validate_game_save
from ..models import AuditLog, GameEvent, User, UserSave
from ..schemas import (
    DailySettleRequest,
    EventResolveRequest,
    TaskCompleteRequest,
)

router = APIRouter(prefix="/game", tags=["game"])


def _load_save(db: Session, user_id: str) -> UserSave:
    save = scoped_query(db, UserSave, user_id).first()
    if save is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="no save on server yet — sync a GameSave first; the engine works on your latest save",
        )
    return save


def _load_content(db: Session) -> dict:
    row = latest_published(db)
    if row is None:
        raise HTTPException(status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
                            detail="no published content available")
    return json.loads(row.bundle_json), row.version


def _stale_409(server_version: int, server_save: dict | None):
    raise HTTPException(
        status_code=status.HTTP_409_CONFLICT,
        detail={
            "error": "stale_version",
            "message": f"client based its write on an old version, server is at {server_version}",
            "server_version": server_version,
            "server_save": server_save,
        },
    )


def _persist_action(db: Session, user: User, save_row: UserSave, new_save: dict,
                    base_version: int, device_id: str | None, event_type: str,
                    logical_date: str | None, result: dict, stones_delta: int) -> int:
    """Write the engine-mutated save through the versioned path.

    Validates shape + size (same limits as /sync/push), then does an
    optimistic-concurrency UPDATE (version must still equal
    ``base_version``); a concurrent writer makes this 409. Records
    the game event + audit row in the same transaction.
    Returns the new server version.
    """
    validate_game_save(new_save)
    raw = json.dumps(new_save, ensure_ascii=False, separators=(",", ":"))
    size_bytes = len(raw.encode("utf-8"))
    if size_bytes > settings.max_save_bytes:
        raise HTTPException(status_code=status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
                            detail=f"save exceeds {settings.max_save_bytes} bytes")
    now = datetime.now(timezone.utc)
    stmt = (
        update(UserSave)
        .where(UserSave.user_id == user.id, UserSave.version == base_version)
        .values(
            version=base_version + 1,
            device_id=device_id or save_row.device_id,
            save_id=new_save.get("saveId"),
            schema_version=new_save.get("schemaVersion"),
            save_json=raw,
            size_bytes=size_bytes,
            client_updated_at=new_save.get("lastSavedAt"),
            updated_at=now,
        )
    )
    res = db.execute(stmt)
    if res.rowcount == 0:
        db.rollback()
        current = scoped_query(db, UserSave, user.id).first()
        _stale_409(current.version if current else 0,
                   json.loads(current.save_json) if current else None)
    db.add(GameEvent(
        user_id=user.id, type=event_type, logical_date=logical_date,
        device_id=device_id, stones_delta=stones_delta,
        payload_json=json.dumps(result, ensure_ascii=False),
    ))
    db.add(AuditLog(user_id=user.id, actor=f"user:{user.id}", action=f"game.{event_type}", result="ok"))
    db.commit()
    return base_version + 1


def _run_engine(fn, *args, **kwargs):
    """Translate a GameRuleError into the matching HTTP response."""
    try:
        return fn(*args, **kwargs)
    except GameRuleError as exc:
        detail: dict = {"error": exc.code, "message": exc.message}
        detail.update(exc.extra)
        raise HTTPException(status_code=exc.status_code, detail=detail)


def _now() -> datetime:
    return datetime.now(timezone.utc)


@router.post("/task/complete")
def task_complete(payload: TaskCompleteRequest,
                  current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    save_row = _load_save(db, current_user.id)
    if payload.base_version is not None and payload.base_version != save_row.version:
        _stale_409(save_row.version, json.loads(save_row.save_json))
    content, content_version = _load_content(db)
    now = _now()
    logical_date = payload.logical_date or server_logical_date(now).isoformat()
    new_save, result = _run_engine(
        complete_task, copy.deepcopy(json.loads(save_row.save_json)), content,
        payload.task_id, logical_date, now, payload.device_id,
    )
    new_version = _persist_action(db, current_user, save_row, new_save, save_row.version,
                                  payload.device_id, "task_complete", logical_date,
                                  result, result["stones_awarded"])
    return {"version": new_version, "content_version": content_version, **result}


@router.post("/event/resolve")
def event_resolve(payload: EventResolveRequest,
                  current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    save_row = _load_save(db, current_user.id)
    if payload.base_version is not None and payload.base_version != save_row.version:
        _stale_409(save_row.version, json.loads(save_row.save_json))
    content, content_version = _load_content(db)
    now = _now()
    new_save, result = _run_engine(
        resolve_event, copy.deepcopy(json.loads(save_row.save_json)), content,
        payload.event_id, payload.option_id, now, payload.device_id,
    )
    new_version = _persist_action(db, current_user, save_row, new_save, save_row.version,
                                  payload.device_id, "event_resolve", result["logical_date"],
                                  result, 0)
    return {"version": new_version, "content_version": content_version, **result}


@router.post("/daily/settle")
def daily_settle(payload: DailySettleRequest,
                 current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    save_row = _load_save(db, current_user.id)
    if payload.base_version is not None and payload.base_version != save_row.version:
        _stale_409(save_row.version, json.loads(save_row.save_json))
    content, content_version = _load_content(db)
    now = _now()
    logical_date = payload.logical_date or server_logical_date(now).isoformat()

    # Idempotency: a settle already recorded in the ledger replays
    # its stored result — never charges twice.
    prior = (
        scoped_query(db, GameEvent, current_user.id)
        .filter(GameEvent.type == "daily_settle", GameEvent.logical_date == logical_date)
        .order_by(GameEvent.created_at.desc())
        .first()
    )
    if prior is not None:
        result = json.loads(prior.payload_json)
        result = {**result, "already_settled": True}
        return {"version": save_row.version, "content_version": content_version, **result}

    new_save, result = _run_engine(
        settle_day, copy.deepcopy(json.loads(save_row.save_json)), content,
        logical_date, now, payload.device_id,
    )
    if result.get("already_settled"):
        # The save itself says settled (e.g. settled on-device before
        # sync) but no ledger row exists: report it, charge nothing.
        return {"version": save_row.version, "content_version": content_version, **result}
    new_version = _persist_action(db, current_user, save_row, new_save, save_row.version,
                                  payload.device_id, "daily_settle", logical_date,
                                  result, 0)
    return {"version": new_version, "content_version": content_version, **result}


@router.get("/state")
def game_state(current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    save_row = _load_save(db, current_user.id)
    content, content_version = _load_content(db)
    state = derive_state(json.loads(save_row.save_json), content, _now())
    return {"version": save_row.version, "content_version": content_version, **state}


@router.get("/ledger")
def game_ledger(current_user: User = Depends(get_current_user), db: Session = Depends(get_db),
                limit: int = Query(50, ge=1, le=200)):
    rows = (
        scoped_query(db, GameEvent, current_user.id)
        .order_by(GameEvent.created_at.desc())
        .limit(limit)
        .all()
    )
    return {
        "events": [
            {
                "id": row.id,
                "type": row.type,
                "logical_date": row.logical_date,
                "device_id": row.device_id,
                "stones_delta": row.stones_delta,
                "created_at": row.created_at.isoformat(),
                "result": json.loads(row.payload_json),
            }
            for row in rows
        ],
        "count": len(rows),
        "total_stones_earned": sum(max(0, row.stones_delta) for row in rows),
    }
