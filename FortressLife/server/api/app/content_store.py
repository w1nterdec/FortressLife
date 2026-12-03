"""Content version store — Backend Phase 1.

Content bundles live in the ``content_versions`` table, one row per
version, append-only. Version 1 is the app's bundled content.json,
seeded verbatim from ``api/content/content.json`` the first time the
store is used (and again by migration 0002 for the Postgres path);
seeding is idempotent — it only runs when the table is empty.

Publishing never overwrites a published version: every publish
creates a new row with the next integer version, and the public
endpoints only ever serve rows with ``published=True``.
"""
import hashlib
import json
from datetime import datetime, timezone

from sqlalchemy.orm import Session

from .content import V2_CHANGELOG, bundle_bytes, bundle_sha256, load_bundle, load_v2_bundle
from .content_validation import bundle_counts, validate_content_bundle
from .models import ContentVersion

BUNDLED_VERSION = 1
V1_CHANGELOG = "Bundled v1, verbatim from the Android app's assets/content/content.json"


def _now() -> datetime:
    return datetime.now(timezone.utc)


def _store_row(version: int, raw_text: str, published: bool, changelog: str | None,
               created_by: str | None, published_at: datetime | None) -> ContentVersion:
    return ContentVersion(
        version=version,
        bundle_json=raw_text,
        sha256=hashlib.sha256(raw_text.encode("utf-8")).hexdigest(),
        size_bytes=len(raw_text.encode("utf-8")),
        published=published,
        changelog=changelog,
        created_by=created_by,
        published_at=published_at,
    )


def ensure_v1_seeded(db: Session) -> ContentVersion | None:
    """Seed the bundled v1 if the table is empty; otherwise do nothing.

    Returns the v1 row (newly seeded or already present), or None if
    the table is empty AND the bundled file cannot be read.
    """
    existing = db.query(ContentVersion).order_by(ContentVersion.version).first()
    if existing is not None:
        return existing
    raw = bundle_bytes().decode("utf-8")
    row = _store_row(BUNDLED_VERSION, raw, published=True, changelog=V1_CHANGELOG,
                     created_by=None, published_at=_now())
    db.add(row)
    db.commit()
    return row


def ensure_v2_published(db: Session) -> ContentVersion | None:
    """Publish the bundled v2 (Phase 3) if no version >= 2 exists.

    Mirrors the v1 lazy seeding: the first API call that touches
    content publishes v2 from api/content/content_v2.json (validated
    at build time by scripts/build_content_v2.py, re-validated here).
    If an admin already published a version >= 2, nothing happens —
    the admin's version wins and v2 is never forced over it.
    Returns the v2 row, or None if the file cannot be read.
    """
    ensure_v1_seeded(db)
    top = db.query(ContentVersion).order_by(ContentVersion.version.desc()).first()
    if top is not None and top.version >= 2:
        return top if top.version == 2 else None
    try:
        bundle = load_v2_bundle()
    except FileNotFoundError:
        return None
    errors = validate_content_bundle(bundle)
    if errors:
        return None
    stored = dict(bundle)
    stored["version"] = 2
    raw = json.dumps(stored, ensure_ascii=False, separators=(",", ":"))
    row = _store_row(2, raw, published=True, changelog=V2_CHANGELOG,
                     created_by=None, published_at=_now())
    db.add(row)
    db.commit()
    return row


def latest_published(db: Session) -> ContentVersion | None:
    ensure_v1_seeded(db)
    ensure_v2_published(db)
    return (
        db.query(ContentVersion)
        .filter(ContentVersion.published.is_(True))
        .order_by(ContentVersion.version.desc())
        .first()
    )


def get_published_version(db: Session, version: int) -> ContentVersion | None:
    """A specific published version, or None if missing/unpublished."""
    ensure_v1_seeded(db)
    ensure_v2_published(db)
    row = db.query(ContentVersion).filter(ContentVersion.version == version).first()
    if row is None or not row.published:
        return None
    return row


def publish_bundle(db: Session, bundle: dict, changelog: str | None, created_by: str) -> ContentVersion:
    """Validate and store a new published version. Raises ValueError(errors) on bad bundles.

    The server assigns the version number (max + 1) and stamps it
    into the stored bundle, so the served bundle's ``version`` field
    always matches the row. Published rows are never modified later.
    """
    errors = validate_content_bundle(bundle)
    if errors:
        raise ValueError(errors)
    # Make sure the bundled v1 exists first, so a publish on a fresh
    # DB can never steal version 1 from it.
    ensure_v1_seeded(db)
    # And the published v2 (Phase 3): a publish on a fresh DB must
    # never steal version 2 either — otherwise the version number
    # would depend on which endpoint was called first.
    ensure_v2_published(db)
    top = db.query(ContentVersion).order_by(ContentVersion.version.desc()).first()
    new_version = (top.version + 1) if top else BUNDLED_VERSION
    stored = dict(bundle)
    stored["version"] = new_version
    raw = json.dumps(stored, ensure_ascii=False, separators=(",", ":"))
    row = _store_row(new_version, raw, published=True, changelog=changelog,
                     created_by=created_by, published_at=_now())
    db.add(row)
    db.commit()
    db.refresh(row)
    return row


def version_info(row: ContentVersion) -> dict:
    """The GET /content/version response shape for a stored row."""
    return {
        "version": row.version,
        "sha256": row.sha256,
        "bytes": row.size_bytes,
        "counts": bundle_counts(json.loads(row.bundle_json)),
        "published": row.published,
        "changelog": row.changelog,
    }


def load_bundled_counts() -> dict:
    """Counts of the bundled v1 file (used by tests / docs)."""
    return bundle_counts(load_bundle())


def bundled_sha256() -> str:
    return bundle_sha256()
