"""Request/response schemas (Backend Phase 0)."""
from typing import Any

from pydantic import BaseModel, EmailStr, Field


class RegisterRequest(BaseModel):
    email: EmailStr
    password: str = Field(min_length=8, max_length=128)
    nickname: str | None = Field(default=None, max_length=100)


class LoginRequest(BaseModel):
    email: EmailStr
    password: str = Field(min_length=1, max_length=128)


class RefreshRequest(BaseModel):
    refresh_token: str


class TokenResponse(BaseModel):
    access_token: str
    refresh_token: str
    token_type: str = "bearer"


class UserResponse(BaseModel):
    id: str
    email: str
    nickname: str | None
    created_at: str


class SyncPushRequest(BaseModel):
    """Upload a full GameSave document.

    ``version`` is the server sync version the client based this
    write on — the version it last pulled (0 if it has never synced).
    The server accepts the write only when ``version`` equals the
    current server version; otherwise it answers 409 with the server
    copy so the client can merge / rebase and retry.
    """
    version: int = Field(ge=0)
    device_id: str | None = Field(default=None, max_length=100)
    client_updated_at: int | None = Field(default=None, description="epoch millis from the client (GameSave.lastSavedAt)")
    save: dict[str, Any]


class SyncPushResponse(BaseModel):
    version: int
    save_id: str | None
    schema_version: int | None
    updated_at: str
    size_bytes: int


class SyncPullResponse(BaseModel):
    version: int
    device_id: str | None
    save_id: str | None
    schema_version: int | None
    client_updated_at: int | None
    updated_at: str
    size_bytes: int
    save: dict[str, Any]


class SyncStatusResponse(BaseModel):
    has_save: bool
    version: int
    device_id: str | None
    save_id: str | None
    schema_version: int | None
    client_updated_at: int | None
    updated_at: str | None
    size_bytes: int


class DeleteAccountRequest(BaseModel):
    confirm: str = Field(description="must equal the account's own email address")


class ContentPublishRequest(BaseModel):
    """Publish a new content bundle (admin only).

    ``bundle`` is the full content JSON (same shape as the bundled
    v1). The server assigns the version number (max + 1) and stamps
    it into the stored bundle; the bundle's own ``version`` field is
    ignored for numbering. ``changelog`` is a short human note.
    """
    bundle: dict[str, Any]
    changelog: str | None = Field(default=None, max_length=500)


class ContentVersionResponse(BaseModel):
    version: int
    sha256: str
    bytes: int
    counts: dict[str, int]
    published: bool
    changelog: str | None


class ContentPublishResponse(BaseModel):
    version: int
    sha256: str
    bytes: int
    counts: dict[str, int]
    published: bool
    changelog: str | None


class SuggestionResponse(BaseModel):
    id: str
    zone: str
    headline: str
    reason: str
    action: str
    confidence: str  # low | medium | high
    source: str  # personal_baseline | generic_fallback


class SuggestionsResponse(BaseModel):
    suggestions: list[SuggestionResponse]
    history_days: int
    window_days: int
    personalised: bool
    sync_count: int


class SuggestionFeedbackRequest(BaseModel):
    suggestion_id: str = Field(min_length=1, max_length=200)
    zone: str = Field(min_length=1, max_length=50)
    outcome: str = Field(description="'acted' or 'dismissed'")
    note: str | None = Field(default=None, max_length=500)


class SuggestionFeedbackResponse(BaseModel):
    id: str
    suggestion_id: str
    zone: str
    outcome: str
    created_at: str


# --- Notifications (Phase 3) -------------------------------------------------

class DeviceRegisterRequest(BaseModel):
    """Register one push device. The full token is NEVER stored —
    only its SHA-256 hash + last 4 chars are kept (see
    app/notifications.py)."""
    device_token: str = Field(min_length=10, max_length=500)
    platform: str = Field(description="'android' or 'ios'")


class DeviceRegisterResponse(BaseModel):
    id: str
    platform: str
    token_last4: str
    created_at: str


class NotificationSettingsRequest(BaseModel):
    enabled: bool | None = None
    timezone: str | None = Field(default=None, max_length=50)
    disabled_types: list[str] | None = None  # subset of reminder/red_zone/level_up/comeback


class NotificationSettingsResponse(BaseModel):
    enabled: bool
    timezone: str
    disabled_types: list[str]
    quiet_hours: str = "23:00-07:00"
    max_per_day: int = 2
    updated_at: str | None = None


class NotificationOutboxItem(BaseModel):
    id: str
    type: str
    title: str
    body: str
    reason: str | None
    status: str
    logical_date: str | None
    created_at: str
    sent_at: str | None


class NotificationOutboxResponse(BaseModel):
    notifications: list[NotificationOutboxItem]
    count: int


class NotificationRunResponse(BaseModel):
    queued: int
    skipped_quiet_hours: bool
    already_sent_today: int
    decisions: list[dict]


# --- Game engine (Phase 2) -------------------------------------------------

class GameActionRequest(BaseModel):
    """Shared fields for every game action.

    ``base_version`` is optional optimistic concurrency: when given,
    the action is accepted only if it equals the current server save
    version (otherwise 409 with the server copy, like /sync/push).
    When omitted, the action applies to the latest save.
    """
    device_id: str | None = Field(default=None, max_length=100)
    base_version: int | None = Field(default=None, ge=0)


class TaskCompleteRequest(GameActionRequest):
    task_id: str = Field(min_length=1, max_length=100)
    # Logical date to complete for. Defaults to the server logical
    # date; anything else is rejected (completions are today-only).
    logical_date: str | None = Field(default=None, description="YYYY-MM-DD, defaults to the server logical date")


class EventResolveRequest(GameActionRequest):
    event_id: str = Field(min_length=1, max_length=100)
    option_id: str = Field(min_length=1, max_length=100)


class DailySettleRequest(GameActionRequest):
    # Logical date to settle. Defaults to the server logical date.
    # Past dates may be settled; future dates are rejected.
    logical_date: str | None = Field(default=None, description="YYYY-MM-DD, defaults to the server logical date")
