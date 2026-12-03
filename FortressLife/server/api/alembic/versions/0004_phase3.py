"""Phase 3 schema: notification_devices, notification_settings,
notification_outbox. Also seeds the published content v2 bundle
(from api/content/content_v2.json) when the table has no version >= 2.

Revision ID: 0004_phase3
Revises: 0003_phase2
Create Date: 2026-12-01
"""
import hashlib
import json
from datetime import datetime, timezone
from pathlib import Path

from alembic import op
import sqlalchemy as sa

revision = "0004_phase3"
down_revision = "0003_phase2"
branch_labels = None
depends_on = None

V2_CHANGELOG = (
    "v2: +6 scenario events (one per zone), +4 advanced tasks "
    "(nutrition/surface/posture/mind), +6 knowledge entries "
    "(2 MYTH, 2 REDLINE, 2 MEDICAL); no v1 item changed or removed"
)


def _bundled_v2_raw() -> str | None:
    path = Path(__file__).resolve().parent.parent.parent / "content" / "content_v2.json"
    if not path.exists():
        return None
    return path.read_text(encoding="utf-8")


def upgrade() -> None:
    op.create_table(
        "notification_devices",
        sa.Column("id", sa.String(36), primary_key=True),
        sa.Column("user_id", sa.String(36), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("token_hash", sa.String(64), nullable=False),
        sa.Column("token_last4", sa.String(4), nullable=False),
        sa.Column("platform", sa.String(20), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_notification_devices_user_id", "notification_devices", ["user_id"])
    op.create_index("ix_notification_devices_user_token", "notification_devices", ["user_id", "token_hash"], unique=True)

    op.create_table(
        "notification_settings",
        sa.Column("user_id", sa.String(36), sa.ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("enabled", sa.Boolean(), nullable=False, server_default=sa.true()),
        sa.Column("timezone", sa.String(50), nullable=False, server_default="Asia/Shanghai"),
        sa.Column("disabled_types_json", sa.Text(), nullable=False, server_default="[]"),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
    )

    op.create_table(
        "notification_outbox",
        sa.Column("id", sa.String(36), primary_key=True),
        sa.Column("user_id", sa.String(36), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("type", sa.String(30), nullable=False),
        sa.Column("title", sa.String(200), nullable=False),
        sa.Column("body", sa.Text(), nullable=False),
        sa.Column("reason", sa.String(500), nullable=True),
        sa.Column("status", sa.String(20), nullable=False, server_default="queued"),
        sa.Column("logical_date", sa.String(10), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("sent_at", sa.DateTime(timezone=True), nullable=True),
    )
    op.create_index("ix_notification_outbox_user_id", "notification_outbox", ["user_id"])
    op.create_index("ix_notification_outbox_user_created", "notification_outbox", ["user_id", "created_at"])

    # Seed the published content v2 (only if no version >= 2 exists).
    # The API also seeds lazily (content_store.ensure_v2_published),
    # so a missing file here is not fatal — but on a real machine the
    # file is always present.
    raw = _bundled_v2_raw()
    if raw is not None:
        conn = op.get_bind()
        top = conn.execute(sa.text("SELECT MAX(version) FROM content_versions")).scalar()
        if top is None or top < 2:
            bundle = json.loads(raw)
            bundle["version"] = 2
            stored = json.dumps(bundle, ensure_ascii=False, separators=(",", ":"))
            conn.execute(
                sa.text(
                    "INSERT INTO content_versions "
                    "(version, bundle_json, sha256, size_bytes, published, changelog, "
                    "created_by, created_at, published_at) "
                    "VALUES (:version, :bundle_json, :sha256, :size_bytes, :published, "
                    ":changelog, :created_by, :created_at, :published_at)"
                ),
                {
                    "version": 2,
                    "bundle_json": stored,
                    "sha256": hashlib.sha256(stored.encode("utf-8")).hexdigest(),
                    "size_bytes": len(stored.encode("utf-8")),
                    "published": True,
                    "changelog": V2_CHANGELOG,
                    "created_by": None,
                    "created_at": datetime.now(timezone.utc),
                    "published_at": datetime.now(timezone.utc),
                },
            )


def downgrade() -> None:
    op.drop_table("notification_outbox")
    op.drop_table("notification_settings")
    op.drop_table("notification_devices")
    # v2 row removal: only delete version 2 if it is exactly the
    # seeded v2 (identified by the v2 changelog); an admin-published
    # v2 with a different changelog is left alone.
    conn = op.get_bind()
    conn.execute(
        sa.text("DELETE FROM content_versions WHERE version = 2 AND changelog = :changelog"),
        {"changelog": V2_CHANGELOG},
    )
