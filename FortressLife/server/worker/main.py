"""FortressLife sync worker — Phase 0 stub.

Phase 0 has no background jobs: sync is a synchronous request/response
flow. This worker exists so the Compose stack has its fifth service
from day one; it starts, pings Redis, and idles. Scheduled jobs
(content refresh, push, personalised suggestions) land here in later
phases.
"""
import logging
import time

from app.logging_config import configure_logging

configure_logging()
logger = logging.getLogger("fortresslife.worker")


def _redis_ok() -> bool:
    try:
        import redis

        from app.config import settings

        return bool(redis.Redis.from_url(settings.redis_url, socket_connect_timeout=2).ping())
    except Exception as exc:  # noqa: BLE001 — a stub worker must not crash on Redis being down
        logger.warning("redis not reachable: %s (idling without queue)", exc)
        return False


def main() -> None:
    logger.info("fortresslife worker starting (phase 0 stub — no jobs yet)")
    while True:
        _redis_ok()
        time.sleep(30)


if __name__ == "__main__":
    main()
