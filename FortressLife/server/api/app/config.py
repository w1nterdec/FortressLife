"""FortressLife sync API — configuration (Backend Phase 0).

All secrets come from the environment. Nothing secret is committed.
See ../.env.example at the server root.

Design note: the Android app's own red line is zero-network /
zero-account (see the repo README and FortressLife/02_Source).
This server is a separate, opt-in backend. Phase 0 does NOT modify
the Android app and does NOT relax its offline gate — the app keeps
working exactly as before. Wiring a sync client into the app is a
later phase and a deliberate product decision by the owner.
"""
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "FortressLife Sync API"
    environment: str = "development"  # development | production
    debug: bool = False

    # Postgres — Compose default: postgresql://fortress:fortress@postgres:5432/fortress
    database_url: str = "postgresql://fortress:fortress@postgres:5432/fortress"
    # For local fallback verification only (no Postgres in this sandbox):
    # set DATABASE_URL=sqlite:///./fortress-dev.db
    redis_url: str = "redis://localhost:6379/0"

    jwt_secret: str = "dev-secret-change-me"
    jwt_algorithm: str = "HS256"
    access_token_expire_minutes: int = 30
    refresh_token_expire_days: int = 30

    api_host: str = "0.0.0.0"
    api_port: int = 8000

    # Largest GameSave JSON the server accepts (bytes). The app's own
    # Balance.MAX_BACKUP_BYTES is 8 MiB; the server matches it.
    max_save_bytes: int = 8 * 1024 * 1024

    # Content publishing (Phase 1): comma-separated emails whose accounts
    # may POST /content/publish. Empty = nobody can publish. This is
    # the admin mechanism — there is no separate admin role or API key.
    # Set it in .env, e.g. ADMIN_EMAILS=owner@example.com
    admin_emails: str = ""

    # Rate limiting, per IP per hour (Phase 3). See app/rate_limit.py.
    rate_limit_register_per_hour: int = 30
    rate_limit_login_per_hour: int = 60
    rate_limit_refresh_per_hour: int = 120

    # Backups (Phase 3): directory for infra/backup.sh archives.
    # /health reports the newest archive found here ("never" if none).
    backup_dir: str = "./backups"

    @property
    def admin_email_set(self) -> set[str]:
        return {e.strip().lower() for e in self.admin_emails.split(",") if e.strip()}

    @property
    def is_production(self) -> bool:
        return self.environment == "production"


settings = Settings()
