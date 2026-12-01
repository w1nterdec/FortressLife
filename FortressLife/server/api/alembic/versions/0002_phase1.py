"""Phase 1 schema: content_versions + suggestion_feedback, seed bundled v1.

Revision ID: 0002_phase1
Revises: 0001_initial
Create Date: 2026-12-01
"""
import hashlib
import json
from pathlib import Path

from alembic import op
import sqlalchemy as sa

revision = "0002_phase1"
down_revision = "0001_initial"
branch_labels = None
depends_on = None


def _bundled_v1_raw() -> str | None:
    """The bundled v1 file, verbatim — never retyped here."""
    path = Path(__file__).resolve().parent.parent.parent / "content" / "content.json"
    if not path.exists():
        return None
    return path.read_text(encoding="utf-8")


def upgrade() -> None:
    op.create_table(
        "content_versions",
        sa.Column("version", sa.Integer(), primary_key=True),
        sa.Column("bundle_json", sa.Text(), nullable=False),
        sa.Column("sha256", sa.String(64), nullable=False),
        sa.Column("size_bytes", sa.Integer(), nullable=False),
        sa.Column("published", sa.Boolean(), nullable=False, server_default=sa.true()),
        sa.Column("changelog", sa.String(500), nullable=True),
        sa.Column("created_by", sa.String(255), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("published_at", sa.DateTime(timezone=True), nullable=True),
    )

    op.create_table(
        "suggestion_feedback",
        sa.Column("id", sa.String(36), primary_key=True),
        sa.Column("user_id", sa.String(36), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("suggestion_id", sa.String(200), nullable=False),
        sa.Column("zone", sa.String(50), nullable=False),
        sa.Column("outcome", sa.String(20), nullable=False),
        sa.Column("note", sa.String(500), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_suggestion_feedback_user_id", "suggestion_feedback", ["user_id"])
    op.create_index("ix_suggestion_feedback_user_created", "suggestion_feedback", ["user_id", "created_at"])

    # Seed the bundled v1 verbatim, only if the table is empty.
    # The API also seeds lazily (content_store.ensure_v1_seeded), so
    # a missing file here is not fatal — but on a real machine the
    # file is always present.
    raw = _bundled_v1_raw()
    if raw is not None:
        conn = op.get_bind()
        count = conn.execute(sa.text("SELECT COUNT(*) FROM content_versions")).scalar()
        if count == 0:
            from datetime import datetime, timezone

            conn.execute(
                sa.text(
                    "INSERT INTO content_versions "
                    "(version, bundle_json, sha256, size_bytes, published, changelog, "
                    "created_by, created_at, published_at) "
                    "VALUES (:version, :bundle_json, :sha256, :size_bytes, :published, "
                    ":changelog, :created_by, :created_at, :published_at)"
                ),
                {
                    "version": 1,
                    "bundle_json": raw,
                    "sha256": hashlib.sha256(raw.encode("utf-8")).hexdigest(),
                    "size_bytes": len(raw.encode("utf-8")),
                    "published": True,
                    "changelog": "Bundled v1, verbatim from the Android app's assets/content/content.json",
                    "created_by": None,
                    "created_at": datetime.now(timezone.utc),
                    "published_at": datetime.now(timezone.utc),
                },
            )


def downgrade() -> None:
    op.drop_table("suggestion_feedback")
    op.drop_table("content_versions")
