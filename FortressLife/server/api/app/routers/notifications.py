"""Push notifications — Backend Phase 3.

- POST /notifications/register-device — register one device (token
  hashed, never stored in full).
- GET /notifications/settings — the user's notification preferences.
- PATCH /notifications/settings — opt in/out per type, change timezone.
- GET /notifications/outbox — what was queued/sent for this user.
- POST /notifications/run-due — compute what is due for the caller
  right now and queue it (used by tests and by the worker; the worker
  runs the same decision for every user on a schedule).

Delivery: the only provider shipped is the log provider
(app/notifications.py LogNotificationProvider) — it records what
WOULD be sent and marks the row sent. No real FCM/APNs key exists.
"""
import json
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy.orm import Session

from ..database import get_db
from ..deps import get_current_user, scoped_query
from ..game_engine import server_logical_date
from ..models import NotificationDevice, NotificationOutbox, NotificationSetting, User, UserSave
from ..notifications import (
    DEFAULT_TIMEZONE,
    MAX_PER_DAY,
    NOTIFICATION_TYPES,
    LogNotificationProvider,
    decide_due,
    hash_device_token,
)
from ..schemas import (
    DeviceRegisterRequest,
    DeviceRegisterResponse,
    NotificationOutboxItem,
    NotificationOutboxResponse,
    NotificationRunResponse,
    NotificationSettingsRequest,
    NotificationSettingsResponse,
)
from ..content_store import latest_published

router = APIRouter(prefix="/notifications", tags=["notifications"])
_provider = LogNotificationProvider()


def _settings_dict(db: Session, user_id: str) -> dict:
    row = db.query(NotificationSetting).filter(NotificationSetting.user_id == user_id).first()
    if row is None:
        return {"enabled": True, "timezone": DEFAULT_TIMEZONE, "disabled_types": []}
    try:
        disabled = json.loads(row.disabled_types_json or "[]")
    except ValueError:
        disabled = []
    return {"enabled": row.enabled, "timezone": row.timezone, "disabled_types": disabled}


def _settings_response(db: Session, user_id: str) -> NotificationSettingsResponse:
    s = _settings_dict(db, user_id)
    row = db.query(NotificationSetting).filter(NotificationSetting.user_id == user_id).first()
    return NotificationSettingsResponse(
        enabled=s["enabled"], timezone=s["timezone"], disabled_types=s["disabled_types"],
        updated_at=row.updated_at.isoformat() if row else None,
    )


def _today_outbox(db: Session, user_id: str, today: str) -> list[NotificationOutbox]:
    return (
        scoped_query(db, NotificationOutbox, user_id)
        .filter(NotificationOutbox.logical_date == today)
        .filter(NotificationOutbox.status.in_(["queued", "sent"]))
        .all()
    )


def run_due_for_user(db: Session, user: User, now: datetime) -> dict:
    """The scheduler core, shared by the API endpoint and the worker.

    Loads the user's save + settings, decides what is due, queues
    rows in the outbox, and "sends" them through the log provider.
    Returns a summary dict (also the POST /notifications/run-due body).
    """
    from datetime import date as _date
    save_row = scoped_query(db, UserSave, user.id).first()
    if save_row is None:
        return {"queued": 0, "skipped_quiet_hours": False, "already_sent_today": 0,
                "decisions": [], "reason": "no save on server yet"}
    settings = _settings_dict(db, user.id)
    today = server_logical_date(now).isoformat()
    sent_rows = _today_outbox(db, user.id, today)
    content_row = latest_published(db)
    content = json.loads(content_row.bundle_json) if content_row else {"tasks": []}
    decisions = decide_due(json.loads(save_row.save_json), content, settings, now,
                           sent_today=len(sent_rows),
                           sent_types_today={r.type for r in sent_rows})
    # Quiet hours are the one case decide_due returns [] for a reason
    # the caller cannot see from the list alone; surface it.
    from ..notifications import _in_quiet_hours, _local_now
    quiet = _in_quiet_hours(_local_now(now, settings.get("timezone") or DEFAULT_TIMEZONE))
    queued = 0
    for d in decisions:
        row = NotificationOutbox(
            user_id=user.id, type=d["type"], title=d["title"], body=d["body"],
            reason=d.get("reason"), status="sent", logical_date=today,
            sent_at=now,
        )
        db.add(row)
        db.flush()
        device = (
            scoped_query(db, NotificationDevice, user.id)
            .order_by(NotificationDevice.updated_at.desc()).first()
        )
        _provider.send(device.token_hash if device else "no-device", d["title"], d["body"])
        queued += 1
    db.commit()
    return {"queued": queued, "skipped_quiet_hours": quiet,
            "already_sent_today": len(sent_rows), "decisions": decisions}


