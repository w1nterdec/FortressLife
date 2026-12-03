#!/usr/bin/env bash
# FortressLife restore — Backend Phase 3. The other half of infra/backup.sh.
#
# Usage:
#   DATABASE_URL=<redacted> ./infra/restore.sh <fortresslife-backup-*.tar.gz>
#
# What it does:
#   - SQLite: replaces the database file with the backed-up one.
#   - Postgres: restores the pg_dump SQL into the database named by
#     DATABASE_URL (run `docker compose stop api worker` first, and
#     run this on an EMPTY database — the dump contains CREATE TABLE
#     statements; restoring over live data will fail on conflicts).
#   - content/: prints the backed-up bundles' versions (the database
#     dump is authoritative for content_versions; the files are only
#     a convenience copy for inspection).
#
# DANGER: this overwrites live data. It is a drill / disaster-recovery
# tool, not a merge. Confirm the archive path before running.
set -euo pipefail

ARCHIVE="${1:-}"
if [ -z "$ARCHIVE" ] || [ ! -f "$ARCHIVE" ]; then
  echo "usage: $0 <fortresslife-backup-*.tar.gz>" >&2
  exit 1
fi

DATABASE_URL="${DATABASE_URL:-sqlite:./data/fortress.db}"

STAGE="$(mktemp -d)"
trap 'rm -rf "$STAGE"' EXIT
tar -xzf "$ARCHIVE" -C "$STAGE"

MANIFEST="$STAGE/manifest.json"
if [ ! -f "$MANIFEST" ]; then
  echo "restore: not a FortressLife backup (no manifest.json in archive)" >&2
  exit 1
fi
echo "restore: manifest: $(cat "$MANIFEST")"

if [ -f "$STAGE/fortress.db" ]; then
  _REST="${DATABASE_URL#sqlite://}"
  case "$_REST" in
    //*) DB_PATH="$_REST" ;;
    /*)  DB_PATH="${_REST#/}" ;;
    *)   DB_PATH="$_REST" ;;
  esac
  mkdir -p "$(dirname "$DB_PATH")"
  cp "$STAGE/fortress.db" "$DB_PATH"
  echo "restore: SQLite database replaced at $DB_PATH"
elif [ -f "$STAGE/fortress.sql" ]; then
  if command -v docker >/dev/null 2>&1 && docker compose ps postgres >/dev/null 2>&1; then
    docker compose exec -T postgres psql -U "${POSTGRES_USER:-fortress}" -d "${POSTGRES_DB:-fortress}" < "$STAGE/fortress.sql"
  elif command -v psql >/dev/null 2>&1; then
    PG_URL="${DATABASE_URL/+psycopg2/}"
    psql "$PG_URL" < "$STAGE/fortress.sql"
  else
    echo "restore: neither 'docker compose' (postgres service) nor psql is available" >&2
    exit 1
  fi
  echo "restore: Postgres database restored from fortress.sql"
else
  echo "restore: archive contains no database dump" >&2
  exit 1
fi

if [ -d "$STAGE/content" ]; then
  echo "restore: bundled content in archive:"
  ls -l "$STAGE/content"
fi
echo "restore done. Restart the api + worker before using the service."
