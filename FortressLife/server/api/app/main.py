"""FortressLife Sync API — FastAPI entrypoint (Backend Phase 1).

Phase 0 surface: /health (DB/Redis checks), /auth/* (register/login/
refresh/me), /sync/* (push/pull/status — versioned GameSave sync),
/content/* (bundled content.json version + bundle),
/me/export, DELETE /me (account deletion).

Phase 1 adds: versioned remote content delivery
(GET /content/version, GET /content/bundle[?version=N],
POST /content/publish — admin only) and personalised suggestions
(GET /suggestions, POST /suggestions/feedback) built by
deterministic rules over the user's own save — no LLM.

Phase 2 adds: the server-authoritative game engine (/game/*) —
task completion, event resolution, daily settlement, derived
state and the audit ledger, all computed server-side from the
published content and the user's latest save.
"""
import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from .config import DEFAULT_DEV_CORS_ORIGINS, settings
from .logging_config import configure_logging
from .routers import account, auth, content, game, health, notifications, suggestions, sync

configure_logging()
logger = logging.getLogger("fortresslife.api")


@asynccontextmanager
async def lifespan(_app: FastAPI):
    logger.info("fortresslife sync api starting (phase 3)")
    yield
    logger.info("fortresslife sync api stopping")


app = FastAPI(title="FortressLife Sync API", version="0.4.0", lifespan=lifespan)

# CORS for server/web local development (same-origin via Caddy in production).
# Explicit CORS_ORIGINS always wins. In development only, an empty value falls
# back to the committed loopback dev-port list so a fresh clone just works.
# Production NEVER falls back: it stays same-origin unless explicitly configured.
_cors = [o.strip() for o in settings.cors_origins.split(",") if o.strip()]
if not _cors and settings.environment == "development":
    _cors = DEFAULT_DEV_CORS_ORIGINS
if _cors:
    app.add_middleware(
        CORSMiddleware,
        allow_origins=_cors,
        allow_credentials=False,
        allow_methods=["GET", "POST", "PATCH", "DELETE", "OPTIONS"],
        allow_headers=["Authorization", "Content-Type"],
    )

app.include_router(health.router)
app.include_router(auth.router)
app.include_router(sync.router)
app.include_router(content.router)
app.include_router(suggestions.router)
app.include_router(account.router)
app.include_router(game.router)
app.include_router(notifications.router)


@app.get("/")
def root():
    return {"service": "fortresslife-sync-api", "version": "0.4.0", "docs": "/docs"}
