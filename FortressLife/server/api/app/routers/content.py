"""Content bundles — Backend Phase 1.

Remote content delivery, versioned and append-only:

- GET /content/version — latest PUBLISHED version + sha256 + counts.
- GET /content/bundle — latest published bundle (full JSON).
- GET /content/bundle?version=N — one specific published version;
  404 when that version does not exist or was never published.
- POST /content/publish — admin only (email listed in ADMIN_EMAILS).
  Accepts a full content JSON, validates it against the v1 schema,
  stores it as a NEW version (never overwrites a published one) and
  returns the new version number.

Version 1 is the app's bundled content.json, seeded verbatim from
api/content/content.json. Publishing a real v2 is the owner's call —
this phase ships no published v2; the publish flow is demonstrated
in tests with a minimal valid bundle.
"""
import json

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy.orm import Session

from ..content_store import get_published_version, latest_published, publish_bundle, version_info
from ..database import get_db
from ..deps import get_current_user, require_admin
from ..models import AuditLog, User
from ..schemas import ContentPublishRequest, ContentPublishResponse, ContentVersionResponse

router = APIRouter(prefix="/content", tags=["content"])


def _audit(db: Session, user_id: str, action: str, result: str) -> None:
    db.add(AuditLog(user_id=user_id, actor=f"user:{user_id}", action=action, result=result))


@router.get("/version", response_model=ContentVersionResponse)
def content_version(current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    row = latest_published(db)
    if row is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="no published content version")
    return version_info(row)


@router.get("/bundle")
def content_bundle(version: int | None = Query(default=None, ge=1),
                   current_user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    if version is not None:
        row = get_published_version(db, version)
        if row is None:
            raise HTTPException(status_code=status.HTTP_404_NOT_FOUND,
                                detail=f"content version {version} is not published or does not exist")
        return json.loads(row.bundle_json)
    row = latest_published(db)
    if row is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="no published content version")
    return json.loads(row.bundle_json)


@router.post("/publish", response_model=ContentPublishResponse, status_code=status.HTTP_201_CREATED)
def content_publish(payload: ContentPublishRequest,
                    admin: User = Depends(require_admin), db: Session = Depends(get_db)):
    try:
        row = publish_bundle(db, payload.bundle, payload.changelog, created_by=admin.email)
    except ValueError as exc:
        # validate_content_bundle's error list, surfaced as-is.
        errors = exc.args[0] if exc.args else ["invalid bundle"]
        _audit(db, admin.id, "content.publish", "rejected")
        db.commit()
        raise HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                            detail={"errors": errors})
    _audit(db, admin.id, "content.publish", f"ok:v{row.version}")
    db.commit()
    return version_info(row)
