"""Phase 2 schema: game_events — the server-authoritative game
engine's audit trail (one row per task completion, event
resolution and daily settlement).

Revision ID: 0003_phase2
Revises: 0002_phase1
Create Date: 2026-12-01
"""
from alembic import op
import sqlalchemy as sa

revision = "0003_phase2"
down_revision = "0002_phase1"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "game_events",
        sa.Column("id", sa.String(36), primary_key=True),
        sa.Column("user_id", sa.String(36), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("type", sa.String(30), nullable=False),
        sa.Column("logical_date", sa.String(10), nullable=True),
        sa.Column("device_id", sa.String(100), nullable=True),
        sa.Column("stones_delta", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("payload_json", sa.Text(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_game_events_user_id", "game_events", ["user_id"])
    op.create_index("ix_game_events_user_created", "game_events", ["user_id", "created_at"])


def downgrade() -> None:
    op.drop_table("game_events")
