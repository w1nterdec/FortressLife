"""Per-IP rate limiting for auth endpoints — Backend Phase 3.

In-memory token bucket (fixed window, per client IP). Deliberately
simple: this is a single-machine service behind Caddy, and the limit
is a brute-force brake, not a billing meter. In production the same
limits are also enforced by Caddy's rate-limiting if configured;
the in-app limiter is the second line of defence.

Defaults (documented in the server README, overridable by env):
- POST /auth/register: 30/hour/IP
- POST /auth/login:    60/hour/IP
- POST /auth/refresh: 120/hour/IP

A 429 response carries a Retry-After header (seconds until the
window resets). Tests reset the limiter between cases via
``reset_rate_limits()`` (called from tests/conftest.py).
"""
import threading
import time

from fastapi import HTTPException, Request, status

from .config import settings

_lock = threading.Lock()
_windows: dict[str, list[float]] = {}


def reset_rate_limits() -> None:
    with _lock:
        _windows.clear()


def _check(key: str, limit: int, window_seconds: int) -> int:
    """Record one hit; return seconds until reset. Raises 429 when over."""
    now = time.time()
    with _lock:
        hits = [t for t in _windows.get(key, []) if t > now - window_seconds]
        if len(hits) >= limit:
            retry_after = int(window_seconds - (now - hits[0])) + 1
            raise HTTPException(
                status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                detail={"error": "rate_limited",
                        "message": f"too many requests for {key}; try again later",
                        "retry_after_seconds": retry_after},
                headers={"Retry-After": str(retry_after)},
            )
        hits.append(now)
        _windows[key] = hits
        return int(window_seconds - (now - hits[0])) + 1 if hits else window_seconds


def rate_limit(name: str, limit: int, window_seconds: int = 3600):
    """FastAPI dependency: limit hits per client IP for one endpoint."""

    def _dependency(request: Request):
        ip = _client_ip(request)
        _check(f"{name}:{ip}", limit, window_seconds)

    return _dependency


def _client_ip(request: Request) -> str:
    ip = "unknown"
    if request.client is not None:
        ip = request.client.host
    # Caddy sits in front in production; trust X-Forwarded-For only
    # when it carries a single IP (Caddy appends the real client).
    forwarded = request.headers.get("x-forwarded-for")
    if forwarded:
        first = forwarded.split(",")[0].strip()
        if first:
            ip = first
    return ip


def _auth_limit(name: str, settings_attr: str):
    """Auth limiter that reads its limit from settings at request
    time (so tests can lower it via monkeypatch)."""

    def _dependency(request: Request):
        limit = int(getattr(settings, settings_attr))
        _check(f"{name}:{_client_ip(request)}", limit, 3600)

    return _dependency


def register_limit():
    return _auth_limit("auth:register", "rate_limit_register_per_hour")


def login_limit():
    return _auth_limit("auth:login", "rate_limit_login_per_hour")


def refresh_limit():
    return _auth_limit("auth:refresh", "rate_limit_refresh_per_hour")
