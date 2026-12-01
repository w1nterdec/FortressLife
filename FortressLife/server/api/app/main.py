"""FortressLife Sync API — FastAPI entrypoint (Backend Phase 0).

Phase 0 surface: /health (DB/Redis checks), /auth/* (register/login/
refresh/me), /sync/* (push/pull/status — versioned GameSave sync),
/content/* (bundled content.json version + bundle),
/me/export, DELETE /me (account deletion).
"""
import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI

from .logging_config import configure_logging
from .routers import account, auth, content, health, sync

configure_logging()
logger = logging.getLogger("fortresslife.api")


@asynccontextmanager
async def lifespan(_app: FastAPI):
    logger.info("fortresslife sync api starting (phase 0)")
    yield
    logger.info("fortresslife sync api stopping")


app = FastAPI(title="FortressLife Sync API", version="0.1.0", lifespan=lifespan)

app.include_router(health.router)
app.include_router(auth.router)
app.include_router(sync.router)
app.include_router(content.router)
app.include_router(account.router)


@app.get("/")
def root():
    return {"service": "fortresslife-sync-api", "version": "0.1.0", "docs": "/docs"}
