#!/usr/bin/env bash
# FortressLife backup — Backend Phase 3.
#
# Creates a timestamped backup archive:
#   <BACKUP_DIR>/fortresslife-backup-<UTC-timestamp>.tar.gz
# containing:
#   - database dump  (Postgres: pg_dump; SQLite fallback: the db file)
#   - content/       (api/content/content.json + content_v2.json — the
#                     published bundles, so a restore can re-seed them)
#   - manifest.json  (what is inside, when it was taken)
#
# Content versions live IN the database (content_versions table), so
# the dump already contains every published bundle; the content/
# directory is a convenience copy for inspection.
#
# Usage:
  # After "sqlite:" the rest is the path: "//abs/..." is absolute, "/rel/..." is relative.
# In Compose, run from the server/ directory on the host with the
# same env the api uses (see .env); the script uses
# `docker compose exec postgres pg_dump` when DATABASE_URL points at
# the Compose postgres service, and plain pg_dump otherwise. No
# cloud, no third party: the archive stays on the machine (copy it
# off-site yourself).
#
# Retention: archives older than BACKUP_RETENTION_DAYS (default 7)
# are pruned at the end of a successful run.
#
# Restore drill: see infra/restore.sh and README § "Backup &
# restore". A backup that has never been restored is not a backup
# — run the drill before you need it.
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-./backups}"
DATABASE_URL="${DATABASE_URL:-sqlite:./data/fortress.db}"
BACKUP_RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-7}"
CONTENT_DIR="${CONTENT_DIR:-./api/content}"

TS="$(date -u +%Y%m%dT%H%M%SZ)"
STAGE="$(mktemp -d)"
trap 'rm -rf "$STAGE"' EXIT
mkdir -p "$BACKUP_DIR" "$STAGE/content"

DB_KIND="postgres"
DB_FILE="fortress.sql"
if [[ "$DATABASE_URL" == sqlite:* ]]; then
  DB_KIND="sqlite"
  DB_FILE="fortress.db"
  # sqlite:///path or sqlite:////abs/path — strip the scheme, keep the path.
  # After "sqlite:" the rest is the path: "//abs/..." is absolute, "/rel/..." is relative.
  _REST="${DATABASE_URL#sqlite://}"
  case "$_REST" in
    //*) DB_PATH="$_REST" ;;
    /*)  DB_PATH="${_REST#/}" ;;
    *)   DB_PATH="$_REST" ;;
  esac
  if [ ! -f "$DB_PATH" ]; then
    echo "backup: SQLite database file not found: $DB_PATH" >&2
    exit 1
  fi
  cp "$DB_PATH" "$STAGE/$DB_FILE"
else
  # Postgres: pg_dump with the same connection string the API uses.
  # In Compose, prefer the container's pg_dump so the host needs
  # no Postgres client installed.
  if command -v docker >/dev/null 2>&1 && docker compose ps postgres >/dev/null 2>&1; then
    docker compose exec -T postgres pg_dump -U "${POSTGRES_USER:-fortress}" -d "${POSTGRES_DB:-fortress}" > "$STAGE/$DB_FILE"
  elif command -v pg_dump >/dev/null 2>&1; then
    # Strip the SQLAlchemy driver (+psycopg2) for the CLI tools.
    PG_URL="${DATABASE_URL/+psycopg2/}"
    pg_dump "$PG_URL" -f "$STAGE/$DB_FILE"
  else
    echo "backup: neither 'docker compose' (postgres service) nor pg_dump is available" >&2
    exit 1
  fi
fi

# Content bundles (convenience copy; the database dump is authoritative).
[ -d "$CONTENT_DIR" ] && cp -a "$CONTENT_DIR"/content*.json "$STAGE/content/" 2>/dev/null || true

cat > "$STAGE/manifest.json" <<EOF
{"service": "fortresslife-sync-api", "created_at": "$TS", "database": "$DB_KIND", "includes": ["database", "content"]}
EOF

ARCHIVE="$BACKUP_DIR/fortresslife-backup-$TS.tar.gz"
tar -czf "$ARCHIVE" -C "$STAGE" .
echo "backup: wrote $ARCHIVE ($(du -h "$ARCHIVE" | cut -f1))"

# Retention: prune archives older than BACKUP_RETENTION_DAYS.
find "$BACKUP_DIR" -maxdepth 1 -name 'fortresslife-backup-*.tar.gz' -mtime "+$BACKUP_RETENTION_DAYS" -delete
echo "backup: pruned archives older than ${BACKUP_RETENTION_DAYS}d"
echo "backup done."
