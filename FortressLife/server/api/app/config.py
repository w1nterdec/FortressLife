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
from urllib.parse import urlparse

from pydantic_settings import BaseSettings, SettingsConfigDict

# Publicly-known dev defaults. They are committed in this file, so anyone
# reading the repo knows them. Development and tests keep working with
# them, but production refuses to start with them (see
# validate_production_settings below).
DEFAULT_JWT_SECRET = "dev-secret-change-me"
DEFAULT_DATABASE_URL = "postgresql://fortress:fortress@postgres:5432/fortress"

# Web frontend dev ports (零依赖静态页见 server/web/README.md). These are
# publicly-known, loopback-only origins, safe to commit. In development the
# API mounts CORS with this list when CORS_ORIGINS is empty, so a fresh clone
# can open the web page on any dev port without extra setup. Production still
# requires an explicit CORS_ORIGINS; ENVIRONMENT=production never falls back.
DEFAULT_DEV_CORS_ORIGINS = [
    f"{scheme}://{host}:{port}"
    for port in (3000, 5173, 5500, 8080, 8081, 8090)
    for scheme, host in (("http", "127.0.0.1"), ("http", "localhost"))
]


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "FortressLife Sync API"
    environment: str = "development"  # development | production
    debug: bool = False

    # Postgres. The default URL below is dev-only — production requires
    # a real DATABASE_URL / POSTGRES_PASSWORD from the environment.
    database_url: str = DEFAULT_DATABASE_URL
    # For local fallback verification only (no Postgres in this sandbox):
    # set DATABASE_URL=sqlite:///./fortress-dev.db
    redis_url: str = "redis://localhost:6379/0"

    jwt_secret: str = DEFAULT_JWT_SECRET
    jwt_algorithm: str = "HS256"
    access_token_expire_minutes: int = 30
    refresh_token_expire_days: int = 30

    api_host: str = "0.0.0.0"
    api_port: int = 8000

    # Web frontend (server/web) — comma-separated allowed CORS origins.
    # Empty = same-origin only (Caddy serves web/ and proxies /api → api:8000).
    # Only set this for local development, e.g. http://127.0.0.1:8090
    cors_origins: str = ""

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


def validate_production_settings(cfg: "Settings") -> None:
    """Refuse to start in production with publicly-known default secrets.

    The dev defaults (``jwt_secret`` ``dev-secret-change-me`` and the
    ``fortress``/``fortress`` Postgres password in the default
    DATABASE_URL) are committed in this file, so anyone reading the repo
    knows them. In production they must be replaced by real values from
    the environment; otherwise the server will not start at all.
    Development and tests are unaffected.
    """
    if not cfg.is_production:
        return
    if not cfg.jwt_secret or cfg.jwt_secret == DEFAULT_JWT_SECRET:
        raise RuntimeError(
            "Refusing to start in production with the default JWT secret: "
            "set a real JWT_SECRET in the environment."
        )
    password = urlparse(cfg.database_url).password
    if not password or password == "fortress":
        raise RuntimeError(
            "Refusing to start in production with the default/empty Postgres "
            "password: set a real DATABASE_URL (or POSTGRES_PASSWORD) in the "
            "environment."
        )


settings = Settings()
validate_production_settings(settings)
