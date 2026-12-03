"""Data model — Backend Phase 0 (cloud sync foundation).

Tables:
- users: account root; every business table carries user_id.
- user_saves: ONE row per user — the latest GameSave document,
  stored as opaque JSON (the server never interprets game fields).
  ``version`` is the server-side sync version, starting at 1 on the
  first accepted push and +1 on every accepted push after that.
- sync_history: one row per push attempt (accepted or stale-rejected),
  so conflicts are auditable.
- audit_logs: append-only; login / register / sync / export / delete.

The GameSave itself is deliberately NOT shredded into columns in
Phase 0: the Android app owns the schema (see
FortressLife/04_Docs/FortressLife_GameModels.kt), and the server's
job is to store it faithfully and hand it back byte-identical.
Shredding it would let the server silently "fix" game data — the
opposite of what a sync service should do.
"""
import uuid
from datetime import datetime, timezone

from sqlalchemy import Boolean, DateTime, ForeignKey, Index, Integer, String, Text
from sqlalchemy.orm import Mapped, mapped_column, relationship

from .database import Base


def _uuid() -> str:
    return str(uuid.uuid4())


def _now() -> datetime:
    return datetime.now(timezone.utc)


class User(Base):
    __tablename__ = "users"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=_uuid)
    email: Mapped[str] = mapped_column(String(255), unique=True, nullable=False, index=True)
    password_hash: Mapped[str] = mapped_column(String(255), nullable=False)
    nickname: Mapped[str | None] = mapped_column(String(100), nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, nullable=False)
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, onupdate=_now, nullable=False)

    save = relationship("UserSave", back_populates="user", uselist=False, cascade="all, delete-orphan")
    sync_history = relationship("SyncHistory", back_populates="user", cascade="all, delete-orphan")
    suggestion_feedback = relationship("SuggestionFeedback", back_populates="user", cascade="all, delete-orphan")
    game_events = relationship("GameEvent", back_populates="user", cascade="all, delete-orphan")
    notification_devices = relationship("NotificationDevice", back_populates="user", cascade="all, delete-orphan")
    notification_outbox = relationship("NotificationOutbox", back_populates="user", cascade="all, delete-orphan")
    notification_setting = relationship("NotificationSetting", back_populates="user", uselist=False, cascade="all, delete-orphan")


class UserSave(Base):
    """The latest GameSave document for one user (opaque JSON)."""
    __tablename__ = "user_saves"

    user_id: Mapped[str] = mapped_column(String(36), ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    version: Mapped[int] = mapped_column(Integer, nullable=False, default=1)
    device_id: Mapped[str | None] = mapped_column(String(100), nullable=True)
    save_id: Mapped[str | None] = mapped_column(String(100), nullable=True)  # GameSave.saveId
    schema_version: Mapped[int | None] = mapped_column(Integer, nullable=True)  # GameSave.schemaVersion
    save_json: Mapped[str] = mapped_column(Text, nullable=False)  # the GameSave, verbatim
    size_bytes: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    client_updated_at: Mapped[int | None] = mapped_column(Integer, nullable=True)  # epoch ms from the client
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, onupdate=_now, nullable=False)

    user = relationship("User", back_populates="save")


class SyncHistory(Base):
    """One row per sync push attempt (accepted or rejected)."""
    __tablename__ = "sync_history"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=_uuid)
    user_id: Mapped[str] = mapped_column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    version: Mapped[int] = mapped_column(Integer, nullable=False)  # server version after the attempt (or current version on rejection)
    base_version: Mapped[int] = mapped_column(Integer, nullable=False)  # version the client based its write on
    device_id: Mapped[str | None] = mapped_column(String(100), nullable=True)
    result: Mapped[str] = mapped_column(String(20), nullable=False)  # accepted | stale_rejected
    size_bytes: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, nullable=False)

    user = relationship("User", back_populates="sync_history")

    __table_args__ = (Index("ix_sync_history_user_created", "user_id", "created_at"),)


class AuditLog(Base):
    """Append-only audit trail. Never updated, only inserted."""
    __tablename__ = "audit_logs"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=_uuid)
    user_id: Mapped[str | None] = mapped_column(String(36), nullable=True, index=True)
    actor: Mapped[str] = mapped_column(String(100), nullable=False)
    action: Mapped[str] = mapped_column(String(100), nullable=False)
    result: Mapped[str] = mapped_column(String(50), nullable=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, nullable=False)


class ContentVersion(Base):
    """One row per published (or staged) content bundle — Phase 1.

    A bundle is the app's full content.json (tasks, events, levels,
    achievements, knowledge, exercises, suggestionRules). Versions
    are append-only: publishing never overwrites an existing row, so
    a client pinned to an old version can always fetch it back.
    ``version`` is the server-assigned integer (1 = the bundled v1
    shipped with the app, seeded verbatim from api/content/content.json).
    ``published`` is False only for a staged draft; the publish
    endpoint always creates published rows, and the public bundle
    endpoints only ever serve published rows.
    """
    __tablename__ = "content_versions"

    version: Mapped[int] = mapped_column(Integer, primary_key=True)
    bundle_json: Mapped[str] = mapped_column(Text, nullable=False)  # full content JSON, stored verbatim
    sha256: Mapped[str] = mapped_column(String(64), nullable=False)
    size_bytes: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    published: Mapped[bool] = mapped_column(nullable=False, default=True)
    changelog: Mapped[str | None] = mapped_column(String(500), nullable=True)
    created_by: Mapped[str | None] = mapped_column(String(255), nullable=True)  # admin email
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, nullable=False)
    published_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)