@router.post("/register-device", response_model=DeviceRegisterResponse, status_code=status.HTTP_201_CREATED)
def register_device(payload: DeviceRegisterRequest,
                    current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    if payload.platform not in {"android", "ios"}:
        raise HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                            detail="platform must be 'android' or 'ios'")
    token_hash, last4 = hash_device_token(payload.device_token)
    existing = (
        scoped_query(db, NotificationDevice, current_user.id)
        .filter(NotificationDevice.token_hash == token_hash).first()
    )
    if existing is not None:
        existing.platform = payload.platform
        db.commit()
        db.refresh(existing)
        return DeviceRegisterResponse(id=existing.id, platform=existing.platform,
                                      token_last4=existing.token_last4,
                                      created_at=existing.created_at.isoformat())
    row = NotificationDevice(user_id=current_user.id, token_hash=token_hash,
                             token_last4=last4, platform=payload.platform)
    db.add(row)
    db.commit()
    db.refresh(row)
    return DeviceRegisterResponse(id=row.id, platform=row.platform,
                                  token_last4=row.token_last4,
                                  created_at=row.created_at.isoformat())


@router.get("/settings", response_model=NotificationSettingsResponse)
def get_settings(current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    return _settings_response(db, current_user.id)


@router.patch("/settings", response_model=NotificationSettingsResponse)
def patch_settings(payload: NotificationSettingsRequest,
                   current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    row = db.query(NotificationSetting).filter(NotificationSetting.user_id == current_user.id).first()
    if row is None:
        row = NotificationSetting(user_id=current_user.id)
        db.add(row)
    if payload.enabled is not None:
        row.enabled = payload.enabled
    if payload.timezone is not None:
        if not payload.timezone.strip():
            raise HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                                detail="timezone must not be empty")
        row.timezone = payload.timezone.strip()
    if payload.disabled_types is not None:
        unknown = sorted(set(payload.disabled_types) - set(NOTIFICATION_TYPES))
        if unknown:
            raise HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                                detail=f"unknown notification types: {unknown}")
        row.disabled_types_json = json.dumps(sorted(set(payload.disabled_types)))
    db.commit()
    db.refresh(row)
    return _settings_response(db, current_user.id)


@router.get("/outbox", response_model=NotificationOutboxResponse)
def get_outbox(current_user: User = Depends(get_current_user), db: Session = Depends(get_db),
               limit: int = Query(50, ge=1, le=200)):
    rows = (
        scoped_query(db, NotificationOutbox, current_user.id)
        .order_by(NotificationOutbox.created_at.desc())
        .limit(limit).all()
    )
    return NotificationOutboxResponse(
        notifications=[
            NotificationOutboxItem(
                id=r.id, type=r.type, title=r.title, body=r.body, reason=r.reason,
                status=r.status, logical_date=r.logical_date,
                created_at=r.created_at.isoformat(),
                sent_at=r.sent_at.isoformat() if r.sent_at else None,
            )
            for r in rows
        ],
        count=len(rows),
    )


@router.post("/run-due", response_model=NotificationRunResponse)
def run_due(current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    return NotificationRunResponse(**run_due_for_user(db, current_user, datetime.now(timezone.utc)))
