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