class SuggestionFeedback(Base):
    """One row per user reaction to a suggestion — Phase 1.

    Only used to tune the suggestion engine later (which suggestions
    get acted on, which get dismissed). No fake rows are ever seeded.
    Deleted with the account.
    """
    __tablename__ = "suggestion_feedback"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=_uuid)
    user_id: Mapped[str] = mapped_column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    suggestion_id: Mapped[str] = mapped_column(String(200), nullable=False)
    zone: Mapped[str] = mapped_column(String(50), nullable=False)
    outcome: Mapped[str] = mapped_column(String(20), nullable=False)  # acted | dismissed
    note: Mapped[str | None] = mapped_column(String(500), nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, nullable=False)

    user = relationship("User", back_populates="suggestion_feedback")

    __table_args__ = (Index("ix_suggestion_feedback_user_created", "user_id", "created_at"),)


class GameEvent(Base):
    """One row per server-authoritative game action — Phase 2.

    Append-only audit trail for the game engine: every task
    completion, event resolution and daily settlement that changes
    the save is recorded here with its full result payload
    (before/after erosion, stones, explanation), the server
    timestamp (authoritative — device time is never trusted) and
    the device id that asked for it. The payload is also what makes
    daily settlement idempotent: repeating a settle replays the
    stored payload instead of charging twice.
    """
    __tablename__ = "game_events"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=_uuid)
    user_id: Mapped[str] = mapped_column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    type: Mapped[str] = mapped_column(String(30), nullable=False)  # task_complete | event_resolve | daily_settle
    logical_date: Mapped[str | None] = mapped_column(String(10), nullable=True)
    device_id: Mapped[str | None] = mapped_column(String(100), nullable=True)
    stones_delta: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    payload_json: Mapped[str] = mapped_column(Text, nullable=False)  # the engine result dict
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, nullable=False)

    user = relationship("User", back_populates="game_events")

    __table_args__ = (Index("ix_game_events_user_created", "user_id", "created_at"),)


class NotificationDevice(Base):
    """One registered push device — Phase 3.

    The full FCM/APNs token is NEVER stored: only its SHA-256 hash
    (dedup) and last 4 characters (so the user can tell devices
    apart) are kept. A leaked database cannot yield a usable token.
    """
    __tablename__ = "notification_devices"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=_uuid)
    user_id: Mapped[str] = mapped_column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    token_hash: Mapped[str] = mapped_column(String(64), nullable=False)
    token_last4: Mapped[str] = mapped_column(String(4), nullable=False)
    platform: Mapped[str] = mapped_column(String(20), nullable=False)  # android | ios
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, nullable=False)
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, onupdate=_now, nullable=False)

    user = relationship("User", back_populates="notification_devices")

    __table_args__ = (Index("ix_notification_devices_user_token", "user_id", "token_hash", unique=True),)


class NotificationSetting(Base):
    """One row per user: notification preferences — Phase 3.

    Defaults: enabled, timezone Asia/Shanghai, no types disabled.
    Quiet hours (23:00-07:00 local) and the 2/day cap are policy in
    app/notifications.py, not settings — they cannot be opted out of
    by a client.
    """
    __tablename__ = "notification_settings"

    user_id: Mapped[str] = mapped_column(String(36), ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    enabled: Mapped[bool] = mapped_column(nullable=False, default=True)
    timezone: Mapped[str] = mapped_column(String(50), nullable=False, default="Asia/Shanghai")
    disabled_types_json: Mapped[str] = mapped_column(Text, nullable=False, default="[]")
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, onupdate=_now, nullable=False)

    user = relationship("User", back_populates="notification_setting")


class NotificationOutbox(Base):
    """One row per notification the server decided to send — Phase 3.

    ``status``: queued (decided, not yet delivered) | sent (the
    provider accepted it — with the log provider, "accepted" means
    "logged what WOULD be sent") | skipped (a later check decided
    against it; kept for audit). The worker moves queued -> sent.
    """
    __tablename__ = "notification_outbox"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=_uuid)
    user_id: Mapped[str] = mapped_column(String(36), ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    type: Mapped[str] = mapped_column(String(30), nullable=False)  # reminder | red_zone | level_up | comeback
    title: Mapped[str] = mapped_column(String(200), nullable=False)
    body: Mapped[str] = mapped_column(Text, nullable=False)
    reason: Mapped[str | None] = mapped_column(String(500), nullable=True)
    status: Mapped[str] = mapped_column(String(20), nullable=False, default="queued")
    logical_date: Mapped[str | None] = mapped_column(String(10), nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now, nullable=False)
    sent_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    user = relationship("User", back_populates="notification_outbox")

    __table_args__ = (Index("ix_notification_outbox_user_created", "user_id", "created_at"),)
