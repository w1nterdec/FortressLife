"""Account data rights — Backend Phase 0.

- GET /me/export: full JSON export of the user's server-side data
  (account, latest save, sync history). No passwords, no tokens.
- DELETE /me: deletes the account and ALL of its server data
  (save, sync history, audit rows). Requires {"confirm": "<email>"}
  — the account's own email — so a stray tap cannot wipe an account.
"""
import hashlib
import json
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy.orm import Session

from ..database import get_db
from ..deps import get_current_user, scoped_query
from ..models import (AuditLog, GameEvent, NotificationDevice, NotificationOutbox,
                      NotificationSetting, SuggestionFeedback, SyncHistory, User, UserSave)
from ..schemas import DeleteAccountRequest

router = APIRouter(tags=["account"])


@router.get("/me/backup")
def backup_me(current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    """Full per-user backup JSON (Phase 3): everything /me/export has,
    plus notification devices (hashes only, never full tokens),
    notification settings and the notification outbox.

    This is the user-level backup. The machine-level backup
    (whole database + content versions) is infra/backup.sh.
    """
    export = export_me(current_user, db)
    devices = scoped_query(db, NotificationDevice, current_user.id).order_by(NotificationDevice.created_at).all()
    setting = db.query(NotificationSetting).filter(NotificationSetting.user_id == current_user.id).first()
    outbox = scoped_query(db, NotificationOutbox, current_user.id).order_by(NotificationOutbox.created_at).all()
    export["backup"] = {
        "kind": "fortresslife-user-backup",
        "version": 1,
        "notification_devices": [
            {"id": d.id, "platform": d.platform, "token_last4": d.token_last4,
             "token_hash": d.token_hash, "created_at": d.created_at.isoformat()}
            for d in devices
        ],
        "notification_settings": (
            {"enabled": setting.enabled, "timezone": setting.timezone,
             "disabled_types": json.loads(setting.disabled_types_json or "[]")}
            if setting else None
        ),
        "notification_outbox": [
            {"id": o.id, "type": o.type, "title": o.title, "body": o.body,
             "reason": o.reason, "status": o.status, "logical_date": o.logical_date,
             "created_at": o.created_at.isoformat(),
             "sent_at": o.sent_at.isoformat() if o.sent_at else None}
            for o in outbox
        ],
    }
    return export


@router.get("/me/export")
def export_me(current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    save = scoped_query(db, UserSave, current_user.id).first()
    history = scoped_query(db, SyncHistory, current_user.id).order_by(SyncHistory.created_at).all()
    feedback = scoped_query(db, SuggestionFeedback, current_user.id).order_by(SuggestionFeedback.created_at).all()
    game_events = scoped_query(db, GameEvent, current_user.id).order_by(GameEvent.created_at).all()
    return {
        "service": "fortresslife-sync-api",
        "exported_at": datetime.now(timezone.utc).isoformat(),
        "user": {
            "id": current_user.id,
            "email": current_user.email,
            "nickname": current_user.nickname,
            "created_at": current_user.created_at.isoformat(),
        },
        "save": (
            {
                "version": save.version,
                "device_id": save.device_id,
                "save_id": save.save_id,
                "schema_version": save.schema_version,
                "client_updated_at": save.client_updated_at,
                "updated_at": save.updated_at.isoformat(),
                "size_bytes": save.size_bytes,
                "save": json.loads(save.save_json),
            }
            if save else None
        ),
        "sync_history": [
            {
                "version": h.version,
                "base_version": h.base_version,
                "device_id": h.device_id,
                "result": h.result,
                "size_bytes": h.size_bytes,
                "created_at": h.created_at.isoformat(),
            }
            for h in history
        ],
        "suggestion_feedback": [
            {
                "suggestion_id": f.suggestion_id,
                "zone": f.zone,
                "outcome": f.outcome,
                "note": f.note,
                "created_at": f.created_at.isoformat(),
            }
            for f in feedback
        ],
        "game_events": [
            {
                "id": e.id,
                "type": e.type,
                "logical_date": e.logical_date,
                "device_id": e.device_id,
                "stones_delta": e.stones_delta,
                "result": json.loads(e.payload_json),
                "created_at": e.created_at.isoformat(),
            }
            for e in game_events
        ],
    }


@router.delete("/me")
def delete_me(payload: DeleteAccountRequest, current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    if payload.confirm != current_user.email:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="confirm must equal your account email")
    # Keep exactly one audit row (hashed email, no PII) so a deletion
    # itself leaves a trace; everything else belonging to the user goes.
    email_hash = hashlib.sha256(current_user.email.encode("utf-8")).hexdigest()
    user_id = current_user.id
    db.query(SyncHistory).filter(SyncHistory.user_id == user_id).delete()
    db.query(SuggestionFeedback).filter(SuggestionFeedback.user_id == user_id).delete()
    db.query(GameEvent).filter(GameEvent.user_id == user_id).delete()
    db.query(NotificationDevice).filter(NotificationDevice.user_id == user_id).delete()
    db.query(NotificationOutbox).filter(NotificationOutbox.user_id == user_id).delete()
    db.query(NotificationSetting).filter(NotificationSetting.user_id == user_id).delete()
    db.query(UserSave).filter(UserSave.user_id == user_id).delete()
    db.query(AuditLog).filter(AuditLog.user_id == user_id).delete()
    db.query(User).filter(User.id == user_id).delete()
    db.add(AuditLog(user_id=None, actor="system", action="account.delete", result=f"ok:{email_hash[:16]}"))
    db.commit()
    return {"deleted": True}
