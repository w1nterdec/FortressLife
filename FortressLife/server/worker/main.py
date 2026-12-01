"""FortressLife sync worker — Phase 3 scheduler.

Phase 0 had no background jobs; the worker only pinged Redis.
Phase 3 gives it one job: every WORKER_INTERVAL_SECONDS (default
900 = 15 minutes), run the notification scheduler for every user
who has a synced save — decide what is due (see
app/notifications.py: quiet hours, 2/day cap, per-type opt-out)
and queue + "send" it through the log provider. A real FCM/APNs
provider is a later, owner-decided step; the scheduler never
changes when one is added, only the provider does.

The worker is deliberately boring: a crash or a DB outage is
logged and the loop continues; a notification is never sent twice
for the same logical date + type (the outbox is the dedup record).
"""
import logging
import time
from datetime import datetime, timezone

from app.database import SessionLocal
from app.logging_config import configure_logging
from app.models import User, UserSave
from app.routers.notifications import run_due_for_user

configure_logging()
logger = logging.getLogger("fortresslife.worker")

WORKER_INTERVAL_SECONDS = 900


def _redis_ok() -> bool:
    try:
        import redis

        from app.config import settings

        return bool(redis.Redis.from_url(settings.redis_url, socket_connect_timeout=2).ping())
    except Exception as exc:  # noqa: BLE001 — a worker must not crash on Redis being down
        logger.warning("redis not reachable: %s (idling without queue)", exc)
        return False


def run_once() -> dict:
    """One scheduler pass over all users with a save. Returns counts."""
    now = datetime.now(timezone.utc)
    queued_total = 0
    users_checked = 0
    db = SessionLocal()
    try:
        user_ids = [row[0] for row in db.query(UserSave.user_id).all()]
        for user_id in user_ids:
            user = db.query(User).filter(User.id == user_id).first()
            if user is None:
                continue
            users_checked += 1
            try:
                result = run_due_for_user(db, user, now)
                queued_total += int(result.get("queued", 0))
            except Exception as exc:  # noqa: BLE001 — one bad user must not stop the pass
                logger.warning("notification pass failed for user %s: %s", user_id, exc)
                db.rollback()
        logger.info("notification pass done: users=%d queued=%d", users_checked, queued_total)
        return {"users_checked": users_checked, "queued": queued_total}
    finally:
        db.close()


def main() -> None:
    logger.info("fortresslife worker starting (phase 3 — notification scheduler every %ds)",
                WORKER_INTERVAL_SECONDS)
    while True:
        _redis_ok()
        try:
            run_once()
        except Exception as exc:  # noqa: BLE001 — the loop must survive a bad pass
            logger.warning("notification pass failed: %s", exc)
        time.sleep(WORKER_INTERVAL_SECONDS)


if __name__ == "__main__":
    main()
